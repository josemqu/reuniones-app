package app.reuniones.datos

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/** No hay lugar para la copia: faltan [faltan] bytes. */
class FaltaEspacio(val faltan: Long) : IOException("Faltan $faltan bytes para la copia de la base")

/** Lo que la copia le pide al disco. Las pruebas lo cortan a mitad de camino. */
interface Disco {
    /** Bytes libres donde está [carpeta]. */
    fun libre(carpeta: File): Long

    /** Copia un archivo y no vuelve hasta que quedó escrito de verdad. */
    fun copiar(desde: File, hasta: File)
    fun escribir(archivo: File, texto: String)

    /** Cambia de lugar un archivo o una carpeta, entero o nada. Un archivo reemplaza al que haya. */
    fun mover(desde: File, hasta: File)

    /** Borra un archivo o una carpeta con todo lo de adentro, si existe. */
    fun borrar(archivo: File)
}

/**
 * La copia de la base que se hace antes de actualizarla. Se usa siempre con la base cerrada.
 *
 * Se arma en una carpeta aparte y recién cuando está completa pasa a llamarse [completa]: si esa carpeta existe, la copia vale.
 * Volver atrás mueve los archivos en lugar de copiarlos, así no necesita espacio, y se puede cortar y repetir sin perder nada.
 */
class CopiaDeLaBase(private val archivo: File, private val disco: Disco = DiscoDelTelefono) {
    private val carpeta = archivo.absoluteFile.parentFile!!
    private val aMedias = File(carpeta, archivo.name + ".copia-a-medias")
    private val completa = File(carpeta, archivo.name + ".copia")
    private val descartada = File(carpeta, archivo.name + ".copia-descartada")

    /** La base y sus archivos auxiliares. El -journal aparece en lugar del -wal en teléfonos con poca memoria. */
    private val nombres = listOf("", "-wal", "-shm", "-journal").map { archivo.name + it }

    /** Borra las copias que ya no sirven: la que quedó sin terminar y la que ya se descartó. */
    fun limpiarRestos() {
        disco.borrar(aMedias)
        disco.borrar(descartada)
    }

    fun hacer() {
        val archivos = nombres.map { File(carpeta, it) }.filter { it.exists() }
        val faltan = archivos.sumOf { it.length() } + MARGEN - disco.libre(carpeta)
        if (faltan > 0) throw FaltaEspacio(faltan)
        try {
            Files.createDirectories(aMedias.toPath())
            for (original in archivos) {
                val copiado = File(aMedias, original.name)
                disco.copiar(original, copiado)
                if (copiado.length() != original.length()) throw IOException("La copia de ${original.name} quedó incompleta")
            }
            disco.escribir(File(aMedias, INDICE), archivos.joinToString("\n") { it.name })
            disco.mover(aMedias, completa)
        } catch (e: Exception) {
            runCatching { disco.borrar(aMedias) }
            throw e
        }
    }

    /** Deja la base como estaba al hacer la copia. Sin una copia completa no hace nada. */
    fun volverAPoner() {
        if (!completa.exists()) return
        val copiados = File(completa, INDICE).readLines().toSet()
        for (nombre in nombres) {
            val guardado = File(completa, nombre)
            val destino = File(carpeta, nombre)
            when {
                // Un auxiliar de la versión nueva no puede quedar al lado de la base vieja: la rompería.
                nombre !in copiados -> disco.borrar(destino)
                guardado.exists() -> disco.mover(guardado, destino)
                // Ya se movió en una vuelta anterior que se cortó.
                !destino.exists() -> throw IOException("Falta $nombre en la copia")
            }
        }
        descartar()
    }

    /** La copia deja de valer de una sola vez, por el cambio de nombre. Si no se puede, falla: una copia vieja no puede quedar valiendo. */
    fun descartar() {
        if (!completa.exists()) return
        disco.mover(completa, descartada)
        runCatching { disco.borrar(descartada) }
    }

    private companion object {
        const val INDICE = "archivos.txt"

        /** Lugar de más, para que la actualización también entre. */
        const val MARGEN = 5L * 1024 * 1024
    }
}

/**
 * La versión que dice el encabezado de la base, sin abrirla. Si el último cambio de versión todavía está en el -wal,
 * dice la anterior: a lo sumo se hace una copia de más.
 */
fun versionGuardada(archivo: File): Int = RandomAccessFile(archivo, "r").use {
    if (it.length() < POSICION_DE_LA_VERSION + 4) return 0
    it.seek(POSICION_DE_LA_VERSION)
    it.readInt()
}

private const val POSICION_DE_LA_VERSION = 60L

object DiscoDelTelefono : Disco {
    override fun libre(carpeta: File): Long = carpeta.usableSpace

    override fun copiar(desde: File, hasta: File) {
        desde.inputStream().use { entrada ->
            FileOutputStream(hasta).use { salida ->
                entrada.copyTo(salida)
                salida.fd.sync()
            }
        }
    }

    override fun escribir(archivo: File, texto: String) {
        FileOutputStream(archivo).use {
            it.write(texto.toByteArray())
            it.fd.sync()
        }
        asentar(archivo.parentFile!!)
    }

    override fun mover(desde: File, hasta: File) {
        Files.move(desde.toPath(), hasta.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        asentar(hasta.parentFile!!)
    }

    override fun borrar(archivo: File) {
        if (!archivo.exists()) return
        if (!archivo.deleteRecursively()) throw IOException("No se pudo borrar ${archivo.name}")
        asentar(archivo.parentFile!!)
    }

    /** Que el cambio de nombres también sobreviva a un corte de batería. No todos los sistemas lo permiten. */
    private fun asentar(carpeta: File) {
        runCatching { FileChannel.open(carpeta.toPath(), StandardOpenOption.READ).use { it.force(true) } }
    }
}
