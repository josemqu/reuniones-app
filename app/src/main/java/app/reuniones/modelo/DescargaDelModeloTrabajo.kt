package app.reuniones.modelo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.reuniones.R
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/**
 * Adaptador delgado: baja los archivos del modelo con WorkManager, solo con wifi, con [BajadorDeArchivos].
 * Un corte de red reintenta solo; falta de espacio, un archivo que ya no está o un servidor que sigue caído
 * terminan con un mensaje.
 */
class DescargaDelModeloTrabajo(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result {
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Sin servicio en primer plano para descargar", e)
        }
        val bajador = BajadorDeArchivos(cliente, ArchivosParaBajar.carpeta(applicationContext), ArchivosParaBajar.lista)
        return try {
            withContext(Dispatchers.IO) { bajador.bajar(::avisar) }
            Result.success()
        } catch (e: DescargaFallida) {
            Result.failure(workDataOf(MENSAJE to e.message))
        } catch (e: IOException) {
            Log.w(TAG, "La descarga se cortó", e)
            // Sin red o se cortó: vuelve a intentar y sigue donde quedó. Un servidor caído no se reintenta sin fin.
            if (debeReintentar(e, runAttemptCount)) {
                Result.retry()
            } else {
                Result.failure(workDataOf(MENSAJE to "El servidor del modelo no responde (${e.message}). Probá más tarde."))
            }
        }
    }

    private suspend fun avisar(bajados: Long) {
        setProgress(workDataOf(BAJADOS to bajados))
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.notify(ID_NOTIFICACION, notificacion(bajados))
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val id = ID_NOTIFICACION
        val notificacion = notificacion(ArchivosParaBajar.bytesBajados(applicationContext))
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notificacion)
        }
    }

    private fun notificacion(bajados: Long): android.app.Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CANAL, applicationContext.getString(R.string.canal_descarga_modelo), NotificationManager.IMPORTANCE_LOW),
        )
        val porMil = (bajados * PROGRESO_MAXIMO / ArchivosParaBajar.totalEnBytes).toInt()
        return NotificationCompat.Builder(applicationContext, CANAL)
            .setSmallIcon(R.drawable.ic_graphic_eq)
            .setContentTitle(applicationContext.getString(R.string.notificacion_descargando_modelo))
            .setProgress(PROGRESO_MAXIMO, porMil, false)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        /** Cuántos bytes lleva bajados, en el progreso del trabajo. */
        const val BAJADOS = "bajados"

        /** La causa de un fallo que no se arregla reintentando, en la salida del trabajo. */
        const val MENSAJE = "mensaje"
        private const val TAG = "DescargaDelModelo"
        private const val CANAL = "descarga-modelo"

        /** El id de la notificación de la descarga. Los de procesamiento empiezan en 1000, así que no chocan. */
        private const val ID_NOTIFICACION = 900

        /** La barra de la notificación va de 0 a 1000: décimas de porcentaje. */
        private const val PROGRESO_MAXIMO = 1000
    }
}
