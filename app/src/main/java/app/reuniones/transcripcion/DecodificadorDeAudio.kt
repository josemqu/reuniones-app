package app.reuniones.transcripcion

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.BufferedOutputStream
import java.io.File
import java.nio.ByteOrder

/**
 * Pasa una Grabación (cualquier audio que entienda Android) a un archivo PCM de 16 bits, 16 kHz, mono, little-endian.
 * Adaptador delgado sobre MediaCodec: la cuenta del remuestreo está en [Remuestreador].
 */
object DecodificadorDeAudio {

    /**
     * Escribe el audio en [salida]. [alAvanzar] recibe de 0 a 1 cuánto del audio se leyó; [seguir] se consulta seguido y,
     * si devuelve false, corta (lanzando lo que lance). Devuelve cuántas muestras escribió.
     */
    fun decodificar(ruta: String, salida: File, alAvanzar: (Float) -> Unit, seguir: () -> Unit): Long {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(ruta)
            val pista = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: error("El archivo no tiene audio")
            extractor.selectTrack(pista)
            val formato = extractor.getTrackFormat(pista)
            val duracionUs = if (formato.containsKey(MediaFormat.KEY_DURATION)) formato.getLong(MediaFormat.KEY_DURATION) else 0L
            codec = MediaCodec.createDecoderByType(formato.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(formato, null, null, 0)
            codec.start()
            return bombear(extractor, codec, formato, duracionUs, salida, alAvanzar, seguir)
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            extractor.release()
        }
    }

    private fun bombear(
        extractor: MediaExtractor,
        codec: MediaCodec,
        formato: MediaFormat,
        duracionUs: Long,
        salida: File,
        alAvanzar: (Float) -> Unit,
        seguir: () -> Unit,
    ): Long {
        var remuestreador = Remuestreador(formato.getInteger(MediaFormat.KEY_SAMPLE_RATE), formato.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
        var flotante = false
        var cortos = ShortArray(1 shl 16)
        var flotantes = FloatArray(1 shl 16)
        var remuestreadas = ShortArray(1 shl 14)
        var bytes = ByteArray(remuestreadas.size * 2)
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var finSalida = false
        var escritas = 0L
        var ultimoAviso = 0f
        BufferedOutputStream(salida.outputStream(), 1 shl 16).use { out ->
            while (!finSalida) {
                seguir()
                while (!finEntrada) {
                    val ie = codec.dequeueInputBuffer(0)
                    if (ie < 0) break
                    val n = extractor.readSampleData(codec.getInputBuffer(ie)!!, 0)
                    if (n < 0) {
                        codec.queueInputBuffer(ie, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        finEntrada = true
                    } else {
                        codec.queueInputBuffer(ie, 0, n, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
                var espera = 2_000L
                while (true) {
                    val io = codec.dequeueOutputBuffer(info, espera)
                    espera = 0
                    if (io == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val f = codec.outputFormat
                        remuestreador = Remuestreador(f.getInteger(MediaFormat.KEY_SAMPLE_RATE), f.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                        flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                        continue
                    }
                    if (io < 0) break
                    val buf = codec.getOutputBuffer(io)!!
                    buf.position(info.offset)
                    buf.limit(info.offset + info.size)
                    buf.order(ByteOrder.LITTLE_ENDIAN)
                    val n: Int
                    if (flotante) {
                        val fb = buf.asFloatBuffer()
                        n = fb.remaining()
                        if (flotantes.size < n) flotantes = FloatArray(n)
                        fb.get(flotantes, 0, n)
                        if (cortos.size < n) cortos = ShortArray(n)
                        for (i in 0 until n) cortos[i] = (flotantes[i] * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    } else {
                        val sb = buf.asShortBuffer()
                        n = sb.remaining()
                        if (cortos.size < n) cortos = ShortArray(n)
                        sb.get(cortos, 0, n)
                    }
                    if (remuestreadas.size < n + 2) {
                        remuestreadas = ShortArray(n + 2)
                        bytes = ByteArray(remuestreadas.size * 2)
                    }
                    val hechas = remuestreador.procesar(cortos, n, remuestreadas)
                    for (i in 0 until hechas) {
                        bytes[2 * i] = remuestreadas[i].toByte()
                        bytes[2 * i + 1] = (remuestreadas[i].toInt() shr 8).toByte()
                    }
                    out.write(bytes, 0, hechas * 2)
                    escritas += hechas
                    if (duracionUs > 0) {
                        val avance = (info.presentationTimeUs.toFloat() / duracionUs).coerceIn(0f, 1f)
                        if (avance - ultimoAviso >= 0.01f) {
                            ultimoAviso = avance
                            alAvanzar(avance)
                        }
                    }
                    codec.releaseOutputBuffer(io, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        finSalida = true
                        break
                    }
                }
            }
        }
        alAvanzar(1f)
        return escritas
    }
}
