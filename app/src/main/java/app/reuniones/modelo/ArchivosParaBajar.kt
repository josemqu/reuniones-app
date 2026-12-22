package app.reuniones.modelo

import android.content.Context
import app.reuniones.reuniones.AlmacenDelModelo
import java.io.File

/** Un archivo del modelo, con su tamaño exacto: así se sabe si la descarga está completa. */
data class ArchivoParaBajar(val nombre: String, val url: String, val bytes: Long)

/** Los archivos del modelo de la Transcripción en el teléfono: Parakeet TDT 0.6B v3 int8 y Silero VAD. */
object ArchivosParaBajar {
    private const val PARAKEET = "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/"
    private const val SHERPA = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"

    /** Los nombres de los archivos dentro de [AlmacenDelModelo.rutaDeArchivos]: los que baja la descarga y los que lee el transcriptor. */
    const val ENCODER = "encoder.int8.onnx"
    const val DECODER = "decoder.int8.onnx"
    const val JOINER = "joiner.int8.onnx"
    const val TOKENS = "tokens.txt"
    const val VAD = "silero_vad.onnx"

    val lista = listOf(
        ArchivoParaBajar(ENCODER, PARAKEET + ENCODER, 653_312_901),
        ArchivoParaBajar(DECODER, PARAKEET + DECODER, 11_845_274),
        ArchivoParaBajar(JOINER, PARAKEET + JOINER, 6_355_277),
        ArchivoParaBajar(TOKENS, PARAKEET + TOKENS, 93_939),
        ArchivoParaBajar(VAD, SHERPA + "asr-models/" + VAD, 643_854),
    )

    val totalEnBytes: Long = lista.sumOf { it.bytes }

    fun carpeta(contexto: Context): File = File(contexto.filesDir, "modelo-transcripcion")

    fun destino(contexto: Context, archivo: ArchivoParaBajar): File = File(carpeta(contexto), archivo.nombre)

    /** El archivo a medio bajar. Solo el renombrado final, ya con el tamaño exacto, lo vuelve parte del modelo. */
    fun parcial(contexto: Context, archivo: ArchivoParaBajar): File = File(carpeta(contexto), archivo.nombre + ".part")

    /** Cuánto se bajó ya, contando los archivos completos y los `.part`. */
    fun bytesBajados(contexto: Context): Long = lista.sumOf { archivo ->
        if (destino(contexto, archivo).length() == archivo.bytes) archivo.bytes else parcial(contexto, archivo).length().coerceAtMost(archivo.bytes)
    }
}

/** Los archivos del modelo en la carpeta interna de la app. */
class AlmacenDelModeloEnDisco(private val contexto: Context) : AlmacenDelModelo {
    override fun estaListo() = ArchivosParaBajar.lista.all { ArchivosParaBajar.destino(contexto, it).length() == it.bytes }

    override fun pesoEnBytes() = ArchivosParaBajar.totalEnBytes

    override fun rutaDeArchivos(): String? = if (estaListo()) ArchivosParaBajar.carpeta(contexto).path else null

    override fun borrar() {
        ArchivosParaBajar.carpeta(contexto).deleteRecursively()
    }
}
