package app.reuniones.datos

import app.reuniones.conversaciones.ArchivosDeChats
import app.reuniones.conversaciones.AudioGuardado
import app.reuniones.conversaciones.AudiosGuardados
import app.reuniones.conversaciones.ChatCompartido
import app.reuniones.conversaciones.ChatRecibido
import app.reuniones.conversaciones.SinEspacioParaElChat
import java.io.File
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Guarda los archivos de los chats en dos carpetas de la app: [temporal], con el ZIP que se está compartiendo,
 * y [conversaciones], con una carpeta de audios por Conversación.
 *
 * Todo lo que escribe lleva un nombre puesto por la app. Los nombres de adentro del ZIP solo se comparan.
 */
class ArchivosDeChatsEnDisco(
    private val temporal: File,
    private val conversaciones: File,
    private val duracion: (File) -> Duration?,
    private val libre: (File) -> Long = { it.usableSpace },
) : ArchivosDeChats {
    private val zip = File(temporal, "chat.zip")
    private val nombre = File(temporal, "nombre.txt")

    override suspend fun recibir(chat: ChatCompartido) = withContext(Dispatchers.IO) {
        temporal.deleteRecursively()
        temporal.mkdirs()
        comprobarEspacio(temporal, chat.bytes ?: 0)
        nombre.writeText(chat.nombre)
        // Recién se llama chat.zip cuando está entero.
        val parcial = File(temporal, "chat.zip.part")
        chat.abrir().use { copiar(it, parcial) }
        if (!parcial.renameTo(zip)) throw IOException("No se pudo guardar el chat")
    }

    override suspend fun recibido(): ChatRecibido? = withContext(Dispatchers.IO) {
        if (zip.exists()) ZipFile(zip).use { RecibidoEnDisco(nombre.readText(), it.porNombre().keys.toList()) } else null
    }

    override suspend fun duraciones(nombres: List<String>): Map<String, Duration?> = withContext(Dispatchers.IO) {
        if (nombres.isEmpty() || !zip.exists()) return@withContext emptyMap()
        val contexto = currentCoroutineContext()
        val medida = File(temporal, "medir")
        try {
            ZipFile(zip).use { abierto ->
                val porNombre = abierto.porNombre()
                buildMap {
                    for (nombre in nombres) {
                        contexto.ensureActive()
                        val entrada = porNombre[nombre] ?: continue
                        // De a uno y en el lugar temporal: no se guarda nada de los días que todavía no se eligieron.
                        abierto.getInputStream(entrada).use { copiar(it, medida) }
                        put(nombre, duracion(medida))
                        medida.delete()
                    }
                }
            }
        } finally {
            medida.delete()
        }
    }

    override suspend fun descartarRecibido() {
        withContext(Dispatchers.IO) { temporal.deleteRecursively() }
    }

    override suspend fun guardarAudios(nombres: List<String>): AudiosGuardados = withContext(Dispatchers.IO) {
        val carpeta = File(conversaciones, UUID.randomUUID().toString())
        if (nombres.isEmpty()) return@withContext AudiosGuardados(carpeta.name, emptyMap())
        try {
            carpeta.mkdirs()
            ZipFile(zip).use { abierto ->
                val porNombre = abierto.porNombre()
                val entradas = nombres.associateWith { porNombre[it] ?: throw IOException("Falta un audio en el ZIP") }
                comprobarEspacio(carpeta, entradas.values.sumOf { it.size.coerceAtLeast(0) })
                var numero = 0
                val audios = entradas.mapValues { (nombre, entrada) ->
                    val destino = File(carpeta, "audio-%04d.%s".format(++numero, extension(nombre)))
                    abierto.getInputStream(entrada).use { copiar(it, destino) }
                    AudioGuardado(destino.path, duracion(destino))
                }
                AudiosGuardados(carpeta.name, audios)
            }
        } catch (e: Throwable) {
            carpeta.deleteRecursively()
            throw e
        }
    }

    override suspend fun borrar(carpeta: String) {
        // Sin nombre sería la carpeta de todas.
        require(carpeta.isNotBlank())
        withContext(Dispatchers.IO) { File(conversaciones, carpeta).deleteRecursively() }
    }

    override suspend fun borrarSalvo(carpetas: Set<String>) = withContext(Dispatchers.IO) {
        conversaciones.listFiles().orEmpty().filter { it.name !in carpetas }.forEach { it.deleteRecursively() }
    }

    private suspend fun copiar(desde: InputStream, hasta: File) {
        val contexto = currentCoroutineContext()
        val bloque = ByteArray(64 * 1024)
        hasta.outputStream().use { salida ->
            while (true) {
                contexto.ensureActive()
                val leidos = desde.read(bloque)
                if (leidos < 0) break
                // Cuenta lo que sale de verdad: un ZIP puede decir que un audio pesa mucho menos.
                comprobarEspacio(hasta.parentFile!!, leidos.toLong())
                try {
                    salida.write(bloque, 0, leidos)
                } catch (e: IOException) {
                    // No siempre se sabe antes cuánto pesa: el teléfono se puede llenar a mitad de camino.
                    if (libre(hasta.parentFile!!) < MARGEN) throw SinEspacioParaElChat()
                    throw e
                }
            }
            // Escrito de verdad: la base va a apuntar a este archivo.
            salida.fd.sync()
        }
    }

    private fun comprobarEspacio(carpeta: File, bytes: Long) {
        if (libre(carpeta) < bytes + MARGEN) throw SinEspacioParaElChat()
    }

    private inner class RecibidoEnDisco(override val nombre: String, override val archivos: List<String>) : ChatRecibido {
        override suspend fun leerLineas(archivo: String, alLeer: (String) -> Unit) = withContext(Dispatchers.IO) {
            ZipFile(zip).use { abierto ->
                val entrada = abierto.porNombre()[archivo] ?: throw IOException("El ZIP no trae ese archivo")
                ConTope(abierto.getInputStream(entrada), TOPE_DEL_TEXTO).bufferedReader().useLines { lineas -> lineas.forEach(alLeer) }
            }
        }
    }

    /** Deja leer hasta [tope] bytes y después falla. Cuenta los que salen de verdad, no los que dice el ZIP. */
    private class ConTope(entrada: InputStream, private val tope: Long) : FilterInputStream(entrada) {
        private var leidos = 0L

        override fun read(): Int = super.read().also { if (it >= 0) sumar(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) sumar(it) }

        private fun sumar(bytes: Int) {
            leidos += bytes
            if (leidos > tope) throw IOException("El texto del chat pesa más de $tope bytes")
        }
    }

    private companion object {
        /**
         * El texto del chat se lee entero en la memoria, así que tiene un tope. WhatsApp exporta como mucho 40.000 mensajes, unos
         * pocos megabytes: uno más grande no es un chat.
         */
        const val TOPE_DEL_TEXTO = 10_000_000L

        /** Lo que tiene que quedar libre en el teléfono después de copiar. */
        const val MARGEN = 20_000_000L

        fun ZipFile.porNombre(): Map<String, ZipEntry> = buildMap {
            for (entrada in entries()) if (!entrada.isDirectory) putIfAbsent(entrada.name.substringAfterLast('/').substringAfterLast('\\'), entrada)
        }

        /** La extensión para el reproductor, solo con letras y números: es lo único del nombre original que se usa. */
        fun extension(nombre: String): String =
            nombre.substringAfterLast('.', "").filter { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' }.take(5).lowercase().ifEmpty { "audio" }
    }
}