package app.reuniones.procesamiento

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.reuniones.R
import app.reuniones.ReunionesApp
import app.reuniones.reuniones.ResultadoProcesamiento

/**
 * Adaptador delgado entre WorkManager y [app.reuniones.conversaciones.Conversaciones.procesar].
 * La cola ([ColaWorkManager]) le pasa el id de la Conversación con la misma clave que a una Reunión.
 * Su notificación usa otro rango de números que la de las Reuniones, así una Reunión y una Conversación con el mismo id no se pisan.
 */
class ProcesarConversacionTrabajo(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getLong(ProcesarReunionTrabajo.REUNION, -1)
        if (id < 0) return Result.failure()
        val app = applicationContext as ReunionesApp
        // Android puede arrancar la app solo para este trabajo. Si la base no se pudo actualizar, la Conversación espera.
        if (!app.prepararBase()) return Result.retry()
        // Transcribir muchos audios, o un Resumen largo, puede pasar los 10 minutos de un trabajo común: como servicio en
        // primer plano no tiene ese límite. Si Android no deja empezarlo, el trabajo corre igual y lo peor es que lo corte
        // y WorkManager lo reintente, salvo al transcribir en el teléfono, que espera (igual que una Reunión).
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Sin servicio en primer plano para procesar", e)
            if (!app.conversaciones.sePuedeProcesarSinPrimerPlano(id)) return Result.retry()
        }
        val exigiaInternet = inputData.getBoolean(ProcesarReunionTrabajo.EXIGE_INTERNET, true)
        return when (app.conversaciones.procesar(id, exigiaInternet)) {
            ResultadoProcesamiento.TERMINADO -> Result.success()
            ResultadoProcesamiento.REINTENTAR_MAS_TARDE -> Result.retry()
        }
    }

    override suspend fun getForegroundInfo(): ForegroundInfo =
        infoDeProcesamiento(
            applicationContext,
            ID_NOTIFICACION_BASE + inputData.getLong(ProcesarReunionTrabajo.REUNION, 0).toInt(),
            R.string.notificacion_procesando_conversacion,
        )

    private companion object {
        const val TAG = "ProcesarConversacion"
        const val ID_NOTIFICACION_BASE = NOTIFICACION_DE_CONVERSACION
    }
}
