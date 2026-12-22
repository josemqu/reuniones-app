package app.reuniones.modelo

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeLaDescarga
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Pide la descarga a WorkManager (solo con wifi) y traduce el estado del trabajo. */
class DescargadorWorkManager(context: Context) : DescargadorDelModelo {
    private val contexto = context.applicationContext
    private val trabajos = WorkManager.getInstance(contexto)

    override val estado: StateFlow<EstadoDeLaDescarga> = trabajos.getWorkInfosForUniqueWorkFlow(NOMBRE)
        .map { infos -> traducir(infos.firstOrNull()) }
        .stateIn(CoroutineScope(SupervisorJob() + Dispatchers.Default), SharingStarted.Eagerly, EstadoDeLaDescarga.Inactiva)

    private fun traducir(info: WorkInfo?): EstadoDeLaDescarga {
        if (info == null) return EstadoDeLaDescarga.Inactiva
        val bajados = info.progress.getLong(DescargaDelModeloTrabajo.BAJADOS, -1).takeIf { it >= 0 }
            ?: ArchivosParaBajar.bytesBajados(contexto)
        val fraccion = (bajados.toFloat() / ArchivosParaBajar.totalEnBytes).coerceIn(0f, 1f)
        return when (info.state) {
            WorkInfo.State.RUNNING -> EstadoDeLaDescarga.EnCurso(fraccion)
            // En cola: sin wifi espera y sigue sola cuando vuelva.
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> EstadoDeLaDescarga.EnCurso(fraccion, esperandoWifi = true)
            WorkInfo.State.FAILED -> EstadoDeLaDescarga.Fallida(
                info.outputData.getString(DescargaDelModeloTrabajo.MENSAJE) ?: "La descarga falló.",
            )
            WorkInfo.State.SUCCEEDED, WorkInfo.State.CANCELLED -> EstadoDeLaDescarga.Inactiva
        }
    }

    override fun pedir() {
        val pedido = OneTimeWorkRequestBuilder<DescargaDelModeloTrabajo>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build())
            .build()
        trabajos.enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.KEEP, pedido)
    }

    override fun cancelar() {
        trabajos.cancelUniqueWork(NOMBRE)
        trabajos.pruneWork()
    }

    private companion object {
        const val NOMBRE = "descarga-del-modelo"
    }
}
