package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeSinSaldoEnMemoria
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TareaAbiertaDeConversacion
import app.reuniones.reuniones.buscar
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Lo que ya se hace con una Reunión, ahora con una Conversación: cambiar el título, buscar y ver sus Tareas abiertas. */
class TituloBusquedaYTareasTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val conversaciones = Conversaciones(
        repositorio, ArchivosDeChatsEnMemoria(), resumidor, ColaFalsa(), SinSaldoDeAnthropic(AlmacenDeSinSaldoEnMemoria()), reloj,
    )

    private val chat = ChatInventado(
        """
        30/12/2026, 09:06 - Ana Inventada: Hola equipo
        30/12/2026, 09:07 - Beto Inventado: Salimos el sábado a las 10
        30/12/2026, 09:08 - Ana Inventada: Yo llevo las sillas
        """.trimIndent(),
    )

    private suspend fun resumida(): Long = conversaciones.crearDe(chat).also { conversaciones.procesar(it) }
    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun encontradas(texto: String) = conversaciones.filas().first().buscar(texto).map { it.conversacion.id }

    @Test
    fun `el titulo se puede cambiar y se ve en la Conversacion`() = runTest {
        val id = resumida()

        conversaciones.cambiarTitulo(id, "  Salida del sábado ")

        assertEquals("Salida del sábado", conversacion(id).titulo)
        assertEquals("Club Inventado", conversacion(id).nombreDelChat)
    }

    @Test
    fun `un titulo vacio vuelve al nombre del chat`() = runTest {
        val id = resumida()
        conversaciones.cambiarTitulo(id, "Salida del sábado")

        conversaciones.cambiarTitulo(id, "   ")

        assertEquals("Club Inventado", conversacion(id).titulo)
        assertEquals(null, conversacion(id).tituloPuesto)
    }

    @Test
    fun `un titulo igual al nombre del chat no deja titulo puesto`() = runTest {
        val id = resumida()

        conversaciones.cambiarTitulo(id, " Club Inventado ")

        assertEquals(null, conversacion(id).tituloPuesto)
    }

    @Test
    fun `cambiar el titulo no toca el estado ni el Resumen`() = runTest {
        val id = resumida()
        val antes = conversaciones.resumen(id).first()

        conversaciones.cambiarTitulo(id, "Otro")

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(antes, conversaciones.resumen(id).first())
    }

    @Test
    fun `cambiar el titulo de una Conversacion que ya no existe no hace nada`() = runTest {
        conversaciones.cambiarTitulo(99, "Nada")

        assertEquals(emptyList<Long>(), encontradas(""))
    }

    @Test
    fun `la busqueda mira el titulo puesto y tambien el nombre original del chat`() = runTest {
        val id = resumida()
        conversaciones.cambiarTitulo(id, "Excursión")

        assertEquals(listOf(id), encontradas("excursion"))
        assertEquals(listOf(id), encontradas("club inventado"))
    }

    @Test
    fun `la busqueda mira el Resumen`() = runTest {
        val id = resumida()

        assertEquals(listOf(id), encontradas("SALIDA del sabado"))
        assertEquals(listOf(id), encontradas("sillas"))
        assertEquals(listOf(id), encontradas("¿Quién maneja?"))
    }

    @Test
    fun `la busqueda ve a los Autores con su nombre y no como Autor N`() = runTest {
        val id = resumida()

        assertEquals(listOf(id), encontradas("Ana Inventada"))
        assertEquals(emptyList<Long>(), encontradas("Autor 1"))
    }

    @Test
    fun `la busqueda no mira los mensajes`() = runTest {
        val id = resumida()

        // Está en un mensaje («Salimos el sábado a las 10»), pero no en el título ni en el Resumen.
        assertEquals(emptyList<Long>(), encontradas("salimos"))
        assertEquals(emptyList<Long>(), encontradas("hola equipo"))
        assertEquals(listOf(id), encontradas("sábado"))
    }

    @Test
    fun `una Conversacion sin Resumen se encuentra por su titulo y su chat`() = runTest {
        val id = conversaciones.crearDe(chat)

        assertEquals(listOf(id), encontradas("club"))
        assertEquals(emptyList<Long>(), encontradas("sillas"))
    }

    @Test
    fun `las Tareas abiertas de una Conversacion traen su Conversacion y el nombre del Autor`() = runTest {
        val id = resumida()

        val abierta = conversaciones.tareasAbiertas().first().single()

        assertEquals(conversacion(id), abierta.conversacion)
        assertEquals("Llevar las sillas", abierta.tarea.descripcion)
        assertEquals("Autor 1", abierta.tarea.responsable)
        assertEquals("Ana Inventada", abierta.conNombres.responsable)
        assertEquals(0, abierta.indice)
    }

    @Test
    fun `la Tarea abierta lleva el titulo nuevo de su Conversacion`() = runTest {
        val id = resumida()
        conversaciones.cambiarTitulo(id, "Excursión")

        assertEquals("Excursión", conversaciones.tareasAbiertas().first().single().conversacion.titulo)
    }

    @Test
    fun `una Tarea marcada como hecha sale de las abiertas y vuelve al desmarcarla`() = runTest {
        resumidor.resumen = resumidor.resumen.copy(tareas = listOf(Tarea("Llevar las sillas", "Autor 1", null), Tarea("Traer hielo", "Autor 2", null)))
        val id = resumida()

        conversaciones.marcarTarea(id, 0, hecha = true, esperada = resumidor.resumen.tareas[0])

        assertEquals(listOf("Traer hielo"), conversaciones.tareasAbiertas().first().map { it.tarea.descripcion })
        assertEquals(listOf(true, false), conversaciones.resumen(id).first()!!.tareas.map { it.hecha })
        assertEquals(listOf(1), conversaciones.tareasAbiertas().first().map { it.indice })

        conversaciones.marcarTarea(id, 0, hecha = false, esperada = resumidor.resumen.tareas[0])

        assertEquals(listOf("Llevar las sillas", "Traer hielo"), conversaciones.tareasAbiertas().first().map { it.tarea.descripcion })
    }

    @Test
    fun `marcar una Tarea que ya no es la que vio el usuario no hace nada`() = runTest {
        val id = resumida()

        conversaciones.marcarTarea(id, 0, hecha = true, esperada = Tarea("Otra cosa", null, null))

        assertEquals(1, conversaciones.tareasAbiertas().first().size)
    }

    @Test
    fun `sin Resumen no hay Tareas abiertas`() = runTest {
        conversaciones.crearDe(chat)

        assertEquals(emptyList<TareaAbiertaDeConversacion>(), conversaciones.tareasAbiertas().first())
        assertTrue(conversaciones.resumen(1).first() == null as Resumen?)
    }
}
