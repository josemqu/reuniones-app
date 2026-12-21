package app.reuniones.ui

import app.reuniones.reuniones.AvanceDePaso
import app.reuniones.reuniones.PasoProcesamiento
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MensajesDePasoTest {

    @Test
    fun cadaFaseTieneSusMensajes() {
        assertEquals("Subiendo el audio…", mensajesDe(FaseDeEstado.SUBIDA).first())
        assertEquals(3, mensajesDe(FaseDeEstado.TRANSCRIPCION).size)
        assertEquals("Armando el Resumen…", mensajesDe(FaseDeEstado.RESUMEN).last())
        FaseDeEstado.entries.forEach { assertTrue(mensajesDe(it).size >= 2) }
    }

    @Test
    fun elMensajeCambiaCada2Coma5Segundos() {
        assertEquals(0, indiceDeMensaje(0, 3))
        assertEquals(0, indiceDeMensaje(2_499, 3))
        assertEquals(1, indiceDeMensaje(2_500, 3))
        assertEquals(2, indiceDeMensaje(5_000, 3))
    }

    @Test
    fun despuesDelUltimoVuelveAlPrimero() {
        assertEquals(0, indiceDeMensaje(7_500, 3))
        assertEquals(1, indiceDeMensaje(10_000, 3))
    }

    @Test
    fun conDatosRarosDaCero() {
        assertEquals(0, indiceDeMensaje(5_000, 0))
        assertEquals(0, indiceDeMensaje(-1, 3))
    }

    @Test
    fun laFaseDeTranscribirDependeDeSiTodaviaSube() {
        val subiendo = AvanceDePaso(PasoProcesamiento.TRANSCRIBIR, 0.1f, subiendo = true)
        val ya = AvanceDePaso(PasoProcesamiento.TRANSCRIBIR, 0.5f)
        assertEquals(FaseDeEstado.SUBIDA, faseDeEstado(PasoProcesamiento.TRANSCRIBIR, subiendo))
        assertEquals(FaseDeEstado.TRANSCRIPCION, faseDeEstado(PasoProcesamiento.TRANSCRIBIR, ya))
        assertEquals(FaseDeEstado.TRANSCRIPCION, faseDeEstado(PasoProcesamiento.TRANSCRIBIR, null))
        assertEquals(FaseDeEstado.RESUMEN, faseDeEstado(PasoProcesamiento.RESUMIR, ya))
    }
}
