package app.reuniones.reuniones

import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.Conversacion
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

/** Las Tareas abiertas de Reuniones y Conversaciones, en un mismo bloque. */
class JuntarTareasTest {

    private fun reunion(id: Long, inicio: String, titulo: String) =
        Reunion(id, titulo, Instant.parse(inicio), Duration.ofMinutes(10), EstadoReunion.LISTA)

    private fun conversacion(id: Long, ultimo: String, tituloPuesto: String?) = Conversacion(
        id, "Club Inventado", tituloPuesto, listOf(Autor(1, "Ana Inventada")), LocalDateTime.parse(ultimo).minusHours(1), LocalDateTime.parse(ultimo),
        3, 0, "c$id", EstadoReunion.LISTA,
    )

    private fun tarea(texto: String) = Tarea(texto, null, null)

    @Test
    fun `van de lo mas nuevo a lo mas viejo sin importar si es Reunion o Conversacion`() {
        val vieja = TareaAbiertaDeReunion(reunion(1, "2026-12-20T10:00:00Z", "Obra"), 0, tarea("A"), tarea("A"))
        val nueva = TareaAbiertaDeReunion(reunion(2, "2026-12-28T10:00:00Z", "Compras"), 0, tarea("B"), tarea("B"))
        val delChat = TareaAbiertaDeConversacion(conversacion(1, "2026-12-25T12:00:00", "Excursión"), 0, tarea("C"), tarea("C"))

        val juntas = juntarTareas(listOf(nueva, vieja), listOf(delChat), ZoneOffset.UTC)

        assertEquals(listOf("B", "C", "A"), juntas.map { it.tarea.descripcion })
    }

    @Test
    fun `las de un mismo origen siguen en el orden de su Resumen`() {
        val chat = conversacion(1, "2026-12-25T12:00:00", null)
        val delChat = listOf(0, 1, 2).map { TareaAbiertaDeConversacion(chat, it, tarea("T$it"), tarea("T$it")) }

        assertEquals(listOf("T0", "T1", "T2"), juntarTareas(emptyList(), delChat, ZoneOffset.UTC).map { it.tarea.descripcion })
    }

    @Test
    fun `cada origen dice como se escribe su responsable`() {
        val deReunion = TareaAbiertaDeReunion(reunion(1, "2026-12-20T10:00:00Z", "Obra"), 0, tarea("A"), tarea("A"))
        val deChat = TareaAbiertaDeConversacion(conversacion(1, "2026-12-25T12:00:00", null), 0, tarea("C"), tarea("C"))

        assertEquals("Hablante", deReunion.palabraDeResponsable)
        assertEquals("Autor", deChat.palabraDeResponsable)
    }
}
