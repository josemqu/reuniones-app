package app.reuniones.reuniones

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Cómo va la descarga del modelo de la Transcripción en el teléfono. */
sealed interface EstadoDeLaDescarga {
    /** No se está bajando nada. */
    data object Inactiva : EstadoDeLaDescarga

    /** Se está bajando, o espera. [fraccion] va de 0 a 1. [esperandoWifi]: no hay wifi; sigue sola cuando vuelva. */
    data class EnCurso(val fraccion: Float, val esperandoWifi: Boolean = false) : EstadoDeLaDescarga

    /** La descarga no pudo seguir. [mensaje] dice la causa (por ejemplo, cuánto espacio falta). */
    data class Fallida(val mensaje: String) : EstadoDeLaDescarga
}

/**
 * Baja los archivos del modelo en segundo plano, solo con wifi, y sigue donde quedó si se corta.
 * Es el puerto que usa la app para pedir y mirar la descarga; el adaptador usa WorkManager.
 */
interface DescargadorDelModelo {
    /** El estado de la descarga ahora, y cada vez que cambia. */
    val estado: StateFlow<EstadoDeLaDescarga>

    /** Empieza la descarga. Si ya está en curso, no hace nada. */
    fun pedir()

    /** Frena la descarga y borra su estado (también una descarga [EstadoDeLaDescarga.Fallida]). No borra el modelo. */
    fun cancelar()
}

/** Un descargador que no baja nada. Lo usan los tests que no hablan del modelo. */
object SinDescargador : DescargadorDelModelo {
    override val estado: StateFlow<EstadoDeLaDescarga> = MutableStateFlow(EstadoDeLaDescarga.Inactiva)
    override fun pedir() = Unit
    override fun cancelar() = Unit
}

/** Lo que Ajustes muestra del modelo. */
sealed interface EstadoDelModelo {
    /** No está. [pesoEnBytes] es lo que hay que bajar. [motivo]: por qué falló la última descarga, si falló. */
    data class Falta(val pesoEnBytes: Long, val motivo: String? = null) : EstadoDelModelo

    /** Se está bajando. */
    data class Descargando(val fraccion: Float, val esperandoWifi: Boolean) : EstadoDelModelo

    /** Está listo. [pesoEnBytes] es lo que ocupa. */
    data class Listo(val pesoEnBytes: Long) : EstadoDelModelo
}
