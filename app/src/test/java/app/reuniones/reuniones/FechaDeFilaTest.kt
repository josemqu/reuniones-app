package app.reuniones.reuniones

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El dato de tiempo de la Lista: la hora si la Reunión es de hoy, la fecha corta si no. */
class FechaDeFilaTest {
    private val zona = ZoneId.of("UTC")
    private val ahora = Instant.parse("2026-12-20T15:00:00Z")

    @Test
    fun `una Reunión de hoy no lleva fecha, se muestra la hora`() {
        assertNull(fechaCortaSiNoEsHoy(Instant.parse("2026-12-20T01:00:00Z"), ahora, zona))
    }

    @Test
    fun `una Reunión de otro día del año actual lleva día y mes abreviado`() {
        assertEquals("18 dic", fechaCortaSiNoEsHoy(Instant.parse("2026-12-18T13:05:00Z"), ahora, zona))
        assertEquals("1 mar", fechaCortaSiNoEsHoy(Instant.parse("2026-03-01T13:05:00Z"), ahora, zona))
    }

    @Test
    fun `una Reunión de otro año lleva también el año`() {
        assertEquals("18 dic 2025", fechaCortaSiNoEsHoy(Instant.parse("2025-12-18T13:05:00Z"), ahora, zona))
    }

    @Test
    fun `el día se cuenta en la zona del usuario`() {
        val buenosAires = ZoneId.of("America/Argentina/Buenos_Aires")
        // 02:00 UTC del 21 es 23:00 del 20 en Buenos Aires: todavía es hoy.
        assertNull(fechaCortaSiNoEsHoy(Instant.parse("2026-12-21T02:00:00Z"), Instant.parse("2026-12-21T01:00:00Z"), buenosAires))
    }
}
