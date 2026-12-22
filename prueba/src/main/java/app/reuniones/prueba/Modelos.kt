package app.reuniones.prueba

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** Los archivos de los modelos, con su tamaño exacto para saber si la descarga está completa. */
object Modelos {
    data class Archivo(val nombre: String, val url: String, val bytes: Long)

    private const val PARAKEET =
        "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/"
    private const val GH = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"

    val lista = listOf(
        Archivo("encoder.int8.onnx", PARAKEET + "encoder.int8.onnx", 653312901),
        Archivo("decoder.int8.onnx", PARAKEET + "decoder.int8.onnx", 11845274),
        Archivo("joiner.int8.onnx", PARAKEET + "joiner.int8.onnx", 6355277),
        Archivo("tokens.txt", PARAKEET + "tokens.txt", 93939),
        Archivo("silero_vad.onnx", GH + "asr-models/silero_vad.onnx", 643854),
        Archivo(
            "segmentation.onnx",
            "https://huggingface.co/csukuangfj/sherpa-onnx-pyannote-segmentation-3-0/resolve/main/model.onnx",
            5992913,
        ),
        Archivo("titanet_small.onnx", GH + "speaker-recongition-models/nemo_en_titanet_small.onnx", 40257283),
        Archivo("titanet_large.onnx", GH + "speaker-recongition-models/nemo_en_titanet_large.onnx", 101405493),
        Archivo(
            "campplus.onnx",
            GH + "speaker-recongition-models/3dspeaker_speech_campplus_sv_zh_en_16k-common_advanced.onnx",
            28281165,
        ),
    )

    val total = lista.sumOf { it.bytes }

    fun carpeta(ctx: Context) = File(ctx.filesDir, "modelos").apply { mkdirs() }
    fun ruta(ctx: Context, nombre: String) = File(carpeta(ctx), nombre)
    fun listo(ctx: Context, a: Archivo) = ruta(ctx, a.nombre).length() == a.bytes
    fun todosListos(ctx: Context) = lista.all { listo(ctx, it) }

    /** Descarga lo que falta. Llama a [avance] con los bytes bajados en total. */
    fun descargar(ctx: Context, avance: (Long) -> Unit) {
        val cliente = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        var hechos = lista.filter { listo(ctx, it) }.sumOf { it.bytes }
        avance(hechos)
        for (a in lista) {
            if (listo(ctx, a)) continue
            val destino = ruta(ctx, a.nombre)
            val parcial = File(destino.path + ".part")
            cliente.newCall(Request.Builder().url(a.url).build()).execute().use { r ->
                check(r.isSuccessful) { "No se pudo bajar ${a.nombre}: HTTP ${r.code}" }
                val cuerpo = r.body ?: error("Respuesta vacía para ${a.nombre}")
                cuerpo.byteStream().use { entrada ->
                    parcial.outputStream().use { salida ->
                        val buf = ByteArray(1 shl 16)
                        var ultimo = 0L
                        while (true) {
                            val n = entrada.read(buf)
                            if (n < 0) break
                            salida.write(buf, 0, n)
                            hechos += n
                            if (hechos - ultimo > 2_000_000) {
                                ultimo = hechos
                                avance(hechos)
                            }
                        }
                    }
                }
            }
            check(parcial.length() == a.bytes) {
                "${a.nombre} bajó ${parcial.length()} bytes y se esperaban ${a.bytes}"
            }
            check(parcial.renameTo(destino)) { "No se pudo guardar ${a.nombre}" }
            avance(hechos)
        }
    }
}
