package app.reuniones.procesamiento

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.ListenableWorker
import androidx.work.OneTimeWorkRequest
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.workDataOf
import app.reuniones.reuniones.ColaDeProcesamiento
import java.util.concurrent.TimeUnit

/**
 * Procesa cada Reunión con WorkManager: con internet (salvo la Transcripción en el teléfono, que no lo pide), aunque se cierre la app,
 * y con reintentos que esperan cada vez más (30 s, 1 min, 2 min…).
 */
class ColaWorkManager(
    context: Context,
    /** El nombre del trabajo es `<prefijo>-<id>` (ver [nombreDelTrabajo]). Una Reunión y una Conversación con el mismo número no se pisan. */
    private val prefijo: String = TRABAJO_DE_REUNION,
    /** Quien corre el trabajo. Para las Conversaciones es [ProcesarConversacionTrabajo]. */
    private val trabajo: Class<out ListenableWorker> = ProcesarReunionTrabajo::class.java,
) : ColaDeProcesamiento {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    override fun programar(reunionId: Long, deNuevo: Boolean, necesitaInternet: Boolean) {
        val red = if (necesitaInternet) NetworkType.CONNECTED else NetworkType.NOT_REQUIRED
        val pedido = OneTimeWorkRequest.Builder(trabajo)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(red).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, ESPERA_INICIAL_SEGUNDOS, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    ProcesarReunionTrabajo.REUNION to reunionId,
                    ProcesarReunionTrabajo.EXIGE_INTERNET to necesitaInternet,
                ),
            )
            .apply {
                // La Transcripción en el teléfono dura mucho y necesita el servicio en primer plano. Un trabajo acelerado
                // puede arrancarlo aunque la app esté en segundo plano. Sin cuota, corre como uno común.
                if (!necesitaInternet) setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            }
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

    private fun nombre(reunionId: Long) = nombreDelTrabajo(prefijo, reunionId)

    private companion object {
        /** La primera espera del reintento; cada vez se duplica. */
        const val ESPERA_INICIAL_SEGUNDOS = 30L
    }
}
