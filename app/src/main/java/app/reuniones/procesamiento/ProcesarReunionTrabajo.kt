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
        val app = applicationContext as ReunionesApp
        // Android puede arrancar la app solo para este trabajo. Si la base no se pudo actualizar, la Reunión espera.
        if (!app.prepararBase()) return Result.retry()
        val reuniones = app.reuniones
        // Subir y transcribir una Grabación larga puede pasar los 10 minutos que Android
        // le da a un trabajo común. Como servicio en primer plano no tiene ese límite.
        // Si Android no deja empezarlo (app en segundo plano), los pasos cortos siguen igual. Transcribir en el teléfono no:
        // se cortaría a los 10 minutos y volvería a empezar sin terminar, así que espera y se reintenta más tarde.
        // La cola lo pide como trabajo acelerado (ver [ColaWorkManager]), que Android deja arrancar en primer plano.
        // Límite que queda: si Android niega el primer plano y la cuota de trabajo acelerado se agotó, la Reunión
        // queda esperando hasta que se abra la app, y nunca se corta a medias.
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Sin servicio en primer plano para procesar", e)
            if (!reuniones.sePuedeProcesarSinPrimerPlano(id)) return Result.retry()
        }
        return when (reuniones.procesar(id, exigiaInternet = inputData.getBoolean(EXIGE_INTERNET, true))) {
            ResultadoProcesamiento.TERMINADO -> Result.success()
            ResultadoProcesamiento.REINTENTAR_MAS_TARDE -> Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        infoDeProcesamiento(applicationContext, ID_NOTIFICACION_BASE + inputData.getLong(REUNION, 0).toInt(), R.string.notificacion_procesando)

    companion object {
        const val REUNION = "reunion"

        /** Si la cola pidió este trabajo con internet. Un trabajo viejo, sin el dato, cuenta como que sí. */
        const val EXIGE_INTERNET = "exige_internet"
        private const val TAG = "ProcesarReunion"
        private const val ID_NOTIFICACION_BASE = NOTIFICACION_DE_REUNION
    }
}

internal const val CANAL_DE_PROCESAMIENTO = "procesamiento"

/** La notificación de un trabajo de procesamiento en primer plano. Cada trabajo usa su propio [id], para no pisarse. */
internal fun infoDeProcesamiento(context: Context, id: Int, titulo: Int): ForegroundInfo {
    val manager = context.getSystemService(NotificationManager::class.java)
    manager.createNotificationChannel(
        NotificationChannel(CANAL_DE_PROCESAMIENTO, context.getString(R.string.canal_procesamiento), NotificationManager.IMPORTANCE_LOW),
    )
    val notificacion = NotificationCompat.Builder(context, CANAL_DE_PROCESAMIENTO)
        .setSmallIcon(R.drawable.ic_graphic_eq)
        .setContentTitle(context.getString(titulo))
        .setOngoing(true)
        .setSilent(true)
        .build()
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ForegroundInfo(id, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    } else {
        ForegroundInfo(id, notificacion)
    }
}
