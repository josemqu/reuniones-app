package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * La app se cerró de golpe (sin batería, o Android la mató) en medio de una Grabación.
 * Al volver a abrirla, el núcleo arranca de cero sobre las mismas Reuniones guardadas.
 */
class RecuperacionTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val repositorio = RepositorioEnMemoria()
    private val cola = ColaFalsa()

    /** La app antes del cierre de golpe. */
    private val antes = Reuniones(repositorio, GrabadorFalso(), reloj, TranscriptorFalso(), ResumidorFalso(), cola)

    /** El Grabador de la app abierta de nuevo: ve los pedazos que quedaron en disco. */
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()

    /** La app abierta de nuevo. */
    private val despues = Reuniones(repositorio, grabador, reloj, transcriptor, ResumidorFalso(), cola)

    /** Graba [tiempo] y la app se cierra de golpe, sin terminar la Grabación. */
    private suspend fun cortadaDeGolpe(tiempo: Duration, pausada: Boolean = false): Reunion {
        val reunion = antes.iniciar()
        reloj.avanzar(tiempo)
        if (pausada) antes.pausar()
        return reunion
    }

    private suspend fun reunion(id: Long) = despues.reunion(id).first()

    @Test
    fun unaReunionCortadaDeGolpeQuedaConLoGrabadoYSeMandaAProcesar() = runTest {
        val cortada = cortadaDeGolpe(Duration.ofMinutes(12))
        // El último pedazo quedó a medio escribir: en disco quedan 10 de los 12 minutos.
        grabador.enDisco[cortada.id] = Duration.ofMinutes(10)

        despues.recuperarInterrumpidas()

        val recuperada = reunion(cortada.id)!!
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, recuperada.estado)
        assertEquals(Duration.ofMinutes(10), recuperada.duracion)
        assertEquals("grabaciones/${cortada.id}/grabacion.m4a", recuperada.rutaGrabacion)
        assertEquals(listOf(cortada.id), cola.programadas)
    }

    @Test
    fun unaReunionPausadaCortadaDeGolpeTambienSeRecupera() = runTest {
        val cortada = cortadaDeGolpe(Duration.ofMinutes(7), pausada = true)
        grabador.enDisco[cortada.id] = Duration.ofMinutes(7)

        despues.recuperarInterrumpidas()

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(cortada.id)?.estado)
        assertEquals(listOf(cortada.id), cola.programadas)
    }

    @Test
    fun laReunionRecuperadaSeTranscribeConLosPedazosUnidos() = runTest {
        val cortada = cortadaDeGolpe(Duration.ofMinutes(12))
        grabador.enDisco[cortada.id] = Duration.ofMinutes(10)
        despues.recuperarInterrumpidas()

        despues.procesar(cortada.id)

        val ruta = "grabaciones/${cortada.id}/grabacion.m4a"
        assertEquals(listOf(ruta), grabador.unidas)
        assertEquals(listOf(ruta), transcriptor.transcritas)
        assertEquals(EstadoReunion.LISTA, reunion(cortada.id)?.estado)
    }

    @Test
    fun siNoQuedoNadaGrabadoLaReunionSeDescarta() = runTest {
        // Se cortó antes de cerrar el primer pedazo: no hay audio que procesar.
        val cortada = cortadaDeGolpe(Duration.ofMinutes(2))

        despues.recuperarInterrumpidas()

        assertNull(reunion(cortada.id))
        assertTrue(cola.programadas.isEmpty())
    }

    @Test
    fun unaReunionCortaRecuperadaSeProcesaSinPreguntar() = runTest {
        // Nadie estaba mirando cuando se cortó: se conserva y se procesa, sin pregunta de descarte.
        val cortada = cortadaDeGolpe(Duration.ofSeconds(25))
        grabador.enDisco[cortada.id] = Duration.ofSeconds(20)

        despues.recuperarInterrumpidas()

        assertEquals(listOf(cortada.id), cola.programadas)
        assertNull(despues.porConfirmarDescarte.value)
    }

    @Test
    fun unaReunionCortaConLaPreguntaAbiertaAlCerrarSeProcesaAlVolver() = runTest {
        val corta = antes.iniciar()
        reloj.avanzar(Duration.ofSeconds(10))
        antes.terminar()
        assertEquals(corta.id, antes.porConfirmarDescarte.value?.id)
        // La app se cierra con la pregunta abierta, sin que el usuario conteste.

        despues.recuperarInterrumpidas()

        assertEquals(listOf(corta.id), cola.programadas)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, reunion(corta.id)?.estado)
    }

    @Test
    fun laPreguntaAbiertaEnLaMismaAppNoSeContestaSola() = runTest {
        // Por ejemplo, la pantalla se recrea al girar el teléfono: la pregunta sigue en pie.
        val corta = despues.iniciar()
        reloj.avanzar(Duration.ofSeconds(10))
        despues.terminar()

        despues.recuperarInterrumpidas()

        assertTrue(cola.programadas.isEmpty())
        assertEquals(corta.id, despues.porConfirmarDescarte.value?.id)
    }

    @Test
    fun laGrabacionEnCursoDeLaMismaAppNoSeToca() = runTest {
        val enCurso = despues.iniciar()
        reloj.avanzar(Duration.ofMinutes(3))

        despues.recuperarInterrumpidas()

        assertEquals(EstadoReunion.GRABANDO, reunion(enCurso.id)?.estado)
        assertEquals(enCurso.id, grabador.grabandoReunion)
        assertTrue(cola.programadas.isEmpty())
    }
}
