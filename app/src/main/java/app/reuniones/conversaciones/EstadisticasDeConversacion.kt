package app.reuniones.conversaciones

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.CostoClaude
import app.reuniones.reuniones.CostoElevenLabs
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.FormaDeTranscripcion
import java.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/** Lo que mandó una persona de la Conversación: «Ana · 8 mensajes, 3 audios». [audios] cuenta también los que no llegaron. */
data class ActividadDeAutor(val nombre: String, val mensajes: Int, val audios: Int)

/**
 * Las Estadísticas de una Conversación: un solo [costo] (los minutos de todos los intentos en la nube y el Resumen, con los precios
 * de este APK) y, en lugar del tiempo hablado de una Reunión, lo que mandó cada persona.
 */
data class EstadisticasDeConversacion(
    val costo: Estadisticas = Estadisticas(conHablantes = false),
    val autores: List<ActividadDeAutor> = emptyList(),
) {
    companion object {
        /**
         * Dos Autores con el mismo nombre son una sola persona ([personas]). Primero la que más mensajes mandó; si empatan, la que apareció antes.
         * Si se transcribió en el teléfono, los minutos de esos audios se muestran gratis, sin sumar al total.
         */
        internal fun de(conversacion: Conversacion, mensajes: List<Mensaje>, costo: Costo?): EstadisticasDeConversacion {
            val delTelefono = conversacion.forma == FormaDeTranscripcion.EN_EL_TELEFONO
            val transcritos = mensajes.mapNotNull { it.audio }
                .filter { it.estado == EstadoDeAudio.TRANSCRITO || it.estado == EstadoDeAudio.SIN_VOZ }
            val enElTelefono = if (delTelefono && transcritos.isNotEmpty()) {
                transcritos.fold(Duration.ZERO) { suma, a -> suma + (a.duracion ?: Duration.ZERO) }
            } else {
                null
            }
            val personas = conversacion.autores.personas()
            val actividad = personas.map { persona ->
                val suyos = mensajes.filter { it.autor in persona.autores }
                ActividadDeAutor(persona.nombre, suyos.size, suyos.count { it.tipo == TipoDeMensaje.AUDIO })
            }
            return EstadisticasDeConversacion(
                costo = Estadisticas.de(costo, enElTelefono = enElTelefono).copy(conHablantes = false),
                autores = actividad.sortedByDescending { it.mensajes },
            )
        }
    }
}

/** Lo que se gastó en esta Conversación y qué mandó cada persona. Se actualiza mientras se procesa. */
internal fun estadisticasDe(repositorio: RepositorioDeConversaciones, id: Long): Flow<EstadisticasDeConversacion> =
    combine(
        repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } },
        repositorio.observarMensajes(id),
        repositorio.observarCosto(id),
    ) { conversacion, mensajes, costo ->
        if (conversacion == null) EstadisticasDeConversacion() else EstadisticasDeConversacion.de(conversacion, mensajes, costo)
    }

/** Lo que se gastó en todas las Conversaciones juntas. Se actualiza solo. Se suma al de las Reuniones con [mas]. */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun estadisticasGlobalesDe(repositorio: RepositorioDeConversaciones): Flow<EstadisticasGlobales> =
    repositorio.observarTodas().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(EstadisticasGlobales())
        combine(todas.map { repositorio.observarCosto(it.id) }) { costos -> EstadisticasGlobales.deCostos(costos.toList()) }
    }

/** Suma las estadísticas de otras Reuniones o Conversaciones a estas: cada servicio con datos suma, y uno sin datos en ambas sigue sin datos. */
fun EstadisticasGlobales.mas(otras: EstadisticasGlobales): EstadisticasGlobales = EstadisticasGlobales(
    elevenLabs = sumar(elevenLabs, otras.elevenLabs) { a, b -> CostoElevenLabs(a.minutos + b.minutos, a.dolares + b.dolares) },
    claude = sumar(claude, otras.claude) { a, b -> CostoClaude(a.tokensEntrada + b.tokensEntrada, a.tokensSalida + b.tokensSalida, a.dolares + b.dolares) },
    reunionesSinDatos = reunionesSinDatos + otras.reunionesSinDatos,
)

private fun <T : Any> sumar(a: T?, b: T?, sumar: (T, T) -> T): T? = if (a != null && b != null) sumar(a, b) else a ?: b
