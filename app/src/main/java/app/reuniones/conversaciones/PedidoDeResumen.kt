package app.reuniones.conversaciones

import java.time.format.DateTimeFormatter
import java.util.Locale

/** Lo que se le manda a Claude para resumir una Conversación. [hayTexto] es falso si no hay ningún texto que resumir: no se llama a Claude. */
internal data class PedidoDeResumen(val mensajes: String, val dias: String, val hayTexto: Boolean)

private val FECHA_Y_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
private val DIA_DE_LA_SEMANA = DateTimeFormatter.ofPattern("EEEE dd/MM/yyyy", Locale.forLanguageTag("es-AR"))

/**
 * Los mensajes numerados, uno por línea, con fecha, hora y Autor (su número y su nombre de WhatsApp juntos):
 *
 *     [12] 30/12/2026 14:27 · Autor 2 (Beto) (audio): Yo llevo las sillas.
 *     [14] 30/12/2026 14:29 · Autor 1 (Ana): [foto]
 *
 * El número es el del mensaje en la Conversación, el mismo que usa la Mención, también para los mensajes que son una marca.
 * Un texto de varios renglones sigue en líneas con sangría, para que ninguna parezca otro mensaje.
 */
internal fun pedidoDeResumen(autores: List<Autor>, mensajes: List<Mensaje>): PedidoDeResumen {
    val porNumero = autores.associateBy { it.numero }
    val lineas = mensajes.map { m ->
        val autor = porNumero[m.autor]
        val quien = "Autor ${m.autor}" + (autor?.let { " (${it.nombreDeWhatsApp})" }.orEmpty())
        val transcripcion = m.audio?.transcripcion?.takeIf { it.isNotBlank() }
        val aviso = if (transcripcion != null) " (audio)" else ""
        val cuerpo = transcripcion?.let { listOf(it, m.texto).filter(String::isNotBlank).joinToString("\n") } ?: m.textoVisible()
        "[${m.numero}] ${FECHA_Y_HORA.format(m.fecha)} · $quien$aviso: " + cuerpo.trim().replace("\n", "\n    ")
    }
    val dias = mensajes.map { it.fecha.toLocalDate() }.distinct().joinToString("\n") { DIA_DE_LA_SEMANA.format(it) }
    return PedidoDeResumen(lineas.joinToString("\n"), dias, mensajes.any { it.tieneTexto() })
}

/** Si hay algo escrito o dicho para resumir en estos mensajes. Sin eso no se llama a Claude. */
fun List<Mensaje>.tienenTexto(): Boolean = any { it.tieneTexto() }

/** Si el mensaje tiene algo escrito o dicho: el texto de un archivo cuenta; la marca entre corchetes, no. */
private fun Mensaje.tieneTexto(): Boolean =
    texto.isNotBlank() || audio?.transcripcion?.isNotBlank() == true
