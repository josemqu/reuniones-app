package app.reuniones.conversaciones

import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento

/**
 * Los pasos de una Conversación nueva que todavía no tienen su clave: el Resumen siempre usa Anthropic, y los audios
 * usan ElevenLabs solo si se eligió la nube. En el teléfono no hace falta clave, solo el Modelo. La hoja lo avisa
 * y deja crear igual: la Conversación espera y sigue sola cuando la clave está.
 *
 * [forma] es la que está marcada en el permiso, o null si no hay audios que transcribir o se contestó «Ahora no».
 */
fun pasosSinClave(configuracion: Configuracion, forma: FormaDeTranscripcion?): List<PasoProcesamiento> = listOfNotNull(
    PasoProcesamiento.TRANSCRIBIR.takeIf { forma == FormaDeTranscripcion.EN_LA_NUBE && configuracion.elevenLabs != EstadoDeClave.GUARDADA },
    PasoProcesamiento.RESUMIR.takeIf { configuracion.anthropic != EstadoDeClave.GUARDADA },
)
