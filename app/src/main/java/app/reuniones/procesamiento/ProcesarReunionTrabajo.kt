package app.reuniones.procesamiento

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
import app.reuniones.R
import app.reuniones.ReunionesApp
import app.reuniones.reuniones.ResultadoProcesamiento

/**
 * Adaptador delgado entre WorkManager y [app.reuniones.reuniones.Reuniones.procesar].
 * Toda la lógica de pasos, errores y reintentos está en el núcleo.
 */
class ProcesarReunionTrabajo(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(REUNION, -1)
        if (id < 0) return Result.failure()
        // Subir y transcribir una Grabación larga puede pasar los 10 minutos que Android
        // le da a un trabajo común. Como servicio en primer plano no tiene ese límite.
        // Si Android no deja empezarlo (app en segundo plano), se sigue igual.
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Sin servicio en primer plano para procesar", e)
        }
        val reuniones = (applicationContext as ReunionesApp).reuniones
        return when (reuniones.procesar(id, intento = runAttemptCount)) {
            ResultadoProcesamiento.TERMINADO -> Result.success()
            ResultadoProcesamiento.REINTENTAR_MAS_TARDE -> Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CANAL,
                applicationContext.getString(R.string.canal_procesamiento),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notificacion = NotificationCompat.Builder(applicationContext, CANAL)
            .setSmallIcon(R.drawable.ic_graphic_eq)
            .setContentTitle(applicationContext.getString(R.string.notificacion_procesando))
            .setOngoing(true)
            .setSilent(true)
            .build()
        val id = ID_NOTIFICACION_BASE + inputData.getLong(REUNION, 0).toInt()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notificacion)
        }
    }

    companion object {
        const val REUNION = "reunion"
        private const val TAG = "ProcesarReunion"
        private const val CANAL = "procesamiento"
        private const val ID_NOTIFICACION_BASE = 1000
    }
}
