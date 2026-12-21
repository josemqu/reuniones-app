package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Borrar solo la Grabación de una Reunión, o la Reunión entera. */
class BorrarTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(RepositorioEnMemoria(), grabador, reloj, transcriptor, resumidor, cola)

    private suspend fun grabada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        return reunion
    }

    private suspend fun lista(): Reunion = grabada().also { reuniones.procesar(it.id) }

    @Test
    fun borrarLaGrabacionLiberaElAudioYDejaLaTranscripcion() = runTest {
        val reunion = lista()

        reuniones.borrarGrabacion(reunion.id)

        assertEquals(listOf("grabaciones/${reunion.id}/grabacion.m4a"), grabador.borradas)
        val despues = reuniones.reunion(reunion.id).first()!!
        assertNull(despues.rutaGrabacion)
        assertEquals(EstadoReunion.LISTA, despues.estado)
        assertEquals(transcriptor.segmentos, reuniones.transcripcion(reunion.id).first())
    }

    @Test
    fun mientrasFaltaTranscribirNoSeBorraLaGrabacion() = runTest {
        val reunion = grabada()

        reuniones.borrarGrabacion(reunion.id)

        assertTrue(grabador.borradas.isEmpty())
        assertEquals("grabaciones/${reunion.id}/grabacion.m4a", reuniones.reunion(reunion.id).first()!!.rutaGrabacion)
    }

    @Test
    fun borrarLaReunionLaSacaDeLaListaYBorraTodosSusArchivos() = runTest {
        val reunion = lista()

        reuniones.borrar(reunion.id)

        assertTrue(reuniones.lista().first().isEmpty())
        assertEquals(listOf(reunion.id), grabador.carpetasBorradas)
        assertNull(reuniones.transcripcion(reunion.id).first())
        assertNull(reuniones.resumen(reunion.id).first())
    }

    @Test
    fun borrarLaReunionCancelaSuProcesamientoPendiente() = runTest {
        val reunion = grabada()

        reuniones.borrar(reunion.id)

        assertEquals(listOf(reunion.id), cola.canceladas)
    }

    @Test
    fun laReunionQueSeEstaGrabandoNoSeBorra() = runTest {
        val reunion = reuniones.iniciar()

        reuniones.borrar(reunion.id)

        assertEquals(EstadoReunion.GRABANDO, reuniones.reunion(reunion.id).first()?.estado)
        assertEquals(reunion.id, grabador.grabandoReunion)
        assertTrue(grabador.carpetasBorradas.isEmpty())
    }

    @Test
    fun siSeBorraMientrasSeTranscribeNoQuedaLaTranscripcion() = runTest {
        val reunion = grabada()
        transcriptor.durante = { reuniones.borrar(reunion.id) }

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertNull(reuniones.transcripcion(reunion.id).first())
        assertTrue(reuniones.lista().first().isEmpty())
    }

    @Test
    fun siSeBorraMientrasSeResumeNoQuedaElResumen() = runTest {
        val reunion = grabada()
        resumidor.durante = { reuniones.borrar(reunion.id) }

        val resultado = reuniones.procesar(reunion.id)

        assertEquals(ResultadoProcesamiento.TERMINADO, resultado)
        assertNull(reuniones.resumen(reunion.id).first())
        assertTrue(reuniones.lista().first().isEmpty())
    }
}
