package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** La app nunca transcribe sin permiso: al terminar de grabar o cargar un audio, pregunta. */
class ConfirmarTranscripcionTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(RepositorioEnMemoria(), grabador, reloj, transcriptor, ResumidorFalso(), cola)

    private suspend fun grabada(duracion: Duration = Duration.ofMinutes(10)): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(duracion)
        reuniones.terminar()
        return reunion
    }

    private suspend fun estado(id: Long) = reuniones.reunion(id).first()?.estado

    @Test
    fun alTerminarLaGrabacionNoSeTranscribeYSePregunta() = runTest {
        val reunion = grabada(Duration.ofMinutes(30))

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, estado(reunion.id))
        assertTrue(cola.programadas.isEmpty())
        val pregunta = reuniones.porConfirmarTranscripcion.value!!
        assertEquals(reunion.id, pregunta.reunion.id)
        assertEquals(Duration.ofMinutes(30), pregunta.reunion.duracion)
        // Media hora a US$ 0,20 la hora.
        assertEquals(0.10, pregunta.dolares, 0.0001)
        assertEquals(false, pregunta.sePuedeDescartar)
    }

    @Test
    fun alCargarUnAudioNoSeTranscribeYSePregunta() = runTest {
        val reunion = reuniones.cargar(AudioFalso("Obra.mp3", duracion = Duration.ofMinutes(90)))

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, estado(reunion.id))
        assertTrue(cola.programadas.isEmpty())
        val pregunta = reuniones.porConfirmarTranscripcion.value!!
        assertEquals(reunion.id, pregunta.reunion.id)
        assertEquals(0.30, pregunta.dolares, 0.0001)
        assertEquals(false, pregunta.sePuedeDescartar)
    }

    @Test
    fun transcribirMandaLaReunionAProcesarYCierraLaPregunta() = runTest {
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, estado(reunion.id))
        assertEquals(listOf(reunion.id), cola.programadas)
        assertNull(reuniones.porConfirmarTranscripcion.value)
    }

    @Test
    fun ahoraNoDejaLaReunionSinTranscribirConSuGrabacion() = runTest {
        val reunion = grabada()

        reuniones.dejarSinTranscribir(reunion.id)

        val guardada = reuniones.reunion(reunion.id).first()!!
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, guardada.estado)
        assertEquals("grabaciones/${reunion.id}/grabacion.m4a", guardada.rutaGrabacion)
        assertTrue(cola.programadas.isEmpty())
        assertTrue(grabador.carpetasBorradas.isEmpty())
        assertNull(reuniones.porConfirmarTranscripcion.value)
    }

    @Test
    fun unaReunionSinTranscribirSeTranscribeMasTarde() = runTest {
        val reunion = grabada()
        reuniones.dejarSinTranscribir(reunion.id)

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)
        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.LISTA, estado(reunion.id))
    }

    @Test
    fun unaGrabacionDeMenosDe30SegundosTambienOfreceDescartarla() = runTest {
        grabada(Duration.ofSeconds(29))

        assertEquals(true, reuniones.porConfirmarTranscripcion.value?.sePuedeDescartar)
    }

    @Test
    fun unaGrabacionDe30SegundosNoOfreceDescartarla() = runTest {
        grabada(Duration.ofSeconds(30))

        assertEquals(false, reuniones.porConfirmarTranscripcion.value?.sePuedeDescartar)
    }

    @Test
    fun descartarCierraLaPreguntaYBorraLaReunion() = runTest {
        val corta = grabada(Duration.ofSeconds(10))

        reuniones.descartar(corta.id)

        assertTrue(reuniones.lista().first().isEmpty())
        assertNull(reuniones.porConfirmarTranscripcion.value)
        assertTrue(cola.programadas.isEmpty())
    }

    @Test
    fun unaReunionSinTranscribirNoSeProcesaAunqueAlguienLoPida() = runTest {
        val reunion = grabada()

        reuniones.procesar(reunion.id)

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, estado(reunion.id))
        assertTrue(transcriptor.transcritas.isEmpty())
    }

    @Test
    fun pedirTranscribirDosVecesProgramaUnaSola() = runTest {
        val reunion = grabada()

        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)
        reuniones.transcribir(reunion.id, FormaDeTranscripcion.EN_LA_NUBE)

        assertEquals(listOf(reunion.id), cola.programadas)
    }

    @Test
    fun unAudioDemasiadoGrandeNoPregunta() = runTest {
        reuniones.cargar(AudioFalso("congreso.wav", bytes = Reuniones.LIMITE_AUDIO_BYTES + 1))

        assertNull(reuniones.porConfirmarTranscripcion.value)
    }
}
