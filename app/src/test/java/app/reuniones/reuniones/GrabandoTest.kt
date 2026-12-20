package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lo que muestra la pantalla Grabando: nivel de sonido, «Guardado hace N s» y el tiempo grabado. */
class GrabandoTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private fun reuniones() =
        Reuniones(RepositorioEnMemoria(emptyList()), grabador, reloj, TranscriptorFalso(), ResumidorFalso(), ColaFalsa())

    @Test
    fun sinGrabacionNoHayNivelNiGuardado() {
        val reuniones = reuniones()
        grabador.nivel = 0.8f
        assertEquals(0f, reuniones.nivelDeSonido(), 0f)
        assertNull(reuniones.guardadoHace())
    }

    @Test
    fun mientrasGrabaElNivelEsElDelMicrofono() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        grabador.nivel = 0.4f
        assertEquals(0.4f, reuniones.nivelDeSonido(), 0.001f)
    }

    @Test
    fun elNivelSeMantieneEntreCeroYUno() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        grabador.nivel = 1.7f
        assertEquals(1f, reuniones.nivelDeSonido(), 0f)
        grabador.nivel = -0.3f
        assertEquals(0f, reuniones.nivelDeSonido(), 0f)
    }

    @Test
    fun enPausaElNivelEsCero() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        grabador.nivel = 0.9f
        reuniones.pausar()
        assertEquals(0f, reuniones.nivelDeSonido(), 0f)
    }

    @Test
    fun guardadoHaceCuentaDesdeElUltimoPedazoGuardado() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(5))
        grabador.guardarPedazo(reloj.marca())
        reloj.avanzar(Duration.ofSeconds(8))
        assertEquals(Duration.ofSeconds(8), reuniones.guardadoHace())
    }

    @Test
    fun antesDelPrimerPedazoNoHayGuardado() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(2))
        assertNull(reuniones.guardadoHace())
    }

    @Test
    fun unPedazoDeUnaGrabacionAnteriorNoCuenta() = runTest {
        val reuniones = reuniones()
        reuniones.iniciar()
        grabador.guardarPedazo(reloj.marca())
        reuniones.terminar()
        reuniones.iniciar()
        grabador.olvidarPedazos()
        assertNull(reuniones.guardadoHace())
    }

    // G6: el cronómetro de la pantalla es el mismo tiempo que se guarda como duración.
    @Test
    fun elCronometroCoincideConLaDuracionGuardadaAunqueHayaPausas() = runTest {
        val reuniones = reuniones()
        val id = reuniones.iniciar().id
        reloj.avanzar(Duration.ofSeconds(19))
        reuniones.pausar()
        reloj.avanzar(Duration.ofMinutes(3))
        reuniones.reanudar()
        reloj.avanzar(Duration.ofSeconds(53))
        val enPantalla = reuniones.tiempoGrabado()

        reuniones.terminar()

        assertEquals(Duration.ofSeconds(72), enPantalla)
        assertEquals(enPantalla, reuniones.reunion(id).first()?.duracion)
    }
}
