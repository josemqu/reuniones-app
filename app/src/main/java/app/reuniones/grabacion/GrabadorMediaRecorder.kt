package app.reuniones.grabacion

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import app.reuniones.reuniones.AudioACargar
import app.reuniones.reuniones.GrabacionCargada
import app.reuniones.reuniones.GrabacionRecuperada
import app.reuniones.reuniones.Grabador
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.time.Duration
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Graba con el micrófono del teléfono: AAC mono a 64 kbps, en pedazos de [DURACION_PEDAZO]
 * dentro de filesDir/grabaciones/<id>/ (parte-001.m4a, parte-002.m4a…).
 *
 * Un .m4a que no se cerró con stop() no se puede leer. Por eso los pedazos: si la app se cierra
 * de golpe, solo se pierde el pedazo que se estaba escribiendo. Al procesar, [unir] los junta
 * en grabacion.m4a sin recodificar.
 *
 * Se usa desde el hilo principal (el servicio de Grabación); el corte de pedazos también corre ahí.
 */
class GrabadorMediaRecorder(private val context: Context) : Grabador {

    private val carpeta = File(context.filesDir, "grabaciones")
    private val hilo = Handler(Looper.getMainLooper())
    private var grabadora: MediaRecorder? = null

    /** El pedazo que está escribiendo [grabadora]. */
    private var pedazoActual: File? = null
    private var carpetaReunion: File? = null
    private var pausada = false
    private var guardado: Duration? = null

    override fun nivel(): Float {
        val actual = grabadora ?: return 0f
        if (pausada) return 0f
        // getMaxAmplitude da el pico desde la última llamada, de 0 a 32767. La escala es logarítmica, como el oído.
        val pico = try { actual.maxAmplitude } catch (e: RuntimeException) { 0 }
        if (pico <= 0) return 0f
        val db = 20.0 * kotlin.math.log10(pico / 32767.0)
        return ((db + PISO_DB) / PISO_DB).coerceIn(0.0, 1.0).toFloat()
    }

    override fun ultimoGuardado(): Duration? = guardado

    /** Cierra el pedazo actual y abre el siguiente. En pausa no hay audio nuevo: espera. */
    private val cortar = object : Runnable {
        override fun run() {
            if (carpetaReunion == null) return
            if (!pausada) {
                cerrarPedazo()
                try {
                    empezarPedazo()
                } catch (e: Exception) {
                    // El micrófono quedó ocupado: se prueba de nuevo en el próximo corte.
                    Log.e(TAG, "No se pudo abrir el pedazo siguiente", e)
                }
            }
            hilo.postDelayed(this, DURACION_PEDAZO.toMillis())
        }
    }

    override fun iniciar(reunionId: Long) {
        check(carpetaReunion == null) { "Ya hay una Grabación en curso" }
        guardado = null
        val destino = File(carpeta, reunionId.toString()).apply { mkdirs() }
        carpetaReunion = destino
        pausada = false
        try {
            empezarPedazo()
        } catch (e: Exception) {
            carpetaReunion = null
            destino.deleteRecursively()
            throw e
        }
        hilo.postDelayed(cortar, DURACION_PEDAZO.toMillis())
    }

    private fun empezarPedazo() {
        val destino = checkNotNull(carpetaReunion)
        val numero = (pedazos(destino).lastOrNull()?.name?.filter(Char::isDigit)?.toIntOrNull() ?: 0) + 1
        val archivo = File(destino, "parte-%03d.m4a".format(numero))
        val nueva = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION") MediaRecorder()
        }
        try {
            nueva.setAudioSource(MediaRecorder.AudioSource.MIC)
            nueva.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            nueva.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            nueva.setAudioChannels(1)
            // Todos los pedazos con el mismo formato, para poder unirlos sin recodificar.
            nueva.setAudioSamplingRate(MUESTREO_POR_DEFECTO)
            nueva.setAudioEncodingBitRate(64_000)
            nueva.setOutputFile(archivo.path)
            nueva.prepare()
            nueva.start()
        } catch (e: Exception) {
            nueva.release()
            archivo.delete()
            throw e
        }
        grabadora = nueva
        pedazoActual = archivo
    }

    /**
     * Cierra el pedazo en curso. Si no llegó a grabar nada, stop() falla. Solo entonces, y solo
     * si el pedazo quedó ilegible, se borra: un pedazo con audio sano se conserva.
     */
    private fun cerrarPedazo() {
        val actual = grabadora ?: return
        val archivo = pedazoActual
        grabadora = null
        pedazoActual = null
        try {
            actual.stop()
            guardado = RelojDelSistema.marca()
        } catch (e: RuntimeException) {
            if (archivo != null && duracion(archivo) == null) {
                Log.w(TAG, "Pedazo sin audio descartado: ${archivo.name}", e)
                archivo.delete()
            } else {
                Log.w(TAG, "stop() falló, pero el pedazo se puede leer: se conserva", e)
            }
        } finally {
            actual.release()
        }
    }

    /** MediaRecorder.pause() deja de escribir en el mismo pedazo; resume() sigue ahí. */
    override fun pausar() {
        checkNotNull(carpetaReunion) { "No hay Grabación en curso" }
        grabadora?.pause()
        pausada = true
    }

    override fun reanudar() {
        checkNotNull(carpetaReunion) { "No hay Grabación en curso" }
        val actual = grabadora
        if (actual != null) actual.resume() else empezarPedazo()
        pausada = false
    }

    override fun terminar(): String {
        val destino = checkNotNull(carpetaReunion) { "No hay Grabación en curso" }
        hilo.removeCallbacks(cortar)
        try {
            cerrarPedazo()
        } finally {
            // Aunque cerrar falle, el Grabador queda libre para la próxima Grabación.
            carpetaReunion = null
            pausada = false
        }
        return File(destino, UNIDA).path
    }

    override fun recuperar(reunionId: Long): GrabacionRecuperada? {
        val destino = File(carpeta, reunionId.toString())
        var total = Duration.ZERO
        for (pedazo in pedazos(destino)) {
            val duracion = duracion(pedazo)
            if (duracion == null) {
                // Quedó a medio escribir cuando se cerró la app.
                Log.w(TAG, "Pedazo ilegible descartado: ${pedazo.name}")
                pedazo.delete()
            } else {
                total += duracion
            }
        }
        val unida = File(destino, UNIDA)
        // Sin pedazos pero ya unida (la app se cerró después de unir): la duración es la del archivo.
        if (total.isZero && unida.exists()) total = duracion(unida) ?: Duration.ZERO
        if (total.isZero && !unida.exists()) {
            destino.deleteRecursively()
            return null
        }
        return GrabacionRecuperada(unida.path, total)
    }

    override fun faltaUnir(ruta: String): Boolean =
        File(ruta).parentFile?.let { pedazos(it).isNotEmpty() } ?: false

    override fun unir(ruta: String) {
        val final = File(ruta)
        val partes = final.parentFile?.let(::pedazos).orEmpty()
        if (partes.isEmpty()) {
            if (final.exists()) return
            throw IOException("La Grabación no tiene pedazos")
        }
        val temporal = File(final.parentFile, "uniendo.m4a")
        temporal.delete()
        if (partes.size == 1) {
            partes[0].copyTo(temporal, overwrite = true)
        } else {
            unirConMuxer(partes, temporal)
        }
        final.delete()
        if (!temporal.renameTo(final)) throw IOException("No se pudo guardar la Grabación unida")
        partes.forEach { it.delete() }
    }

    /** Copia las muestras de audio de cada pedazo, una detrás de otra, sin recodificar. */
    private fun unirConMuxer(partes: List<File>, destino: File) {
        val muxer = MediaMuxer(destino.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var pista = -1
        var desfaseUs = 0L
        val info = MediaCodec.BufferInfo()
        var buffer = ByteBuffer.allocate(64 * 1024)
        try {
            for (parte in partes) {
                val extractor = MediaExtractor()
                try {
                    extractor.setDataSource(parte.path)
                    val indice = (0 until extractor.trackCount).firstOrNull {
                        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                    }
                    if (indice == null) {
                        Log.w(TAG, "Pedazo sin audio: ${parte.name}")
                        continue
                    }
                    extractor.selectTrack(indice)
                    val formato = extractor.getTrackFormat(indice)
                    if (formato.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        val maximo = formato.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
                        if (maximo > buffer.capacity()) buffer = ByteBuffer.allocate(maximo)
                    }
                    if (pista < 0) {
                        pista = muxer.addTrack(formato)
                        muxer.start()
                    }
                    val cuadroUs = cuadroAacUs(formato)
                    var ultimoUs = 0L
                    while (true) {
                        val tamano = extractor.readSampleData(buffer, 0)
                        if (tamano < 0) break
                        ultimoUs = extractor.sampleTime
                        info.set(0, tamano, desfaseUs + ultimoUs, MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        muxer.writeSampleData(pista, buffer, info)
                        extractor.advance()
                    }
                    // El pedazo siguiente empieza un cuadro AAC después de la última muestra.
                    desfaseUs += ultimoUs + cuadroUs
                } catch (e: IOException) {
                    Log.w(TAG, "Pedazo ilegible al unir: ${parte.name}", e)
                } finally {
                    extractor.release()
                }
            }
            if (pista < 0) throw IOException("Ningún pedazo se pudo leer")
            muxer.stop()
        } finally {
            muxer.release()
        }
    }

    private fun duracion(pedazo: File): Duration? {
        val lector = MediaMetadataRetriever()
        return try {
            lector.setDataSource(pedazo.path)
            lector.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()
                ?.takeIf { it > 0 }
                ?.let(Duration::ofMillis)
        } catch (_: Exception) {
            null
        } finally {
            lector.release()
        }
    }

    override fun borrar(ruta: String) {
        val grabacion = File(ruta)
        grabacion.delete()
        val carpetaDeLaReunion = grabacion.parentFile ?: return
        if (carpetaDeLaReunion.parentFile == carpeta) {
            pedazos(carpetaDeLaReunion).forEach { it.delete() }
            carpetaDeLaReunion.delete()
        }
    }

    private fun pedazos(carpetaDeLaReunion: File): List<File> =
        carpetaDeLaReunion.listFiles { f -> f.name.startsWith("parte-") && f.name.endsWith(".m4a") }
            ?.sortedBy { it.name }
            .orEmpty()

    companion object {
        private const val TAG = "Grabador"
        private const val UNIDA = "grabacion.m4a"

        /** Cada cuánto se cierra un pedazo. Es lo más que se pierde si la app se cierra de golpe. */
        val DURACION_PEDAZO: Duration = Duration.ofMinutes(5)

        /** Por debajo de -50 dB se muestra silencio en el medidor. */
        private const val PISO_DB = 50.0

        /** Muestras por cuadro AAC. */
        private const val MUESTRAS_POR_CUADRO = 1_024L

        /** Muestras por segundo si el pedazo no lo dice (las que se piden al grabar). */
        private const val MUESTREO_POR_DEFECTO = 44_100

        /** Cuánto dura un cuadro AAC con el muestreo real del pedazo: a 44,1 kHz, unos 23 ms. */
        private fun cuadroAacUs(formato: MediaFormat): Long {
            val muestreo = if (formato.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                formato.getInteger(MediaFormat.KEY_SAMPLE_RATE).takeIf { it > 0 } ?: MUESTREO_POR_DEFECTO
            } else {
                MUESTREO_POR_DEFECTO
            }
            return MUESTRAS_POR_CUADRO * 1_000_000L / muestreo
        }
    }

    /** Copia el audio en la carpeta de la Reunión, con su extensión, y lee cuánto dura. */
    override suspend fun cargar(reunionId: Long, audio: AudioACargar): GrabacionCargada = withContext(Dispatchers.IO) {
        val destino = File(carpeta, reunionId.toString()).apply { mkdirs() }
        val extension = audio.nombre.substringAfterLast('.', "").lowercase().filter(Char::isLetterOrDigit).take(5)
        val copia = File(destino, if (extension.isEmpty()) "cargada" else "cargada.$extension")
        audio.abrir().use { entrada -> copia.outputStream().use { entrada.copyTo(it) } }
        val duracion = duracion(copia) ?: throw IOException("No se pudo leer la duración del audio")
        GrabacionCargada(copia.path, duracion)
    }

    override fun borrarArchivos(reunionId: Long) {
        File(carpeta, reunionId.toString()).deleteRecursively()
    }
}
