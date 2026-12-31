package app.reuniones.conversaciones

import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Tarea

/**
 * Las Tareas que el usuario ya marcó como hechas y que se pierden cuando se escribe otro Resumen de la misma Conversación
 * (por ejemplo al transcribir los audios después de un Resumen de solo textos, o al rehacerlo). Vacío si no hay Resumen.
 * La ventana las muestra antes de pedir el permiso, para que el usuario decida con eso a la vista.
 */
fun Resumen?.tareasQueSePierden(): List<Tarea> = this?.tareas.orEmpty().filter { it.hecha }

/**
 * Una Conversación Sin transcribir que ya tiene Resumen: el Resumen es de solo textos, porque los audios no se transcribieron.
 * No hace falta guardar nada más: Sin transcribir con Resumen es lo único que deja «Resumir solo los textos».
 */
fun Conversacion.tieneResumenDeSoloTextos(resumen: Resumen?): Boolean =
    estado == EstadoReunion.SIN_TRANSCRIBIR && resumen != null
