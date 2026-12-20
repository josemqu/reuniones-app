package app.reuniones.grabacion

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import app.reuniones.reuniones.Grabador
import java.io.File

/**
 * Graba con el micrófono del teléfono: AAC mono a 64 kbps, en un archivo .m4a por Reunión,
 * dentro de filesDir/grabaciones/<id>/. Las pausas no quedan en el archivo.
 */
class GrabadorMediaRecorder(private val context: Context) : Grabador {

    private val carpeta = File(context.filesDir, "grabaciones")
    private var grabadora: MediaRecorder? = null
    private var archivo: File? = null

    override fun iniciar(reunionId: Long) {
        check(grabadora == null) { "Ya hay una Grabación en curso" }
        val destino = File(File(carpeta, reunionId.toString()).apply { mkdirs() }, "grabacion.m4a")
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
            nueva.setAudioSamplingRate(44_100)
            nueva.setAudioEncodingBitRate(64_000)
            nueva.setOutputFile(destino.path)
            nueva.prepare()
            nueva.start()
        } catch (e: Exception) {
            nueva.release()
            destino.delete()
            throw e
        }
        grabadora = nueva
        archivo = destino
    }

    /** MediaRecorder.pause() deja de escribir en el mismo archivo; resume() sigue ahí. */
    override fun pausar() {
        checkNotNull(grabadora) { "No hay Grabación en curso" }.pause()
    }

    override fun reanudar() {
        checkNotNull(grabadora) { "No hay Grabación en curso" }.resume()
    }

    override fun terminar(): String {
        val actual = checkNotNull(grabadora) { "No hay Grabación en curso" }
        try {
            actual.stop()
        } catch (_: RuntimeException) {
            // stop() falla si no llegó a grabar nada. El archivo queda vacío; igual se devuelve.
        } finally {
            actual.release()
            grabadora = null
        }
        return checkNotNull(archivo).path.also { archivo = null }
    }

    override fun borrar(ruta: String) {
        val grabacion = File(ruta)
        grabacion.delete()
        grabacion.parentFile?.takeIf { it.parentFile == carpeta }?.delete()
    }

    override fun borrarArchivos(reunionId: Long) {
        File(carpeta, reunionId.toString()).deleteRecursively()
    }
}
