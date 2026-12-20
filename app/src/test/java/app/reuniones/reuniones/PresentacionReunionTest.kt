package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lo que la pantalla de la Reunión necesita saber de los Hablantes y del título, sin Android. */
class PresentacionReunionTest {

    private fun segmento(hablante: Int, desde: Long, hasta: Long) =
        Segmento(hablante, Duration.ofSeconds(desde), Duration.ofSeconds(hasta), "texto")

    @Test
    fun `la inicial del imán es la de su nombre, en mayúscula`() {
        assertEquals("M", inicialHablante(1, mapOf(1 to "marta")))
    }

    @Test
    fun `sin nombre la inicial es la de Hablante`() {
        assertEquals("H", inicialHablante(3, mapOf(1 to "Marta")))
    }

    @Test
    fun `el responsable de una Tarea guardada dice qué Hablante es`() {
        assertEquals(2, hablanteDeResponsable("Hablante 2"))
        assertNull(hablanteDeResponsable("Carlos"))
        assertNull(hablanteDeResponsable(null))
    }

    @Test
    fun `la cabecera va del primer Segmento al último y nombra a cada Hablante una vez`() {
        val cabecera = cabeceraTranscripcion(
            listOf(segmento(1, 760, 800), segmento(2, 800, 900), segmento(3, 900, 910), segmento(1, 910, 910 + 5)),
            mapOf(1 to "Marta", 2 to "Juan"),
        )!!
        assertEquals(Duration.ofSeconds(760), cabecera.desde)
        assertEquals(Duration.ofSeconds(915), cabecera.hasta)
        assertEquals(listOf("Marta", "Juan", "Hablante 3"), cabecera.hablantes)
    }

    @Test
    fun `sin Segmentos no hay cabecera`() {
        assertNull(cabeceraTranscripcion(emptyList(), emptyMap()))
    }

    @Test
    fun `el título propuesto es Reunión del día`() {
        val reunion = Reunion(1, null, Instant.parse("2026-12-18T13:05:00Z"), Duration.ofMinutes(5), EstadoReunion.LISTA)
        assertEquals("Reunión del 18 de diciembre", tituloPropuesto(reunion, ZoneId.of("UTC")))
    }
}
