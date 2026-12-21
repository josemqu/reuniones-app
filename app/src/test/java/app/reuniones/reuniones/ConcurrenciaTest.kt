package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Dos cambios sobre la misma Reunión al mismo tiempo (la pantalla y el procesamiento) no se pisan. */
class ConcurrenciaTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val repositorio = RepositorioEnMemoria()
    private val grabador = GrabadorFalso()
    private val transcriptor = TranscriptorFalso()
    private val resumidor = ResumidorFalso()
    private val cola = ColaFalsa()
    private val reuniones = Reuniones(repositorio, grabador, reloj, transcriptor, resumidor, cola)

    private suspend fun procesada(): Reunion {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        return reunion
    }

    @Test
    fun cambiarElTituloYBorrarLaGrabacionAlMismoTiempoNoSePisan() = runTest {
        val reunion = procesada()
        repositorio.cederAlLeer = true

        val titulo = launch { reuniones.cambiarTitulo(reunion.id, "Obra del edificio") }
        val grabacion = launch { reuniones.borrarGrabacion(reunion.id) }
        titulo.join()
        grabacion.join()

        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals("Obra del edificio", ahora.titulo)
        assertEquals(null, ahora.rutaGrabacion)
    }

    @Test
    fun cambiarElTituloMientrasSeProcesaNoSePierde() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        repositorio.cederAlLeer = true
        resumidor.durante = { launch { reuniones.cambiarTitulo(reunion.id, "Mi título") } }

        reuniones.procesar(reunion.id)

        val ahora = reuniones.reunion(reunion.id).first()!!
        assertEquals("Mi título", ahora.titulo)
        assertEquals(EstadoReunion.LISTA, ahora.estado)
    }

    @Test
    fun borrarMientrasSeGuardaLaTranscripcionNoDejaDatosSueltos() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        repositorio.cederAlLeer = true
        transcriptor.durante = { launch { reuniones.borrar(reunion.id) } }

        reuniones.procesar(reunion.id)

        assertEquals(null, reuniones.reunion(reunion.id).first())
        assertEquals(null, reuniones.transcripcion(reunion.id).first())
        assertEquals(null, reuniones.resumen(reunion.id).first())
    }

    @Test
    fun borrarMientrasSeGuardaElResumenNoDejaDatosSueltos() = runTest {
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        repositorio.cederAlLeer = true
        resumidor.durante = { launch { reuniones.borrar(reunion.id) } }

        reuniones.procesar(reunion.id)

        assertEquals(null, reuniones.reunion(reunion.id).first())
        assertEquals(null, reuniones.transcripcion(reunion.id).first())
        assertEquals(null, reuniones.resumen(reunion.id).first())
    }
}
