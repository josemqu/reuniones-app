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

    val lista = listOf(
        ArchivoParaBajar("encoder.int8.onnx", PARAKEET + "encoder.int8.onnx", 653_312_901),
        ArchivoParaBajar("decoder.int8.onnx", PARAKEET + "decoder.int8.onnx", 11_845_274),
        ArchivoParaBajar("joiner.int8.onnx", PARAKEET + "joiner.int8.onnx", 6_355_277),
        ArchivoParaBajar("tokens.txt", PARAKEET + "tokens.txt", 93_939),
        ArchivoParaBajar("silero_vad.onnx", SHERPA + "asr-models/silero_vad.onnx", 643_854),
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
