package app.reuniones.transcripcion

import org.junit.Assert.assertEquals
import org.junit.Test

/** Cada tramo con voz que corta el VAD se transcribe con hasta 0,2 s del silencio anterior: sin eso se pierde la primera palabra. */
class TramoConRellenoTest {

    @Test
    fun sumaHasta02SegundosDelSilencioAnterior() {
        val tramo = TramoConRelleno.de(inicio = 100_000, largo = 50_000, finAnterior = 60_000)

        assertEquals(100_000L - 3_200L, tramo.desde)
        assertEquals(50_000 + 3_200, tramo.muestras)
    }

    @Test
    fun conUnHuecoMasChicoSumaSoloElHueco() {
        val tramo = TramoConRelleno.de(inicio = 61_000, largo = 20_000, finAnterior = 60_000)

        assertEquals(60_000L, tramo.desde)
        assertEquals(21_000, tramo.muestras)
    }

    @Test
    fun conUnHuecoDeMenosDe800MuestrasNoSumaNada() {
        val tramo = TramoConRelleno.de(inicio = 60_500, largo = 20_000, finAnterior = 60_000)

        assertEquals(60_500L, tramo.desde)
        assertEquals(20_000, tramo.muestras)
    }

    @Test
    fun elPrimerTramoSumaDesdeElInicioDelAudio() {
        val tramo = TramoConRelleno.de(inicio = 1_000, largo = 20_000, finAnterior = 0)

        assertEquals(0L, tramo.desde)
        assertEquals(21_000, tramo.muestras)
    }

    @Test
    fun elRellenoNoPasaDelInicioDelAudio() {
        val tramo = TramoConRelleno.de(inicio = 100, largo = 20_000, finAnterior = 0)

        assertEquals(100L, tramo.desde)
        assertEquals(20_000, tramo.muestras)
    }
}
