package app.reuniones.reuniones

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

/** La hoja de calendario que abre cada fila de la Lista. */
class HojaDeCalendarioTest {
    private val zona = ZoneId.of("UTC")
    private val ahora = Instant.parse("2026-12-20T15:00:00Z")

    private fun hoja(inicio: String, zona: ZoneId = this.zona) = hojaDeCalendario(Instant.parse(inicio), ahora, zona)

    @Test
    fun `lleva el día y el mes abreviado, también si es de hoy`() {
        assertEquals(HojaDeCalendario("20", "DIC", esDelMesActual = true), hoja("2026-12-20T01:00:00Z"))
        assertEquals(HojaDeCalendario("1", "MAR", esDelMesActual = false), hoja("2026-03-01T13:05:00Z"))
    }

    @Test
    fun `una Reunión de otro año lleva también el año, y su diciembre no es el mes actual`() {
        assertEquals(HojaDeCalendario("18", "DIC 25", esDelMesActual = false), hoja("2025-12-18T13:05:00Z"))
    }

    @Test
    fun `varios días llevan el primero y el último, con el mes del último`() {
        val hoy = LocalDate.of(2026, 12, 20)
        assertEquals(HojaDeCalendario("27–28", "DIC 25", esDelMesActual = false), hojaDeCalendario(LocalDate.of(2025, 12, 27), LocalDate.of(2025, 12, 28), hoy))
        assertEquals(HojaDeCalendario("18–20", "DIC", esDelMesActual = true), hojaDeCalendario(LocalDate.of(2026, 12, 18), LocalDate.of(2026, 12, 20), hoy))
        // Un solo día es la hoja de siempre.
        assertEquals(HojaDeCalendario("20", "DIC", esDelMesActual = true), hojaDeCalendario(LocalDate.of(2026, 12, 20), LocalDate.of(2026, 12, 20), hoy))
    }

    @Test
    fun `el día se cuenta en la zona del usuario`() {
        // 02:00 UTC del 21 es 23:00 del 20 en Buenos Aires.
        assertEquals(HojaDeCalendario("20", "DIC", esDelMesActual = true), hoja("2026-12-21T02:00:00Z", ZoneId.of("America/Argentina/Buenos_Aires")))
    }
}