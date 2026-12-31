package app.reuniones.ui

import org.junit.Assert.assertEquals
import org.junit.Test

/** Los números grandes se muestran en castellano: punto de miles y coma decimal. */
class FormatoTest {

    @Test
    fun losEnterosLlevanPuntoDeMilesTambienDesdeLosMil() {
        assertEquals("999", formatoEntero(999))
        assertEquals("2.400", formatoEntero(2_400))
        assertEquals("50.000", formatoEntero(50_000))
        assertEquals("1.250.000", formatoEntero(1_250_000))
    }

    @Test
    fun lasHorasDeAudioSeMuestranEnHorasYMinutos() {
        assertEquals("6 h 20 min", formatoHorasDeAudio(380))
        assertEquals("1 h", formatoHorasDeAudio(60))
        assertEquals("25 min", formatoHorasDeAudio(25))
        assertEquals("0 min", formatoHorasDeAudio(0))
    }

    @Test
    fun elAvisoDeSaldoBajoDiceCuantoAudioAlcanza() {
        assertEquals("Saldo bajo en ElevenLabs: alcanza para 25 min de audio", textoDeAvisoDeSaldoBajo(25))
        assertEquals("Saldo bajo en ElevenLabs: alcanza para 0 min de audio", textoDeAvisoDeSaldoBajo(0))
    }

    @Test
    fun laRenovacionEsDiaYMesCortos() {
        assertEquals("4 ene", formatoRenovacion(java.time.Instant.parse("2027-01-04T12:00:00Z")))
    }

    @Test
    fun cuandoSeLeyoDiceHoyAyerOLaFecha() {
        val utc = java.time.ZoneOffset.UTC
        val ahora = java.time.Instant.parse("2026-12-21T12:00:00Z")
        assertEquals("hoy, 09:15", formatoCuandoSeLeyo(java.time.Instant.parse("2026-12-21T09:15:00Z"), ahora, utc))
        assertEquals("ayer, 18:40", formatoCuandoSeLeyo(java.time.Instant.parse("2026-12-20T18:40:00Z"), ahora, utc))
        assertEquals("4 dic, 18:40", formatoCuandoSeLeyo(java.time.Instant.parse("2026-12-04T18:40:00Z"), ahora, utc))
    }

    @Test
    fun variosDiasSeEscribenDeUnoAOtro() {
        val viernes = java.time.LocalDate.of(2026, 12, 25)
        val sabado = java.time.LocalDate.of(2026, 12, 26)
        assertEquals("vie 25 dic", formatoDias(viernes, viernes))
        assertEquals("vie 25 dic – sáb 26 dic", formatoDias(viernes, sabado))
    }

    @Test
    fun unPrecioEstimadoSeLeeBienDentroDeUnaFrase() {
        assertEquals("unos US$ 0,10", formatoDolaresAproximados(0.10))
        assertEquals("menos de US$ 0,01", formatoDolaresAproximados(0.001))
    }

    @Test
    fun losMinutosLlevanPuntoDeMilesYComaDecimal() {
        assertEquals("30", formatoMinutos(30.0))
        assertEquals("1,5", formatoMinutos(1.5))
        assertEquals("1.234,5", formatoMinutos(1234.5))
        assertEquals("2.400", formatoMinutos(2400.0))
    }
}