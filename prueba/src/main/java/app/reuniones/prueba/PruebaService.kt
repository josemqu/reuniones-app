package app.reuniones.prueba

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.k2fsa.sherpa.onnx.FastClusteringConfig
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarization
import com.k2fsa.sherpa.onnx.OfflineSpeakerDiarizationConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationModelConfig
import com.k2fsa.sherpa.onnx.OfflineSpeakerSegmentationPyannoteModelConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min

/** Corre la prueba en primer plano, para que siga con la pantalla apagada. */
class PruebaService : Service() {

    private class Segmento(val inicio: Float, val fin: Float, val texto: String, var hablante: Int = -1)

    private class Bateria(val porcentaje: Float, val grados: Float, val cargando: Boolean, val microAh: Int)

    @Volatile private var maxGrados = 0f
    @Volatile private var maxTermico = 0
    @Volatile private var maxPssMb = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, aviso("Empezando"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        val uri = intent?.getStringExtra("uri")?.let(Uri::parse)
        if (uri == null || Estado.corriendo.value) {
            if (!Estado.corriendo.value) parar()
            return START_NOT_STICKY
        }
        val hablantes = intent.getBooleanExtra("hablantes", false)
        val hilos = intent.getIntExtra("hilos", 4)
        Estado.iniciar(this)
        Estado.cancelar = false
        Estado.corriendo.value = true
        thread(name = "prueba") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val candado = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "prueba:transcribir")
            candado.acquire(6 * 60 * 60 * 1000L)
            try {
                correr(uri, hablantes, hilos)
            } catch (t: Throwable) {
                Estado.linea("ERROR: " + t.stackTraceToString().take(3000))
            } finally {
                runCatching { candado.release() }
                Estado.corriendo.value = false
                Estado.avance.value = ""
                parar()
            }
        }
        return START_NOT_STICKY
    }

    private fun parar() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun correr(uri: Uri, conHablantes: Boolean, hilos: Int) {
        Estado.nuevoRegistro()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        Estado.linea("=== PRUEBA DE TRANSCRIPCION LOCAL ===")
        Estado.linea("Telefono: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, chip ${chip()}")
        Estado.linea("Modelo: sherpa-onnx 2.0.4, Parakeet TDT 0.6B v3 int8, CPU, $hilos hilos")
        Estado.linea("Separar Hablantes: " + if (conHablantes) "si" else "no")
        val b0 = bateria()
        Estado.linea("Bateria al empezar: %.0f %%, %.1f C, %s, %d uAh".format(Locale.US, b0.porcentaje, b0.grados, if (b0.cargando) "ENCHUFADO" else "sin enchufar", b0.microAh))
        Estado.linea("Estado termico al empezar: ${pm.currentThermalStatus} (0 = normal)")

        var vigilar = true
        val vigia = thread(name = "vigia") {
            while (vigilar) {
                runCatching {
                    maxGrados = max(maxGrados, bateria().grados)
                    maxTermico = max(maxTermico, pm.currentThermalStatus)
                    maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
                }
                runCatching { Thread.sleep(10_000) }
            }
        }
        val tTotal = SystemClock.elapsedRealtime()
        val crudo = File(cacheDir, "audio.raw")
        try {
            // 1. Pasar el audio a 16 kHz mono.
            paso("Leyendo el audio")
            var t = SystemClock.elapsedRealtime()
            val segundosAudio = decodificar(uri, crudo)
            val sDecodificar = seg(t)
            Estado.linea("Audio: %s (%.0f s). Leerlo tardo %.1f s".format(Locale.US, reloj(segundosAudio.toFloat()), segundosAudio, sDecodificar))
            if (Estado.cancelar) return cancelado()

            // 2. Cargar los modelos.
            paso("Cargando el modelo")
            t = SystemClock.elapsedRealtime()
            val m = { n: String -> Modelos.ruta(this, n).path }
            val reconocedor = OfflineRecognizer(
                null,
                OfflineRecognizerConfig(
                    featConfig = FeatureConfig(sampleRate = 16000, featureDim = 80),
                    modelConfig = OfflineModelConfig(
                        transducer = OfflineTransducerModelConfig(
                            encoder = m("encoder.int8.onnx"),
                            decoder = m("decoder.int8.onnx"),
                            joiner = m("joiner.int8.onnx"),
                        ),
                        tokens = m("tokens.txt"),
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
                        model = m("silero_vad.onnx"),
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
            Estado.linea("Cargar el modelo tardo %.1f s".format(Locale.US, seg(t)))

            // 3. Transcribir tramo por tramo.
            t = SystemClock.elapsedRealtime()
            val segmentos = ArrayList<Segmento>()
            val archivoTexto = Estado.archivoTranscripcion(this)
            archivoTexto.writeText("")
            var segundosDeVoz = 0f
            var tokensConTiempo = 0
            var ultimoAviso = 0L

            fun vaciar() {
                while (!vad.empty()) {
                    val tramo = vad.front()
                    vad.pop()
                    val inicio = tramo.start / 16000f
                    val dura = tramo.samples.size / 16000f
                    val flujo = reconocedor.createStream()
                    flujo.acceptWaveform(tramo.samples, 16000)
                    reconocedor.decode(flujo)
                    val r = reconocedor.getResult(flujo)
                    flujo.release()
                    segundosDeVoz += dura
                    tokensConTiempo += r.timestamps.size
                    val texto = r.text.trim()
                    if (texto.isNotEmpty()) {
                        segmentos.add(Segmento(inicio, inicio + dura, texto))
                        archivoTexto.appendText("[${reloj(inicio)}] $texto\n")
                    }
                    val ahora = SystemClock.elapsedRealtime()
                    if (ahora - ultimoAviso > 5000) {
                        ultimoAviso = ahora
                        paso("Transcribiendo ${reloj(inicio)} de ${reloj(segundosAudio.toFloat())}")
                    }
                    if (segmentos.size % 100 == 0 && segmentos.isNotEmpty()) {
                        Estado.linea("  avance: audio ${reloj(inicio)}, pasaron %.0f s, bateria %.1f C".format(Locale.US, seg(t), bateria().grados))
                    }
                }
            }

            BufferedInputStream(crudo.inputStream(), 1 shl 16).use { entrada ->
                val bytes = ByteArray(1024)
                while (!Estado.cancelar) {
                    val n = leerLleno(entrada, bytes)
                    if (n <= 0) break
                    val ventana = FloatArray(n / 2)
                    for (i in ventana.indices) {
                        val bajo = bytes[2 * i].toInt() and 0xff
                        val alto = bytes[2 * i + 1].toInt()
                        ventana[i] = ((alto shl 8) or bajo) / 32768f
                    }
                    vad.acceptWaveform(ventana)
                    vaciar()
                    if (n < bytes.size) break
                }
            }
            if (Estado.cancelar) return cancelado()
            vad.flush()
            vaciar()
            val sTranscribir = seg(t)
            maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
            vad.release()
            reconocedor.release()
            val palabras = segmentos.sumOf { it.texto.split(Regex("\\s+")).size }
            Estado.linea("TRANSCRIBIR tardo %.1f s para %.0f s de audio".format(Locale.US, sTranscribir, segundosAudio))
            Estado.linea("Velocidad: %.3f (tiempo / duracion; menos de 1 es mas rapido que el audio)".format(Locale.US, sTranscribir / segundosAudio))
            Estado.linea("Tramos con voz: ${segmentos.size}, voz total %.0f s, palabras $palabras, tiempos por token: $tokensConTiempo".format(Locale.US, segundosDeVoz))
            medidas("despues de transcribir", b0, pm)

            // 4. Separar Hablantes (opcional).
            if (conHablantes) {
                paso("Separando Hablantes")
                t = SystemClock.elapsedRealtime()
                try {
                    val muestras = cargarTodo(crudo)
                    val separador = OfflineSpeakerDiarization(
                        null,
                        OfflineSpeakerDiarizationConfig(
                            segmentation = OfflineSpeakerSegmentationModelConfig(
                                pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(model = m("segmentation.onnx")),
                                numThreads = hilos,
                                provider = "cpu",
                            ),
                            embedding = SpeakerEmbeddingExtractorConfig(
                                model = m("titanet_small.onnx"),
                                numThreads = hilos,
                                provider = "cpu",
                            ),
                            clustering = FastClusteringConfig(numClusters = -1, threshold = 0.5f),
                            minDurationOn = 0.3f,
                            minDurationOff = 0.5f,
                        ),
                    )
                    val turnos = separador.processWithCallback(
                        muestras,
                        { hechos: Int, total: Int, _: Long ->
                            if (hechos % 20 == 0) paso("Separando Hablantes $hechos de $total")
                            0
                        },
                        0L,
                    )
                    separador.release()
                    for (s in segmentos) {
                        val suma = HashMap<Int, Float>()
                        for (tu in turnos) {
                            val cruce = min(s.fin, tu.end) - max(s.inicio, tu.start)
                            if (cruce > 0) suma[tu.speaker] = (suma[tu.speaker] ?: 0f) + cruce
                        }
                        s.hablante = suma.maxByOrNull { it.value }?.key ?: -1
                    }
                    val cuantos = turnos.map { it.speaker }.distinct().size
                    Estado.linea("SEPARAR HABLANTES tardo %.1f s. Encontro $cuantos Hablantes en ${turnos.size} turnos".format(Locale.US, seg(t)))
                    archivoTexto.writeText(
                        segmentos.joinToString("\n") {
                            val h = if (it.hablante >= 0) "Hablante ${it.hablante + 1}" else "Hablante ?"
                            "[${reloj(it.inicio)}] $h: ${it.texto}"
                        } + "\n",
                    )
                    medidas("despues de separar Hablantes", b0, pm)
                } catch (e: OutOfMemoryError) {
                    Estado.linea("SEPARAR HABLANTES fallo: no alcanzo la memoria para cargar el audio entero")
                }
            }
            Estado.linea("TOTAL: %.1f s. Memoria maxima: $maxPssMb MB".format(Locale.US, seg(tTotal)))
            Estado.linea("=== FIN ===")
        } finally {
            vigilar = false
            vigia.interrupt()
            crudo.delete()
        }
    }

    private fun cancelado() {
        Estado.linea("Prueba cancelada")
    }

    private fun medidas(cuando: String, b0: Bateria, pm: PowerManager) {
        val b = bateria()
        maxGrados = max(maxGrados, b.grados)
        maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
        Estado.linea(
            "Medidas $cuando: bateria %.0f %% (gasto %.0f puntos, %d mAh), %.1f C ahora, %.1f C maximo, termico maximo $maxTermico, memoria maxima $maxPssMb MB%s".format(
                Locale.US, b.porcentaje, b0.porcentaje - b.porcentaje, (b0.microAh - b.microAh) / 1000, b.grados, maxGrados,
                if (b.cargando) " (ENCHUFADO: la bateria no sirve como medida)" else "",
            ),
        )
        Estado.linea("Pantalla encendida ahora: ${pm.isInteractive}")
    }

    private fun bateria(): Bateria {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val nivel = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val escala = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val enchufado = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return Bateria(nivel * 100f / escala, temp, enchufado, bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER))
    }

    /** Escribe el audio como 16 kHz, mono, 16 bits en [salida]. Devuelve su duración en segundos. */
    private fun decodificar(uri: Uri, salida: File): Double {
        val extractor = MediaExtractor()
        extractor.setDataSource(this, uri, null)
        var formato: MediaFormat? = null
        for (i in 0 until extractor.trackCount) {
            val f = extractor.getTrackFormat(i)
            if (f.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
                extractor.selectTrack(i)
                formato = f
                break
            }
        }
        val fmt = formato ?: error("El archivo no tiene audio")
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        var hz = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var canales = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var flotante = false
        Estado.linea("Formato del audio: $mime, $hz Hz, $canales canales")
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var finSalida = false
        var suma = 0.0
        var cuenta = 0
        var leidas = 0L
        var paso = hz / 16000.0
        var borde = paso
        var escritas = 0L
        BufferedOutputStream(salida.outputStream(), 1 shl 16).use { out ->
            fun muestra(v: Float) {
                suma += v
                cuenta++
                leidas++
                if (leidas >= borde) {
                    val x = (suma / cuenta * 32767.0).toInt().coerceIn(-32768, 32767)
                    out.write(x and 0xff)
                    out.write((x shr 8) and 0xff)
                    suma = 0.0
                    cuenta = 0
                    borde += paso
                    escritas++
                }
            }
            while (!finSalida && !Estado.cancelar) {
                if (!finEntrada) {
                    val ie = codec.dequeueInputBuffer(10_000)
                    if (ie >= 0) {
                        val buf = codec.getInputBuffer(ie)!!
                        val n = extractor.readSampleData(buf, 0)
                        if (n < 0) {
                            codec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            finEntrada = true
                        } else {
                            codec.queueInputBuffer(ie, 0, n, extractor.sampleTime, 0)
                            extractor.advance()
                        }
                    }
                }
                val io = codec.dequeueOutputBuffer(info, 10_000)
                if (io == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = codec.outputFormat
                    hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                        f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    paso = hz / 16000.0
                    borde = leidas + paso
                } else if (io >= 0) {
                    val buf = codec.getOutputBuffer(io)!!
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    buf.order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    if (flotante) {
                        val fb = buf.asFloatBuffer()
                        while (fb.remaining() >= canales) {
                            var s = 0f
                            repeat(canales) { s += fb.get() }
                            muestra(s / canales)
                        }
                    } else {
                        val sb = buf.asShortBuffer()
                        while (sb.remaining() >= canales) {
                            var s = 0f
                            repeat(canales) { s += sb.get() }
                            muestra(s / canales / 32768f)
                        }
                    }
                    codec.releaseOutputBuffer(io, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) finSalida = true
                }
            }
        }
        codec.stop()
        codec.release()
        extractor.release()
        return escritas / 16000.0
    }

    private fun cargarTodo(crudo: File): FloatArray {
        val muestras = FloatArray((crudo.length() / 2).toInt())
        BufferedInputStream(crudo.inputStream(), 1 shl 16).use { entrada ->
            val bytes = ByteArray(1 shl 16)
            var k = 0
            while (true) {
                val n = leerLleno(entrada, bytes)
                if (n <= 0) break
                for (i in 0 until n / 2) {
                    val bajo = bytes[2 * i].toInt() and 0xff
                    val alto = bytes[2 * i + 1].toInt()
                    if (k < muestras.size) muestras[k++] = ((alto shl 8) or bajo) / 32768f
                }
                if (n < bytes.size) break
            }
        }
        return muestras
    }

    private fun leerLleno(entrada: InputStream, buf: ByteArray): Int {
        var total = 0
        while (total < buf.size) {
            val n = entrada.read(buf, total, buf.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun seg(desde: Long) = (SystemClock.elapsedRealtime() - desde) / 1000.0

    private fun paso(texto: String) {
        Estado.avance.value = texto
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(1, aviso(texto))
    }

    private fun aviso(texto: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("prueba", "Prueba", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "prueba")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Prueba Local")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }
}

fun reloj(segundos: Float): String {
    val s = segundos.toInt()
    return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%02d:%02d".format(s / 60, s % 60)
}

/** El nombre del chip existe desde Android 12. */
private fun chip(): String = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MODEL else "?"
