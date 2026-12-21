package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/** Marcar Tareas como hechas y ver las abiertas de todas las Reuniones. */
class TareasTest {

    private val reloj = RelojFalso(Instant.parse("2026-12-18T10:05:00Z"))
    private val resumidor = ResumidorFalso()
    private val repositorio = RepositorioEnMemoria()
    private val reuniones = Reuniones(repositorio, GrabadorFalso(), reloj, TranscriptorFalso(), resumidor, ColaFalsa())

    private suspend fun resumida(vararg tareas: Tarea): Reunion {
        resumidor.resumen = resumidor.resumen.copy(tareas = tareas.toList())
        val reunion = reuniones.iniciar()
        reloj.avanzar(Duration.ofMinutes(10))
        reuniones.terminarYTranscribir()
        reuniones.procesar(reunion.id)
        return reuniones.reunion(reunion.id).first()!!
    }

    @Test
    fun lasTareasDeUnResumenNuevoEstanAbiertasConSuReunionDeOrigen() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", "Hablante 1", "el viernes"), Tarea("Comprar membrana", null, null))

        val abiertas = reuniones.tareasAbiertas().first()

        assertEquals(listOf("Pedir presupuesto", "Comprar membrana"), abiertas.map { it.tarea.descripcion })
        assertEquals(listOf(reunion, reunion), abiertas.map { it.reunion })
        assertEquals("el viernes", abiertas[0].tarea.fecha)
    }

    @Test
    fun unaTareaMarcadaComoHechaSaleDeLasAbiertasYQuedaHechaEnElResumen() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", null, null), Tarea("Comprar membrana", null, null))

        reuniones.marcarTarea(reunion.id, 0, Tarea("Pedir presupuesto", null, null), hecha = true)

        assertEquals(listOf("Comprar membrana"), reuniones.tareasAbiertas().first().map { it.tarea.descripcion })
        assertEquals(listOf(true, false), reuniones.resumen(reunion.id).first()!!.tareas.map { it.hecha })
    }

    @Test
    fun desmarcarUnaTareaLaVuelveAAbrir() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", null, null))
        reuniones.marcarTarea(reunion.id, 0, Tarea("Pedir presupuesto", null, null), hecha = true)

        reuniones.marcarTarea(reunion.id, 0, Tarea("Pedir presupuesto", null, null), hecha = false)

        assertEquals(listOf("Pedir presupuesto"), reuniones.tareasAbiertas().first().map { it.tarea.descripcion })
    }

    @Test
    fun lasAbiertasJuntanTodasLasReunionesDeLaMasNuevaALaMasVieja() = runTest {
        val vieja = resumida(Tarea("Pedir presupuesto", null, null))
        reloj.avanzar(Duration.ofDays(1))
        val nueva = resumida(Tarea("Comprar membrana", null, null), Tarea("Llamar al plomero", null, null))

        val abiertas = reuniones.tareasAbiertas().first()

        assertEquals(
            listOf(nueva.id to 0, nueva.id to 1, vieja.id to 0),
            abiertas.map { it.reunion.id to it.indice },
        )
    }

    @Test
    fun elResponsableDeUnaTareaAbiertaLlevaElNombreDelHablante() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", "Hablante 2", "el viernes"))
        reuniones.nombrarHablante(reunion.id, 2, "Ana")

        val abierta = reuniones.tareasAbiertas().first().single()

        assertEquals("Hablante 2", abierta.tarea.responsable)
        assertEquals("Ana", abierta.conNombres.responsable)
    }

    @Test
    fun marcarUnaTareaQueNoExisteNoCambiaNada() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", null, null))

        reuniones.marcarTarea(reunion.id, 5, Tarea("Pedir presupuesto", null, null), hecha = true)
        reuniones.marcarTarea(reunion.id + 1, 0, Tarea("Pedir presupuesto", null, null), hecha = true)

        assertEquals(listOf("Pedir presupuesto"), reuniones.tareasAbiertas().first().map { it.tarea.descripcion })
    }

    @Test
    fun siElResumenCambioMarcarUnaTareaViejaNoMarcaOtra() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", null, null))
        val vista = reuniones.tareasAbiertas().first().single()
        // Se vuelve a hacer el Resumen: en el lugar 0 queda otra Tarea.
        val nuevo = reuniones.resumen(reunion.id).first()!!.copy(tareas = listOf(Tarea("Comprar membrana", null, null)))
        repositorio.guardarResumen(reunion.id, nuevo)

        reuniones.marcarTarea(reunion.id, vista.indice, vista.tarea, hecha = true)

        assertEquals(listOf("Comprar membrana"), reuniones.tareasAbiertas().first().map { it.tarea.descripcion })
    }

    @Test
    fun borrarLaReunionSacaSusTareasDeLasAbiertas() = runTest {
        val reunion = resumida(Tarea("Pedir presupuesto", null, null))

        reuniones.borrar(reunion.id)

        assertEquals(emptyList<TareaAbierta>(), reuniones.tareasAbiertas().first())
    }
}
