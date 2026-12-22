package app.reuniones.procesamiento

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.reuniones.reuniones.ColaDeProcesamiento
import java.util.concurrent.TimeUnit

/**
 * Procesa cada Reunión con WorkManager: con internet (salvo la Transcripción en el teléfono, que no lo pide), aunque se cierre la app,
 * y con reintentos que esperan cada vez más (30 s, 1 min, 2 min…).
 */
class ColaWorkManager(context: Context) : ColaDeProcesamiento {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun programar(reunionId: Long, deNuevo: Boolean, necesitaInternet: Boolean) {
        val red = if (necesitaInternet) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
        val pedido = OneTimeWorkRequestBuilder<ProcesarReunionTrabajo>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(red).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(ProcesarReunionTrabajo.REUNION to reunionId))
            .build()
        workManager.enqueueUniqueWork(
            nombre(reunionId),
            if (deNuevo) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            pedido,
        )
    }

    override fun cancelar(reunionId: Long) {
        workManager.cancelUniqueWork(nombre(reunionId))
    }

    private fun nombre(reunionId: Long) = "procesar-$reunionId"
}
