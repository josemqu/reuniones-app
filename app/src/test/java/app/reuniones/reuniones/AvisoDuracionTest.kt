package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A las 3 horas de Grabación la app avisa que sigue grabando, sin cortarla. */
class AvisoDuracionTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val reuniones = Reuniones(RepositorioEnMemoria(), GrabadorFalso(), reloj, TranscriptorFalso(), ResumidorFalso(), ColaFalsa())

    @Test
    fun antesDeLasTresHorasNoAvisa() = runTest {
        reuniones.iniciar()
        reloj.avanzar(Duration.ofHours(3).minusSeconds(1))

        assertFalse(reuniones.hayQueAvisarQueSigueGrabando())
    }

    @Test
    fun aLasTresHorasAvisaYSigueGrabando() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofHours(3))

        assertTrue(reuniones.hayQueAvisarQueSigueGrabando())
        assertEquals(EstadoReunion.GRABANDO, reuniones.reunion(reunion.id).first()?.estado)
    }

    @Test
    fun lasPausasNoCuentanParaElAviso() = runTest {
        reuniones.iniciar()
        reloj.avanzar(Duration.ofHours(2))
        reuniones.pausar()
        reloj.avanzar(Duration.ofHours(2))
        reuniones.reanudar()

        assertFalse(reuniones.hayQueAvisarQueSigueGrabando())
    }

    @Test
    fun sinGrabacionEnCursoNoAvisa() = runTest {
        assertFalse(reuniones.hayQueAvisarQueSigueGrabando())
    }
}
