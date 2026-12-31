package app.reuniones.conversaciones

import app.reuniones.reuniones.FormaDeTranscripcion
import java.time.Duration

/**
 * El permiso para transcribir los audios de unos días: uno solo para todos. La app nunca transcribe sin él.
 * Cuenta solo los audios que llegaron. [dolares] es el Costo estimado en la nube, sin el Resumen, que se cobra aparte.
 */
data class PermisoDeTranscribir(
    val audios: Int,
    /** La suma de lo que duran. Un audio que no se pudo medir no suma. */
    val duracion: Duration,
    val dolares: Double,
    val tiempoEnLaNube: Duration,
    val tiempoEnElTelefono: Duration,
    /** Lo que está marcado. Null es «Ahora no». */
    val forma: FormaDeTranscripcion?,
    /** Si el Modelo para transcribir en el teléfono ya está descargado, y cuánto pesa en bytes. */
    val modeloListo: Boolean,
    val pesoDelModelo: Long,
)

/** «Transcribiendo audio 3 de 6». [fraccion] es lo que va de todos los audios juntos, de 0 a 1: hay una sola barra. */
data class AvanceDeAudios(val audio: Int, val total: Int, val fraccion: Float)

/** Cuánto va del audio que se está transcribiendo: el número de su mensaje y una fracción de 0 a 1. */
internal data class AudioEnCurso(val mensaje: Int, val fraccion: Float)

/**
 * El avance sale de lo guardado, así un corte sigue por el mismo número de audio. Null si no queda ninguno por transcribir.
 * Cada audio pesa lo que dura. Uno muy corto, o que no se pudo medir, pesa un segundo.
 */
internal fun avanceDeAudios(mensajes: List<Mensaje>, enCurso: AudioEnCurso?): AvanceDeAudios? {
    val audios = mensajes.filter { it.audio != null && it.audio.estado != EstadoDeAudio.NO_LLEGO }
    val (faltan, hechos) = audios.partition { it.audio?.estado == EstadoDeAudio.PENDIENTE }
    val actual = faltan.firstOrNull() ?: return null
    val delActual = if (enCurso?.mensaje == actual.numero) enCurso.fraccion.coerceIn(0f, 1f) else 0f
    val hecho = hechos.sumOf { it.peso() } + actual.peso() * delActual
    return AvanceDeAudios(hechos.size + 1, audios.size, (hecho / audios.sumOf { it.peso() }).toFloat())
}

private fun Mensaje.peso(): Double = maxOf(1.0, (audio?.duracion?.toMillis() ?: 0L) / 1000.0)

/** Los audios que faltan transcribir, en el orden del chat. */
internal fun List<Mensaje>.audiosPendientes(): List<Mensaje> = filter { it.audio?.estado == EstadoDeAudio.PENDIENTE }
