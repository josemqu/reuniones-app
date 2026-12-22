package app.reuniones.prueba

import android.content.Context
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit

/** Los archivos de los modelos, con su tamaño exacto para saber si la descarga está completa. */
object Modelos {
    data class Archivo(val nombre: String, val url: String, val bytes: Long)

    private const val PARAKEET =
        "https://huggingface.co/csukuangfj/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8/resolve/main/"
    private const val GH = "https://github.com/k2-fsa/sherpa-onnx/releases/download/"

    /** Modelos de la prueba de Transcripción. */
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

    /** Modelos de la prueba de Resumen. */
    val gemmaChico = Archivo(
        "gemma-4-E2B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/main/gemma-4-E2B-it.litertlm",
        2481831936,
    )
    val gemmaGrande = Archivo(
        "gemma-4-E4B-it.litertlm",
        "https://huggingface.co/litert-community/gemma-4-E4B-it-litert-lm/resolve/main/gemma-4-E4B-it.litertlm",
        3486040064,
    )

    val total = lista.sumOf { it.bytes }

    fun carpeta(ctx: Context) = File(ctx.filesDir, "modelos").apply { mkdirs() }
    fun ruta(ctx: Context, nombre: String) = File(carpeta(ctx), nombre)
    fun listo(ctx: Context, a: Archivo) = ruta(ctx, a.nombre).length() == a.bytes
    fun todosListos(ctx: Context) = lista.all { listo(ctx, it) }

    /**
     * Descarga lo que falta de [archivos]. Llama a [avance] con los bytes bajados en total.
     * Si una descarga se cortó, sigue desde donde quedó.
     */
    fun descargar(ctx: Context, archivos: List<Archivo> = lista, avance: (Long) -> Unit) {
        val cliente = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        var hechos = archivos.sumOf { a ->
            if (listo(ctx, a)) a.bytes else File(ruta(ctx, a.nombre).path + ".part").length()
        }
        avance(hechos)
        for (a in archivos) {
            if (listo(ctx, a)) continue
            val destino = ruta(ctx, a.nombre)
            val parcial = File(destino.path + ".part")
            if (parcial.length() > a.bytes) {
                hechos -= parcial.length()
                parcial.delete()
            }
            var ya = parcial.length()
            if (ya < a.bytes) {
                val pedido = Request.Builder().url(a.url)
                if (ya > 0) pedido.header("Range", "bytes=$ya-")
                cliente.newCall(pedido.build()).execute().use { r ->
                    check(r.isSuccessful) { "No se pudo bajar ${a.nombre}: HTTP ${r.code}" }
                    if (ya > 0 && r.code != 206) {
                        // El servidor mandó el archivo entero: empezar de nuevo.
                        hechos -= ya
                        ya = 0
                    }
                    val cuerpo = r.body ?: error("Respuesta vacía para ${a.nombre}")
                    cuerpo.byteStream().use { entrada ->
                        RandomAccessFile(parcial, "rw").use { salida ->
                            salida.setLength(ya)
                            salida.seek(ya)
                            val buf = ByteArray(1 shl 16)
                            var ultimo = hechos
                            while (true) {
                                val n = entrada.read(buf)
                                if (n < 0) break
                                salida.write(buf, 0, n)
                                hechos += n
                                if (hechos - ultimo > 4_000_000) {
                                    ultimo = hechos
                                    avance(hechos)
                                }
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
