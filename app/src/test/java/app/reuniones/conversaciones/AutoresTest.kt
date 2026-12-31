package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeSinSaldoEnMemoria
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.HablanteDeFila
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.conNombres
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Ponerle nombre a un Autor y filtrar sus mensajes, por la interfaz pública de [Conversaciones]. */
class AutoresTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val marca = SinSaldoDeAnthropic(AlmacenDeSinSaldoEnMemoria())
    private var deReuniones: List<String> = emptyList()
    private val conversaciones by lazy {
        Conversaciones(repositorio, archivos, resumidor, ColaFalsa(), marca, reloj, nombresDeReuniones = flowOf(deReuniones))
    }

    private val chat = ChatInventado(
        """
        30/12/2026, 09:06 - Ana Inventada: Hola equipo
        30/12/2026, 09:07 - Beto Inventado: Salimos el sábado a las 10
        30/12/2026, 09:08 - Carla Inventada: Yo llevo las sillas
        30/12/2026, 09:09 - Ana Inventada: Dale
        """.trimIndent(),
    )
    private val otro = ChatInventado(
        "30/12/2026, 10:00 - Dani Inventado: Feliz año",
        nombre = "Chat de WhatsApp con Dani Inventado.zip",
        archivoDeTexto = "Chat de WhatsApp con Dani Inventado.txt",
    )

    private suspend fun crear(chat: ChatInventado = this.chat) = conversaciones.crearDe(chat)
    private suspend fun autores(id: Long) = conversaciones.conversacion(id).first()!!.autores
    private suspend fun nombres(id: Long) = autores(id).map { it.nombre }

    @Test
    fun `el nombre puesto reemplaza al de WhatsApp en el Autor`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 2, "  Beto  ")

        assertEquals(listOf("Ana Inventada", "Beto", "Carla Inventada"), nombres(id))
        assertEquals("Beto Inventado", autores(id)[1].nombreDeWhatsApp)
    }

    @Test
    fun `cambiar un nombre no toca los mensajes ni pide otro Resumen`() = runTest {
        val id = crear()
        conversaciones.procesar(id)
        val antes = conversaciones.mensajes(id).first()
        val resumen = conversaciones.resumen(id).first()!!
        val pedidos = resumidor.pedidos.size

        conversaciones.nombrarAutor(id, 1, "Ani")

        assertEquals(antes, conversaciones.mensajes(id).first())
        assertEquals(resumen, conversaciones.resumen(id).first())
        assertEquals(pedidos, resumidor.pedidos.size)
        // El Resumen guardado dice «Autor 1»; con los nombres puestos dice «Ani», también en las Tareas.
        assertEquals("Autor 1", resumen.tareas.single().responsable)
        assertEquals("Ani", resumen.conNombresDe(autores(id)).tareas.single().responsable)
    }

    @Test
    fun `un nombre en blanco devuelve el de WhatsApp`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 1, "Ani")
        conversaciones.nombrarAutor(id, 1, "   ")

        assertEquals("Ana Inventada", autores(id)[0].nombre)
        assertNull(autores(id)[0].nombrePuesto)
    }

    @Test
    fun `dos Autores con el mismo nombre son una sola persona y se escriben igual`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 1, "Ana")
        conversaciones.nombrarAutor(id, 3, "  ana ")

        assertEquals(listOf("Ana", "Beto Inventado", "Ana"), nombres(id))
        val personas = autores(id).personas()
        assertEquals(listOf(1, 2), personas.map { it.autor })
        assertEquals(listOf(1, 3), personas.first().autores)
    }

    @Test
    fun `en la Lista y en las Tareas abiertas dos Autores con el mismo nombre son una sola persona`() = runTest {
        resumidor.resumen = resumidor.resumen.copy(tareas = listOf(Tarea("Llevar las sillas", "Autor 3", null), Tarea("Avisar", "Dani", null)))
        val id = crear()
        conversaciones.procesar(id)
        conversaciones.nombrarAutor(id, 1, "Ana")
        conversaciones.nombrarAutor(id, 3, "Ana")

        assertEquals(listOf(HablanteDeFila(1, "Ana"), HablanteDeFila(2, "Beto Inventado")), conversaciones.filas().first().single().autores)
        assertEquals(listOf(1, null), conversaciones.tareasAbiertas().first().map { it.numeroDeResponsable })
    }

    @Test
    fun `con todas sus voces el cambio llega a los Autores de la misma persona`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 1, "ana")
        conversaciones.nombrarAutor(id, 3, "ana")

        conversaciones.nombrarAutor(id, 1, "Ana", todasSusVoces = true)
        assertEquals(listOf("Ana", "Beto Inventado", "Ana"), nombres(id))

        // Sin la opción, solo cambia ese Autor y se separan.
        conversaciones.nombrarAutor(id, 3, "Clara")
        assertEquals(listOf("Ana", "Beto Inventado", "Clara"), nombres(id))
    }

    @Test
    fun `un nombre en un Autor no cambia a Autor 10`() {
        val autores = (1..10).map { Autor(it, "Persona $it") }.map { if (it.numero == 1) it.copy(nombrePuesto = "Ani") else it }
        assertEquals("Ani y Persona 10", conNombres("Autor 1 y Autor 10", autores.nombres(), "Autor"))
    }

    @Test
    fun `nombrar un Autor que no existe no hace nada`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 9, "Nadie")
        conversaciones.nombrarAutor(id + 1, 1, "Nadie")

        assertEquals(listOf("Ana Inventada", "Beto Inventado", "Carla Inventada"), nombres(id))
    }

    @Test
    fun `los nombres para elegir traen primero los de la Conversacion, despues los de las otras y las Reuniones, sin repetir`() = runTest {
        deReuniones = listOf("Ernesto", "ana")
        val vieja = crear(chat)
        val nueva = crear(otro)
        conversaciones.nombrarAutor(vieja, 1, "Ana")
        conversaciones.nombrarAutor(vieja, 2, "Beto")
        conversaciones.nombrarAutor(nueva, 1, "Dani")

        assertEquals(listOf("Dani", "Ana", "Beto", "Ernesto"), conversaciones.nombresParaElegir(nueva).first())
        assertEquals(listOf("Ana", "Beto", "Dani", "Ernesto"), conversaciones.nombresParaElegir(vieja).first())
    }

    @Test
    fun `los nombres usados en las Conversaciones sirven a las Reuniones`() = runTest {
        val vieja = crear(chat)
        val nueva = crear(otro)
        conversaciones.nombrarAutor(vieja, 1, "Ana")
        conversaciones.nombrarAutor(nueva, 1, "Dani")

        assertEquals(listOf("Dani", "Ana"), nombresUsados(repositorio.observarTodas().first()))
    }

    @Test
    fun `un chip por persona filtra los mensajes y un mensaje marcado se muestra igual`() = runTest {
        val id = crear()
        conversaciones.nombrarAutor(id, 1, "Ana")
        conversaciones.nombrarAutor(id, 3, "Ana")
        val autores = autores(id)
        val mensajes = conversaciones.mensajes(id).first()

        assertEquals(listOf(1, 2, 3, 4), mensajes.visibles(autores, persona = null).map { it.numero })
        // Ana (Autores 1 y 3) es una sola persona: sus tres mensajes.
        assertEquals(listOf(1, 3, 4), mensajes.visibles(autores, persona = 1).map { it.numero })
        assertEquals(listOf(2), mensajes.visibles(autores, persona = 2).map { it.numero })
        // Una Mención al mensaje 2, oculto por el filtro, lo muestra igual y en su lugar.
        assertEquals(listOf(1, 2, 3, 4), mensajes.visibles(autores, persona = 1, mostrar = 2).map { it.numero })
    }
}
