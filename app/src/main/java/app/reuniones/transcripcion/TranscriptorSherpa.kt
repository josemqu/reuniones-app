package app.reuniones.transcripcion

import android.content.Context
import android.os.PowerManager
import app.reuniones.reuniones.AlmacenDelModelo
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefono
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.File
import java.io.RandomAccessFile
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Los nombres de los archivos del modelo dentro de [AlmacenDelModelo.rutaDeArchivos]. */
object ArchivosDelModelo {
    const val ENCODER = "encoder.int8.onnx"
    const val DECODER = "decoder.int8.onnx"
    const val JOINER = "joiner.int8.onnx"
    const val TOKENS = "tokens.txt"
    const val VAD = "silero_vad.onnx"
}

/**
 * Transcribe en el teléfono con sherpa-onnx: Parakeet TDT 0.6B v3 int8 y Silero VAD.
 * Pasos (medidos en la prueba): pasar la Grabación a 16 kHz mono, cortar con el VAD en tramos de hasta 20 s,
 * sumar hasta 0,2 s del silencio anterior a cada tramo y transcribir cada tramo.
 * Es un adaptador delgado: la lógica de los tramos y de los Segmentos está en [TramoConRelleno] y [segmentosDeTramo].
 */
class TranscriptorSherpa(
    private val contexto: Context,
    private val almacen: AlmacenDelModelo,
    private val hilos: Int = 4,
) : TranscriptorEnElTelefono {

    override suspend fun transcribir(rutaGrabacion: String, alAvanzar: (Float) -> Unit): List<Segmento> {
        val carpeta = almacen.rutaDeArchivos()?.takeIf { almacen.estaListo() }
            ?: throw FalloDeServicio(TipoFallo.FALTA_EL_MODELO, "Falta descargar el modelo")
        return withContext(Dispatchers.Default) {
            val crudo = File(contexto.cacheDir, "audio-16k-${System.nanoTime()}.raw")
            // Sin esto Android duerme el procesador con la pantalla apagada.
            val candado = (contexto.getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reuniones:transcribir")
            candado.acquire(MAXIMO_DEL_CANDADO_MS)
            try {
                transcribirEn(carpeta, rutaGrabacion, crudo, alAvanzar)
            } catch (e: CancellationException) {
                throw e
            } catch (e: FalloDeServicio) {
                throw e
            } catch (e: Throwable) {
                throw FalloDeServicio(TipoFallo.FALLO_EN_EL_TELEFONO, "No se pudo transcribir en el teléfono", e)
            } finally {
                runCatching { if (candado.isHeld) candado.release() }
                crudo.delete()
            }
        }
    }

    private fun kotlinx.coroutines.CoroutineScope.transcribirEn(
        carpeta: String,
        rutaGrabacion: String,
        crudo: File,
        alAvanzar: (Float) -> Unit,
    ): List<Segmento> {
        // 1. Pasar la Grabación a 16 kHz mono: es el primer 10 % del avance.
        DecodificadorDeAudio.decodificar(rutaGrabacion, crudo, { alAvanzar(it * PARTE_DEL_AUDIO) }, { ensureActive() })
        val total = crudo.length() / 2
        if (total == 0L) return emptyList()

        val m = { nombre: String -> File(carpeta, nombre).path }
        val reconocedor = OfflineRecognizer(
            null,
            OfflineRecognizerConfig(
                featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                modelConfig = OfflineModelConfig(
                    transducer = OfflineTransducerModelConfig(
                        encoder = m(ArchivosDelModelo.ENCODER),
                        decoder = m(ArchivosDelModelo.DECODER),
                        joiner = m(ArchivosDelModelo.JOINER),
                    ),
                    tokens = m(ArchivosDelModelo.TOKENS),
                    numThreads = hilos,
                    provider = "cpu",
                    modelType = "nemo_transducer",
                ),
            ),
        )
        val vad = Vad(
            null,
            VadModelConfig(
                sileroVadModelConfig = SileroVadModelConfig(
                    model = m(ArchivosDelModelo.VAD),
                    threshold = 0.5f,
                    minSilenceDuration = 0.25f,
                    minSpeechDuration = 0.25f,
                    windowSize = 512,
                    maxSpeechDuration = 20f,
                ),
                sampleRate = 16000,
                numThreads = 1,
                provider = "cpu",
            ),
        )
        try {
            val segmentos = ArrayList<Segmento>()
            var finAnterior = 0L
            RandomAccessFile(crudo, "r").use { lector ->
                fun vaciar() {
                    while (!vad.empty()) {
                        ensureActive()
                        val tramo = vad.front()
                        vad.pop()
                        val plan = TramoConRelleno.de(tramo.start.toLong(), tramo.samples.size, finAnterior)
                        finAnterior = tramo.start + tramo.samples.size
                        val audio = if (plan.desde < tramo.start) leerMuestras(lector, plan.desde, plan.muestras) else tramo.samples
                        val flujo = reconocedor.createStream()
                        try {
                            flujo.acceptWaveform(audio, 16000)
                            reconocedor.decode(flujo)
                            val r = reconocedor.getResult(flujo)
                            segmentos += segmentosDeTramo(plan.desde, plan.muestras, r.text, r.tokens.toList(), r.timestamps.toList())
                        } finally {
                            flujo.release()
                        }
                        alAvanzar(PARTE_DEL_AUDIO + (1 - PARTE_DEL_AUDIO) * min(1f, finAnterior.toFloat() / total))
                    }
                }

                val bytes = ByteArray(2048)
                var leidos = 0L
                while (leidos < total) {
                    ensureActive()
                    val n = lector.read(bytes, 0, bytes.size)
                    if (n <= 0) break
                    vad.acceptWaveform(aFlotantes(bytes, n / 2))
                    leidos += n / 2
                    vaciar()
                }
                vad.flush()
                vaciar()
            }
            alAvanzar(1f)
            return segmentos
        } finally {
            vad.release()
            reconocedor.release()
        }
    }

    private fun leerMuestras(lector: RandomAccessFile, desde: Long, cuantas: Int): FloatArray {
        val inicio = maxOf(0L, desde)
        val posibles = min(cuantas.toLong(), lector.length() / 2 - inicio).toInt().coerceAtLeast(0)
        val bytes = ByteArray(posibles * 2)
        lector.seek(inicio * 2)
        lector.readFully(bytes)
        return aFlotantes(bytes, posibles)
    }

    private fun aFlotantes(bytes: ByteArray, cuantas: Int): FloatArray = FloatArray(cuantas) { i ->
        (((bytes[2 * i + 1].toInt() shl 8) or (bytes[2 * i].toInt() and 0xff)).toShort()) / 32768f
    }

    private companion object {
        /** Pasar el audio a 16 kHz es el primer 10 % del avance; el resto es transcribir. */
        const val PARTE_DEL_AUDIO = 0.1f
        const val MAXIMO_DEL_CANDADO_MS = 6 * 60 * 60 * 1000L
    }
}
