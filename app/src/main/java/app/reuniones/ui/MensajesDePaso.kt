package app.reuniones.ui

import app.reuniones.reuniones.AvanceDePaso
import app.reuniones.reuniones.PasoProcesamiento

/** Cada cuánto cambia el mensaje de estado del paso que corre. */
const val MILIS_POR_MENSAJE = 2_500L

/** Qué hace la app en el paso que corre: subir el audio, transcribir o resumir. */
enum class FaseDeEstado { SUBIDA, TRANSCRIPCION, RESUMEN }

/** Mensajes de estado de cada fase, en el orden en que rotan. */
fun mensajesDe(fase: FaseDeEstado): List<String> = when (fase) {
    FaseDeEstado.SUBIDA -> listOf(
        "Subiendo el audio…",
        "Mandando la Grabación a ElevenLabs…",
    )
    FaseDeEstado.TRANSCRIPCION -> listOf(
        "Escuchando la Reunión…",
        "Separando a los Hablantes…",
        "Pasando el audio a texto…",
    )
    FaseDeEstado.RESUMEN -> listOf(
        "Leyendo la Transcripción…",
        "Buscando Decisiones…",
        "Anotando Tareas…",
        "Armando el Resumen…",
    )
}

/** La fase que corresponde al avance del paso. Sin avance, la fase de trabajo del paso. */
fun faseDeEstado(paso: PasoProcesamiento, avance: AvanceDePaso?): FaseDeEstado? = when (paso) {
    PasoProcesamiento.TRANSCRIBIR ->
        if (avance?.paso == PasoProcesamiento.TRANSCRIBIR && avance.subiendo) FaseDeEstado.SUBIDA else FaseDeEstado.TRANSCRIPCION
    PasoProcesamiento.RESUMIR -> FaseDeEstado.RESUMEN
    PasoProcesamiento.UNIR_PEDAZOS -> null
}

/** Qué mensaje toca a los [transcurridoMs] de empezar a mostrarse, entre [cantidad]. Da vueltas sin parar. */
fun indiceDeMensaje(transcurridoMs: Long, cantidad: Int): Int =
    if (cantidad <= 0 || transcurridoMs < 0) 0 else ((transcurridoMs / MILIS_POR_MENSAJE) % cantidad).toInt()
