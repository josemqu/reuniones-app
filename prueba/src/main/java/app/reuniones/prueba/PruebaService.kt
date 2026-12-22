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
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractor
import com.k2fsa.sherpa.onnx.SpeakerEmbeddingExtractorConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.File
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Corre la prueba en primer plano, para que siga con la pantalla apagada. */
class PruebaService : Service() {

    /** Un tramo con voz ya transcrito. Las posiciones son muestras a 16 kHz. */
    private class Segmento(val desde: Long, val muestras: Int, val texto: String) {
        val inicio get() = desde / 16000f
        val fin get() = (desde + muestras) / 16000f
    }

    private class Bateria(val porcentaje: Float, val grados: Float, val cargando: Boolean, val microAh: Int)

    @Volatile private var maxGrados = 0f
    @Volatile private var maxTermico = 0
    @Volatile private var maxPssMb = 0L
    @Volatile private var miradas = 0
    @Volatile private var miradasApagada = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, aviso("Empezando"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        val uri = intent?.getStringExtra("uri")?.let(Uri::parse)
        if (uri == null || Estado.corriendo.value) {
            if (!Estado.corriendo.value) parar()
            return START_NOT_STICKY
        }
        val hablantes = intent.getBooleanExtra("hablantes", false)
        val personas = intent.getIntExtra("personas", 0)
        val hilos = intent.getIntExtra("hilos", 4)
        Estado.iniciar(this)
        Estado.cancelar = false
        Estado.corriendo.value = true
        thread(name = "prueba") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val candado = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "prueba:transcribir")
            candado.acquire(6 * 60 * 60 * 1000L)
            try {
                correr(uri, hablantes, personas, hilos)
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

    private fun correr(uri: Uri, conHablantes: Boolean, personas: Int, hilos: Int) {
        Estado.nuevoRegistro()
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        Estado.linea("=== PRUEBA DE TRANSCRIPCION LOCAL 2 ===")
        Estado.linea("Telefono: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, chip ${chip()}")
        Estado.linea("Modelo: sherpa-onnx 2.0.4, Parakeet TDT 0.6B v3 int8, CPU, $hilos hilos")
        Estado.linea("Separar Hablantes: " + (if (conHablantes) "si" else "no") + ". Personas que hablaron segun el usuario: " + (if (personas > 0) "$personas" else "no se sabe"))
        val b0 = bateria()
        Estado.linea("Bateria al empezar: %.0f %%, %.1f C, %s, %d uAh".format(Locale.US, b0.porcentaje, b0.grados, if (b0.cargando) "ENCHUFADO" else "sin enchufar", b0.microAh))

        var vigilar = true
        val vigia = thread(name = "vigia") {
            while (vigilar) {
                runCatching {
                    maxGrados = max(maxGrados, bateria().grados)
                    maxTermico = max(maxTermico, pm.currentThermalStatus)
                    maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
                    miradas++
                    if (!pm.isInteractive) miradasApagada++
                }
                runCatching { Thread.sleep(5_000) }
            }
        }
        val tTotal = SystemClock.elapsedRealtime()
        val crudo = File(cacheDir, "audio.raw")
        val archivoHablantes = Estado.archivoHablantes(this)
        archivoHablantes.writeText("")
        try {
            // 1. Pasar el audio a 16 kHz mono.
            paso("Leyendo el audio")
            var t = SystemClock.elapsedRealtime()
            val segundosAudio = decodificar(uri, crudo)
            Estado.linea("Audio: %s (%.0f s). LEER el audio tardo %.1f s".format(Locale.US, reloj(segundosAudio.toFloat()), segundosAudio, seg(t)))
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
            var finAnterior = 0L
            var conRelleno = 0
            val lector = RandomAccessFile(crudo, "r")

            fun vaciar() {
                while (!vad.empty()) {
                    val tramo = vad.front()
                    vad.pop()
                    // El corte por silencios a veces empieza tarde y pierde la primera palabra.
                    // Si antes del tramo hay un hueco, se suma hasta 0,2 s de ese hueco.
                    val hueco = tramo.start - finAnterior
                    val relleno = if (hueco > 800) min(3200L, hueco) else 0L
                    val desde = tramo.start - relleno
                    val cuantas = tramo.samples.size + relleno.toInt()
                    val audio = if (relleno > 0) leerMuestras(lector, desde, cuantas) else tramo.samples
                    if (relleno > 0) conRelleno++
                    finAnterior = tramo.start + tramo.samples.size
                    val flujo = reconocedor.createStream()
                    flujo.acceptWaveform(audio, 16000)
                    reconocedor.decode(flujo)
                    val r = reconocedor.getResult(flujo)
                    flujo.release()
                    segundosDeVoz += tramo.samples.size / 16000f
                    tokensConTiempo += r.timestamps.size
                    val texto = r.text.trim().replace('\n', ' ')
                    if (texto.isNotEmpty()) {
                        val s = Segmento(desde, cuantas, texto)
                        segmentos.add(s)
                        archivoTexto.appendText("[${reloj(s.inicio)}] $texto\n")
                    }
                    val ahora = SystemClock.elapsedRealtime()
                    if (ahora - ultimoAviso > 5000) {
                        ultimoAviso = ahora
                        paso("Transcribiendo ${reloj(desde / 16000f)} de ${reloj(segundosAudio.toFloat())}")
                    }
                }
            }

            BufferedInputStream(crudo.inputStream(), 1 shl 16).use { entrada ->
                val bytes = ByteArray(1024)
                while (!Estado.cancelar) {
                    val n = leerLleno(entrada, bytes)
                    if (n <= 0) break
                    vad.acceptWaveform(aFlotantes(bytes, n / 2))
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
            Estado.linea("TRANSCRIBIR tardo %.1f s para %.0f s de audio. Velocidad %.3f".format(Locale.US, sTranscribir, segundosAudio, sTranscribir / segundosAudio))
            Estado.linea("Tramos con voz: ${segmentos.size} ($conRelleno con relleno), voz total %.0f s, palabras $palabras, tiempos por token: $tokensConTiempo".format(Locale.US, segundosDeVoz))
            medidas("despues de transcribir", b0)

            if (conHablantes) {
                val umbrales = listOf(0.3f, 0.4f, 0.5f, 0.6f, 0.7f, 0.8f)

                // 4. Forma B: una huella de voz por tramo, y agrupar las huellas parecidas.
                for (modelo in listOf("titanet_small.onnx", "campplus.onnx", "titanet_large.onnx")) {
                    if (Estado.cancelar) return cancelado()
                    paso("Hablantes, forma B, $modelo")
                    t = SystemClock.elapsedRealtime()
                    val huellas = huellas(m(modelo), hilos, segmentos, lector)
                    val sHuellas = seg(t)
                    Estado.linea("FORMA B con $modelo: las huellas de ${segmentos.size} tramos tardaron %.1f s (${huellas.count { it == null }} tramos muy cortos sin huella)".format(Locale.US, sHuellas))
                    t = SystemClock.elapsedRealtime()
                    for (u in umbrales) {
                        val etiquetas = agrupar(huellas, u, 0)
                        Estado.linea("  B $modelo umbral %.1f: ".format(Locale.US, u) + reparto(etiquetas, segmentos))
                        archivoHablantes.appendText("B|$modelo|umbral %.1f|".format(Locale.US, u) + etiquetas.joinToString(",") + "\n")
                    }
                    if (personas > 0) {
                        val etiquetas = agrupar(huellas, 0f, personas)
                        Estado.linea("  B $modelo con $personas personas fijas: " + reparto(etiquetas, segmentos))
                        archivoHablantes.appendText("B|$modelo|fijo $personas|" + etiquetas.joinToString(",") + "\n")
                    }
                    Estado.linea("  agrupar todo tardo %.1f s".format(Locale.US, seg(t)))
                }
                medidas("despues de la forma B", b0)

                // 5. Forma A: el separador completo (pyannote), solo en los primeros 6 minutos.
                val ventana = min(crudo.length() / 2, 6L * 60 * 16000).toInt()
                val muestras = leerMuestras(lector, 0, ventana)
                val enVentana = segmentos.filter { it.desde < ventana }
                Estado.linea("FORMA A: primeros %.0f s de audio, ${enVentana.size} tramos".format(Locale.US, ventana / 16000f))
                for (modelo in listOf("titanet_small.onnx", "campplus.onnx")) {
                    val pruebas = ArrayList<Pair<Float, Int>>()
                    pruebas.add(0.7f to -1)
                    pruebas.add(0.9f to -1)
                    if (personas > 0) pruebas.add(0.5f to personas)
                    for ((u, k) in pruebas) {
                        if (Estado.cancelar) return cancelado()
                        val nombre = if (k > 0) "fijo $k" else "umbral %.1f".format(Locale.US, u)
                        paso("Hablantes, forma A, $modelo, $nombre")
                        t = SystemClock.elapsedRealtime()
                        val separador = OfflineSpeakerDiarization(
                            null,
                            OfflineSpeakerDiarizationConfig(
                                segmentation = OfflineSpeakerSegmentationModelConfig(
                                    pyannote = OfflineSpeakerSegmentationPyannoteModelConfig(model = m("segmentation.onnx")),
                                    numThreads = hilos,
                                    provider = "cpu",
                                ),
                                embedding = SpeakerEmbeddingExtractorConfig(model = m(modelo), numThreads = hilos, provider = "cpu"),
                                clustering = FastClusteringConfig(numClusters = k, threshold = u),
                                minDurationOn = 0.3f,
                                minDurationOff = 0.5f,
                            ),
                        )
                        val turnos = separador.process(muestras)
                        separador.release()
                        val etiquetas = IntArray(enVentana.size) { i ->
                            val s = enVentana[i]
                            val suma = HashMap<Int, Float>()
                            for (tu in turnos) {
                                val cruce = min(s.fin, tu.end) - max(s.inicio, tu.start)
                                if (cruce > 0) suma[tu.speaker] = (suma[tu.speaker] ?: 0f) + cruce
                            }
                            suma.maxByOrNull { it.value }?.key ?: -1
                        }
                        Estado.linea("  A $modelo $nombre: tardo %.1f s, ${turnos.size} turnos, ".format(Locale.US, seg(t)) + reparto(etiquetas, enVentana))
                        archivoHablantes.appendText("A|$modelo|$nombre|" + etiquetas.joinToString(",") + "\n")
                    }
                }
                medidas("despues de la forma A", b0)
            }
            lector.close()
            Estado.linea("TOTAL: %.1f s. Memoria maxima: $maxPssMb MB".format(Locale.US, seg(tTotal)))
            Estado.linea("=== FIN ===")
        } finally {
            vigilar = false
            vigia.interrupt()
            crudo.delete()
        }
    }

    /** Una huella de voz por tramo, de largo 1. Los tramos de menos de medio segundo quedan sin huella. */
    private fun huellas(modelo: String, hilos: Int, segmentos: List<Segmento>, lector: RandomAccessFile): Array<FloatArray?> {
        val extractor = SpeakerEmbeddingExtractor(
            null,
            SpeakerEmbeddingExtractorConfig(model = modelo, numThreads = hilos, provider = "cpu"),
        )
        val salida = arrayOfNulls<FloatArray>(segmentos.size)
        for ((i, s) in segmentos.withIndex()) {
            if (Estado.cancelar) break
            if (s.muestras < 8000) continue
            val flujo = extractor.createStream()
            flujo.acceptWaveform(leerMuestras(lector, s.desde, s.muestras), 16000)
            flujo.inputFinished()
            if (extractor.isReady(flujo)) {
                val h = extractor.compute(flujo)
                var norma = 0f
                for (x in h) norma += x * x
                norma = sqrt(norma)
                if (norma > 0f) {
                    for (j in h.indices) h[j] = h[j] / norma
                    salida[i] = h
                }
            }
            flujo.release()
        }
        extractor.release()
        return salida
    }

    /**
     * Junta las huellas parecidas (distancia coseno, promedio entre grupos).
     * Con [fijos] mayor que 0 para en esa cantidad de grupos; si no, para cuando la distancia pasa el [umbral].
     * El grupo 0 es el más grande. Un tramo sin huella queda en -1.
     */
    private fun agrupar(huellas: Array<FloatArray?>, umbral: Float, fijos: Int): IntArray {
        val indices = huellas.indices.filter { huellas[it] != null }
        val n = indices.size
        val etiquetas = IntArray(huellas.size) { -1 }
        if (n == 0) return etiquetas
        val d = Array(n) { i ->
            FloatArray(n) { j ->
                val a = huellas[indices[i]]!!
                val b = huellas[indices[j]]!!
                var p = 0f
                for (x in a.indices) p += a[x] * b[x]
                1f - p
            }
        }
        val grupos = ArrayList<MutableList<Int>>()
        for (i in 0 until n) grupos.add(mutableListOf(i))
        while (grupos.size > 1) {
            if (fijos > 0 && grupos.size <= fijos) break
            var mejor = Float.MAX_VALUE
            var a = -1
            var b = -1
            for (i in 0 until grupos.size) {
                for (j in i + 1 until grupos.size) {
                    var suma = 0f
                    for (x in grupos[i]) for (y in grupos[j]) suma += d[x][y]
                    val media = suma / (grupos[i].size * grupos[j].size)
                    if (media < mejor) {
                        mejor = media
                        a = i
                        b = j
                    }
                }
            }
            if (fijos <= 0 && mejor > umbral) break
            grupos[a].addAll(grupos[b])
            grupos.removeAt(b)
        }
        grupos.sortByDescending { it.size }
        for ((g, lista) in grupos.withIndex()) for (x in lista) etiquetas[indices[x]] = g
        return etiquetas
    }

    /** Cuántos Hablantes hay y cómo se reparte el tiempo de voz entre los más grandes. */
    private fun reparto(etiquetas: IntArray, segmentos: List<Segmento>): String {
        val tiempo = HashMap<Int, Float>()
        var total = 0f
        for ((i, e) in etiquetas.withIndex()) {
            val dura = segmentos[i].muestras / 16000f
            total += dura
            if (e >= 0) tiempo[e] = (tiempo[e] ?: 0f) + dura
        }
        if (total <= 0f) return "sin voz"
        val partes = tiempo.values.sortedDescending().map { it * 100f / total }
        val conPeso = partes.count { it >= 2f }
        return "${tiempo.size} Hablantes, $conPeso con 2 % o mas de la voz. Reparto: " +
            partes.take(8).joinToString(" ") { "%.0f%%".format(Locale.US, it) }
    }

    private fun cancelado() {
        Estado.linea("Prueba cancelada")
    }

    private fun medidas(cuando: String, b0: Bateria) {
        val b = bateria()
        maxGrados = max(maxGrados, b.grados)
        maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
        val apagada = if (miradas > 0) miradasApagada * 100 / miradas else 0
        Estado.linea(
            "Medidas $cuando: bateria %.0f %% (gasto %.0f puntos, %d mAh), %.1f C ahora, %.1f C maximo, termico maximo $maxTermico, memoria maxima $maxPssMb MB, pantalla apagada el $apagada %% del tiempo%s".format(
                Locale.US, b.porcentaje, b0.porcentaje - b.porcentaje, (b0.microAh - b.microAh) / 1000, b.grados, maxGrados,
                if (b.cargando) " (ENCHUFADO: la bateria no sirve como medida)" else "",
            ),
        )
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
        val codec = MediaCodec.createDecoderByType(mime)
        Estado.linea("Formato del audio: $mime, $hz Hz, $canales canales. Decodificador: ${codec.name}")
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
        var cortos = ShortArray(8192)
        var flotantes = FloatArray(8192)
        val bytes = ByteArray(1 shl 16)
        var pos = 0
        BufferedOutputStream(salida.outputStream(), 1 shl 16).use { out ->
            while (!finSalida && !Estado.cancelar) {
                // Darle al decodificador toda la entrada que acepte.
                while (!finEntrada) {
                    val ie = codec.dequeueInputBuffer(0)
                    if (ie < 0) break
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
                // Sacar toda la salida que haya.
                var espera = 2_000L
                while (true) {
                    val io = codec.dequeueOutputBuffer(info, espera)
                    espera = 0
                    if (io == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        hz = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        canales = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        paso = hz / 16000.0
                        borde = leidas + paso
                        continue
                    }
                    if (io < 0) break
                    val buf = codec.getOutputBuffer(io)!!
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    buf.order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    val n: Int
                    if (flotante) {
                        val fb = buf.asFloatBuffer()
                        n = fb.remaining()
                        if (flotantes.size < n) flotantes = FloatArray(n)
                        fb.get(flotantes, 0, n)
                    } else {
                        val sb = buf.asShortBuffer()
                        n = sb.remaining()
                        if (cortos.size < n) cortos = ShortArray(n)
                        sb.get(cortos, 0, n)
                    }
                    var i = 0
                    while (i + canales <= n) {
                        var s = 0.0
                        for (c in 0 until canales) s += if (flotante) flotantes[i + c] * 32767.0 else cortos[i + c].toDouble()
                        i += canales
                        suma += s / canales
                        cuenta++
                        leidas++
                        if (leidas >= borde) {
                            val x = (suma / cuenta).toInt().coerceIn(-32768, 32767)
                            if (pos + 2 > bytes.size) {
                                out.write(bytes, 0, pos)
                                pos = 0
                            }
                            bytes[pos++] = x.toByte()
                            bytes[pos++] = (x shr 8).toByte()
                            suma = 0.0
                            cuenta = 0
                            borde += paso
                            escritas++
                        }
                    }
                    codec.releaseOutputBuffer(io, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        finSalida = true
                        break
                    }
                }
            }
            out.write(bytes, 0, pos)
        }
        codec.stop()
        codec.release()
        extractor.release()
        return escritas / 16000.0
    }

    private fun leerMuestras(lector: RandomAccessFile, desde: Long, cuantas: Int): FloatArray {
        val inicio = max(0L, desde)
        val posibles = min(cuantas.toLong(), lector.length() / 2 - inicio).toInt().coerceAtLeast(0)
        val bytes = ByteArray(posibles * 2)
        lector.seek(inicio * 2)
        lector.readFully(bytes)
        return aFlotantes(bytes, posibles)
    }

    private fun aFlotantes(bytes: ByteArray, cuantas: Int): FloatArray {
        val salida = FloatArray(cuantas)
        for (i in 0 until cuantas) {
            val bajo = bytes[2 * i].toInt() and 0xff
            val alto = bytes[2 * i + 1].toInt()
            salida[i] = ((alto shl 8) or bajo) / 32768f
        }
        return salida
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
