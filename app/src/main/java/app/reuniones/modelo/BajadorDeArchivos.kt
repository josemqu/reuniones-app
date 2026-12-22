package app.reuniones.modelo

import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.OkHttpClient
import okhttp3.Request

/** Un fallo de la descarga que no se arregla reintentando. El mensaje dice la causa para el usuario. */
class DescargaFallida(mensaje: String) : Exception(mensaje)

/** El servidor respondió con un error que suele ser pasajero (5xx, 408, 429). Se reintenta, pero no sin fin: ver [debeReintentar]. */
class ErrorDelServidor(val codigo: Int, archivo: String) : IOException("HTTP $codigo bajando $archivo")

/** Cuántas veces seguidas se reintenta tras un [ErrorDelServidor] antes de mostrar el error. Un corte de red no tiene tope. */
const val INTENTOS_CON_EL_SERVIDOR_CAIDO = 5

/** Si hay que volver a intentar tras [e]. [intento] cuenta las veces que ya se intentó. */
fun debeReintentar(e: IOException, intento: Int): Boolean = e !is ErrorDelServidor || intento < INTENTOS_CON_EL_SERVIDOR_CAIDO

/** Cada cuántos bytes bajados se revisa el espacio y se avisa el avance. */
private const val CADA_CUANTO_AVISA_EN_BYTES = 2_000_000L

private const val BYTES_POR_MEGA = 1_000_000L

/**
 * Baja [archivos] a [carpeta], uno por uno. Cada uno se escribe en un `.part` y sigue donde quedó con HTTP Range.
 * Un corte de red lanza [IOException] (se reintenta). Falta de espacio (antes o a mitad de la descarga), un archivo
 * que ya no está o un permiso negado lanzan [DescargaFallida] con la causa. Un error 5xx lanza [ErrorDelServidor].
 */
class BajadorDeArchivos(
    private val cliente: OkHttpClient,
    private val carpeta: File,
    private val archivos: List<ArchivoParaBajar>,
    private val espacioLibre: () -> Long = { carpeta.usableSpace },
) {
    private val total = archivos.sumOf { it.bytes }

    private fun destino(archivo: ArchivoParaBajar) = File(carpeta, archivo.nombre)

    private fun parcial(archivo: ArchivoParaBajar) = File(carpeta, archivo.nombre + ".part")

    /** Cuánto se bajó ya, contando los archivos completos y los `.part`. */
    fun bytesBajados(): Long = archivos.sumOf {
        if (destino(it).length() == it.bytes) it.bytes else parcial(it).length().coerceAtMost(it.bytes)
    }

    /** Baja lo que falta. [alAvanzar] recibe el total de bytes bajados cada tanto. */
    suspend fun bajar(alAvanzar: suspend (Long) -> Unit) {
        carpeta.mkdirs()
        revisarElEspacio(total - bytesBajados())
        var hechos = bytesBajados()
        alAvanzar(hechos)
        for (archivo in archivos) {
            val destino = destino(archivo)
            if (destino.length() == archivo.bytes) continue
            val parcial = parcial(archivo)
            if (parcial.length() > archivo.bytes) {
                hechos -= parcial.length() - archivo.bytes
                parcial.delete()
            }
            hechos = bajar(archivo, parcial, hechos, alAvanzar)
            if (parcial.length() != archivo.bytes) {
                parcial.delete()
                throw DescargaFallida("${archivo.nombre} bajó con un tamaño distinto del esperado. Reintentá.")
            }
            if (!parcial.renameTo(destino)) throw DescargaFallida("No se pudo guardar ${archivo.nombre}.")
        }
        alAvanzar(hechos)
    }

    private fun revisarElEspacio(faltan: Long) {
        val libre = espacioLibre()
        if (libre < faltan) {
            val megas = (faltan - libre + BYTES_POR_MEGA - 1) / BYTES_POR_MEGA
            throw DescargaFallida("Falta espacio en el teléfono: liberá unos $megas MB y reintentá.")
        }
    }

    /** Baja lo que falta de [archivo] a [parcial]. Devuelve el total de bytes bajados hasta ahora. */
    private suspend fun bajar(archivo: ArchivoParaBajar, parcial: File, bajadosAntes: Long, alAvanzar: suspend (Long) -> Unit): Long {
        var hechos = bajadosAntes
        var ya = parcial.length()
        if (ya == archivo.bytes) return hechos
        val pedido = Request.Builder().url(archivo.url)
        if (ya > 0) pedido.header("Range", "bytes=$ya-")
        cliente.newCall(pedido.build()).execute().use { respuesta ->
            val codigo = respuesta.code
            when {
                codigo == 404 || codigo == 410 -> throw DescargaFallida("El archivo ${archivo.nombre} ya no está en el servidor.")
                respuesta.isSuccessful -> Unit
                // Un error del servidor o un pedido de esperar: puede pasar solo. El resto (403, 401…) no se arregla reintentando.
                codigo >= 500 || codigo == 408 || codigo == 429 -> throw ErrorDelServidor(codigo, archivo.nombre)
                else -> throw DescargaFallida("El servidor no deja bajar ${archivo.nombre} (HTTP $codigo).")
            }
            if (ya > 0 && codigo != 206) {
                // El servidor mandó el archivo entero: empezar de nuevo.
                hechos -= ya
                ya = 0
            }
            val cuerpo = respuesta.body ?: throw IOException("Respuesta vacía para ${archivo.nombre}")
            cuerpo.byteStream().use { entrada ->
                RandomAccessFile(parcial, "rw").use { salida ->
                    salida.setLength(ya)
                    salida.seek(ya)
                    val buffer = ByteArray(1 shl 16)
                    var ultimoAviso = hechos
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = entrada.read(buffer)
                        if (n < 0) break
                        try {
                            salida.write(buffer, 0, n)
                        } catch (e: IOException) {
                            // Con el disco lleno la escritura falla: no es un corte de red.
                            revisarElEspacio(total - hechos)
                            throw e
                        }
                        hechos += n
                        if (hechos - ultimoAviso > CADA_CUANTO_AVISA_EN_BYTES) {
                            ultimoAviso = hechos
                            revisarElEspacio(total - hechos)
                            alAvanzar(hechos)
                        }
                    }
                }
            }
        }
        return hechos
    }
}
