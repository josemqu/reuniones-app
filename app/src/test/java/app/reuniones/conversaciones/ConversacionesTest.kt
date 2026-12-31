package app.reuniones.conversaciones

import app.reuniones.conversaciones.ChatEnLaHoja.Motivo
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.FilaDeReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.SinModelo
import app.reuniones.reuniones.agruparPorFecha
import app.reuniones.reuniones.buscar
import app.reuniones.reuniones.juntarFilas
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConversacionesTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val conversaciones = Conversaciones(repositorio, archivos)

    private val chat = ChatInventado(
        """
        28/12/2026, 20:00 - Carla Inventada: PTT-20261228-WA0009.opus (archivo adjunto)
        29/12/2026, 09:06 - Ana Inventada: Un mensaje de ayer
        30/12/2026, 09:06 - Beto Inventado: Hola equipo
        30/12/2026, 14:27 - Ana Inventada: PTT-20261230-WA0001.opus (archivo adjunto)
        30/12/2026, 14:28 - Beto Inventado: PTT-20261230-WA0002.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-20261228-WA0009.opus", "PTT-20261230-WA0001.opus", "IMG-20261230-WA0003.jpg"),
    )
    private val otro = ChatInventado(
        "2/1/2027, 10:00 - Dani Inventado: Feliz año",
        nombre = "Chat de WhatsApp con Dani Inventado.zip",
        archivoDeTexto = "Chat de WhatsApp con Dani Inventado.txt",
    )
    private val leido = ChatEnLaHoja.Leido(
        "Club Inventado",
        primerDia = LocalDate.of(2026, 12, 28),
        ultimoDia = LocalDate.of(2026, 12, 30),
        opcion = OpcionDeDias.ULTIMO_DIA,
        desde = LocalDate.of(2026, 12, 30),
        hasta = LocalDate.of(2026, 12, 30),
        // Cada audio dura 30 s; uno del último día no vino en el ZIP.
        cuenta = CuentaDeDias(mensajes = 3, audios = 2, minutos = 1, audiosQueNoLlegaron = 1),
        opciones = mapOf(
            OpcionDeDias.ULTIMO_DIA to CuentaDeDias(3, 2, 1, 1),
            OpcionDeDias.ULTIMOS_3 to CuentaDeDias(5, 3, 1, 1),
            OpcionDeDias.ULTIMOS_7 to CuentaDeDias(5, 3, 1, 1),
            OpcionDeDias.TODO to CuentaDeDias(5, 3, 1, 1),
        ),
        permiso = PermisoDeTranscribir(
            audios = 1,
            duracion = Duration.ofSeconds(30),
            dolares = Precios.dolaresDeTranscribir(Duration.ofSeconds(30)),
            tiempoEnLaNube = Duration.ofSeconds(15),
            tiempoEnElTelefono = Duration.ofMillis(7_500),
            forma = FormaDeTranscripcion.EN_LA_NUBE,
            modeloListo = false,
            pesoDelModelo = SinModelo.PESO_APROXIMADO_EN_BYTES,
        ),
    )

    @Test
    fun `mientras copia dice que esta leyendo y despues muestra el nombre y el ultimo dia`() = runTest {
        val copiado = CompletableDeferred<Unit>()
        archivos.alRecibir = { copiado.await() }
        assertNull(conversaciones.enLaHoja.value)

        launch { conversaciones.recibir(chat) }
        runCurrent()
        assertEquals(ChatEnLaHoja.Leyendo, conversaciones.enLaHoja.value)

        copiado.complete(Unit)
        runCurrent()
        assertEquals(leido, conversaciones.enLaHoja.value)
        assertEquals(emptyList<Conversacion>(), repositorio.observarTodas().first())
    }

    @Test
    fun `crear guarda solo el ultimo dia con mensajes y borra el resto`() = runTest {
        conversaciones.recibir(chat)
        conversaciones.elegirForma(null)
        conversaciones.crear()

        val id = (conversaciones.enLaHoja.value as ChatEnLaHoja.Creada).id
        val creada = conversaciones.conversacion(id).first()!!
        assertEquals("Club Inventado", creada.titulo)
        assertEquals(listOf(Autor(1, "Beto Inventado"), Autor(2, "Ana Inventada")), creada.autores)
        assertEquals(LocalDateTime.of(2026, 12, 30, 9, 6), creada.primerMensaje)
        assertEquals(LocalDateTime.of(2026, 12, 30, 14, 28), creada.ultimoMensaje)
        assertEquals(3 to 2, creada.cantidadDeMensajes to creada.cantidadDeAudios)
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, creada.estado)
        val mensajes = conversaciones.mensajes(id).first()
        assertEquals(listOf(1, 2, 3), mensajes.map { it.numero })
        assertEquals(Duration.ofSeconds(30), mensajes[1].audio!!.duracion)
        // Del ZIP solo queda el audio de ese día.
        assertNull(archivos.temporal)
        assertEquals(mapOf(creada.carpeta to listOf("PTT-20261230-WA0001.opus")), archivos.carpetas)
    }

    @Test
    fun `un chat sin audios no queda Sin transcribir y espera para resumirse`() = runTest {
        val id = conversaciones.crearDe(otro)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversaciones.conversacion(id).first()!!.estado)
    }

    @Test
    fun `cancelar mientras copia para la copia y borra todo`() = runTest {
        var cortada = false
        archivos.alRecibir = { try { awaitCancellation() } finally { cortada = true } }
        launch { conversaciones.recibir(chat) }
        runCurrent()

        conversaciones.cancelar()

        assertEquals(true, cortada)
        assertNull(conversaciones.enLaHoja.value)
        assertNull(archivos.temporal)
    }

    @Test
    fun `cancelar con el chat leido borra todo y despues no se puede crear`() = runTest {
        conversaciones.recibir(chat)
        conversaciones.cancelar()
        conversaciones.crear()

        assertNull(conversaciones.enLaHoja.value)
        assertNull(archivos.temporal)
        assertEquals(emptyList<Conversacion>(), repositorio.observarTodas().first())
    }

    @Test
    fun `tocar crear dos veces crea una sola`() = runTest {
        val seguir = CompletableDeferred<Unit>()
        archivos.alGuardar = { seguir.await() }
        conversaciones.recibir(chat)
        launch { conversaciones.crear() }
        runCurrent()
        assertEquals(leido.copy(creando = true), conversaciones.enLaHoja.value)
        launch { conversaciones.crear() }
        runCurrent()
        seguir.complete(Unit)
        runCurrent()
        conversaciones.crear()

        assertEquals(1, repositorio.observarTodas().first().size)
    }

    @Test
    fun `si falla al guardar no queda ni la Conversacion ni sus audios`() = runTest {
        repositorio.falla = IOException("falla de prueba")
        conversaciones.recibir(chat)
        conversaciones.crear()

        assertEquals(ChatEnLaHoja.NoSePudo(Motivo.FORMATO_DESCONOCIDO), conversaciones.enLaHoja.value)
        assertEquals(emptyMap<String, List<String>>(), archivos.carpetas)
        assertNull(archivos.temporal)
    }

    @Test
    fun `si falta espacio lo dice y no queda nada`() = runTest {
        archivos.alRecibir = { throw SinEspacioParaElChat() }
        conversaciones.recibir(chat)
        assertEquals(ChatEnLaHoja.NoSePudo(Motivo.FALTA_ESPACIO), conversaciones.enLaHoja.value)

        archivos.alRecibir = {}
        archivos.alGuardar = { throw SinEspacioParaElChat() }
        conversaciones.recibir(chat)
        conversaciones.crear()
        assertEquals(ChatEnLaHoja.NoSePudo(Motivo.FALTA_ESPACIO), conversaciones.enLaHoja.value)
        assertEquals(emptyList<Conversacion>(), repositorio.observarTodas().first())
    }

    @Test
    fun `un chat nuevo reemplaza al que estaba en la hoja`() = runTest {
        archivos.alRecibir = { awaitCancellation() }
        launch { conversaciones.recibir(chat) }
        runCurrent()
        archivos.alRecibir = {}

        conversaciones.recibir(otro)

        assertEquals(hojaDeUnDia("Dani Inventado", LocalDate.of(2027, 1, 2), mensajes = 1), conversaciones.enLaHoja.value)
        assertEquals(otro, archivos.temporal)
    }

    @Test
    fun `el mismo chat dos veces crea dos Conversaciones`() = runTest {
        val primera = conversaciones.crearDe(chat)
        val segunda = conversaciones.crearDe(chat)

        assertNotEquals(primera, segunda)
        assertEquals(2, archivos.carpetas.size)
        conversaciones.borrar(segunda)
        assertEquals(3, conversaciones.mensajes(primera).first().size)
        assertEquals(1, archivos.carpetas.size)
    }

    @Test
    fun `al abrir borra lo que quedo a medias y conserva lo guardado`() = runTest {
        conversaciones.crearDe(chat)
        val guardadas = archivos.carpetas.toMap()
        // Se cerró de golpe con otro chat a medio crear.
        archivos.carpetas["a-medias"] = listOf("x.opus")
        archivos.temporal = otro

        val alVolver = Conversaciones(repositorio, archivos)
        alVolver.alAbrir()

        assertEquals(guardadas, archivos.carpetas)
        assertNull(archivos.temporal)
        assertNull(alVolver.enLaHoja.value)
    }

    @Test
    fun `si Android cerro la app con la hoja abierta se sigue donde estaba`() = runTest {
        archivos.temporal = chat
        val alVolver = Conversaciones(repositorio, archivos)

        alVolver.alAbrir(seguirConElChat = true)

        assertEquals(leido, alVolver.enLaHoja.value)
    }

    @Test
    fun `volver a la app no toca el chat que esta en la hoja`() = runTest {
        conversaciones.recibir(chat)
        conversaciones.alAbrir()
        assertEquals(leido, conversaciones.enLaHoja.value)
        conversaciones.crear()
        assertEquals(1, repositorio.observarTodas().first().size)
    }

    @Test
    fun `borrar saca la Conversacion sus mensajes y sus audios`() = runTest {
        val id = conversaciones.crearDe(chat)
        conversaciones.borrar(id)

        assertNull(conversaciones.conversacion(id).first())
        assertEquals(emptyList<Mensaje>(), conversaciones.mensajes(id).first())
        assertEquals(emptyMap<String, List<String>>(), archivos.carpetas)
    }

    @Test
    fun `los mensajes se separan por dia`() {
        fun mensaje(numero: Int, dia: Int) = Mensaje(numero, 1, LocalDateTime.of(2026, 12, dia, 10, 0), TipoDeMensaje.TEXTO, "x")
        val dias = listOf(mensaje(1, 27), mensaje(2, 27), mensaje(3, 28)).porDia()
        assertEquals(listOf(LocalDate.of(2026, 12, 27) to listOf(1, 2), LocalDate.of(2026, 12, 28) to listOf(3)), dias.map { d -> d.dia to d.mensajes.map { it.numero } })
    }

    @Test
    fun `la Lista junta las Reuniones y las Conversaciones por fecha aunque tengan el mismo id`() = runTest {
        conversaciones.crearDe(chat)
        conversaciones.crearDe(otro)
        fun reunion(id: Long, inicio: String) = FilaDeReunion(
            Reunion(id, "Reunión $id", Instant.parse(inicio), Duration.ZERO, EstadoReunion.LISTA),
            cuentas = null, hablantes = emptyList(), costoDolares = null, sinVoz = false, textoBuscable = "",
        )
        val reuniones = listOf(reunion(1, "2027-01-02T12:00:00Z"), reunion(2, "2026-12-30T10:00:00Z"))

        val filas = juntarFilas(reuniones, conversaciones.filas().first(), ZoneOffset.UTC)

        assertEquals(listOf("reunion-1", "conversacion-2", "conversacion-1", "reunion-2"), filas.map { it.clave })
        val grupos = filas.agruparPorFecha(Instant.parse("2027-01-02T15:00:00Z"), ZoneOffset.UTC)
        assertEquals(listOf("Hoy" to 2, "Esta semana" to 2), grupos.map { it.grupo.nombre to it.filas.size })
        assertEquals(listOf("conversacion-1"), filas.buscar("club inv").map { it.clave })
        assertEquals(listOf("Beto Inventado", "Ana Inventada"), (filas[2] as FilaDeConversacion).autores.map { it.nombre })
    }
}