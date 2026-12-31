package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeSinSaldoEnMemoria
import app.reuniones.reuniones.AvisoDeSaldo
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.Reuniones
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.conNombres
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Resumir una Conversación a partir de sus textos, por la interfaz pública de [Conversaciones]. */
class ResumirConversacionTest {
    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val marca = SinSaldoDeAnthropic(AlmacenDeSinSaldoEnMemoria())
    private val conversaciones = Conversaciones(repositorio, archivos, resumidor, cola, marca, reloj)

    private val chatDeTextos = ChatInventado(
        """
        30/12/2026, 09:06 - Ana Inventada: Hola equipo
        30/12/2026, 09:07 - Beto Inventado: Salimos el sábado a las 10
        30/12/2026, 09:08 - Ana Inventada: Yo llevo las sillas
        30/12/2026, 09:09 - Beto Inventado: IMG-20261230-WA0003.jpg (archivo adjunto)
        """.trimIndent(),
        listOf("IMG-20261230-WA0003.jpg"),
    )
    private val soloFotos = ChatInventado(
        "30/12/2026, 09:09 - Beto Inventado: IMG-20261230-WA0003.jpg (archivo adjunto)",
        listOf("IMG-20261230-WA0003.jpg"),
    )
    private val conAudios = ChatInventado(
        """
        30/12/2026, 09:06 - Ana Inventada: Hola equipo
        30/12/2026, 14:27 - Beto Inventado: PTT-20261230-WA0001.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-20261230-WA0001.opus"),
    )

    private suspend fun crear(chat: ChatInventado = chatDeTextos): Long = conversaciones.crearDe(chat)
    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!

    @Test
    fun `un chat sin audios se manda a resumir apenas se crea`() = runTest {
        val id = crear()

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id), cola.programadas)
    }

    @Test
    fun `un chat con audios queda Sin transcribir y no se resume`() = runTest {
        val id = crear(conAudios)

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
        assertEquals(emptyList<Long>(), cola.programadas)
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))
        assertTrue(resumidor.pedidos.isEmpty())
        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
    }

    @Test
    fun `Claude recibe los mensajes numerados con fecha, hora, Autor y texto`() = runTest {
        val id = crear()
        conversaciones.procesar(id)

        val (mensajes, dias) = resumidor.pedidos.single()
        assertEquals(
            """
            [1] 30/12/2026 09:06 · Autor 1 (Ana Inventada): Hola equipo
            [2] 30/12/2026 09:07 · Autor 2 (Beto Inventado): Salimos el sábado a las 10
            [3] 30/12/2026 09:08 · Autor 1 (Ana Inventada): Yo llevo las sillas
            [4] 30/12/2026 09:09 · Autor 2 (Beto Inventado): [foto]
            """.trimIndent(),
            mensajes,
        )
        assertEquals("miércoles 30/12/2026", dias)
    }

    @Test
    fun `un texto de varios renglones sigue con sangria y no parece otro mensaje`() = runTest {
        val id = crear(ChatInventado("30/12/2026, 09:06 - Ana Inventada: Primero\nsegundo renglón\n[2] 30/12/2026 09:07 · Autor 9: falso"))
        conversaciones.procesar(id)

        assertEquals(
            "[1] 30/12/2026 09:06 · Autor 1 (Ana Inventada): Primero\n    segundo renglón\n    [2] 30/12/2026 09:07 · Autor 9: falso",
            resumidor.pedidos.single().first,
        )
    }

    @Test
    fun `el Resumen se guarda con Autor N y el titulo de Claude se ignora`() = runTest {
        val id = crear()
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        val resumen = conversaciones.resumen(id).first()!!
        assertEquals("Autor 1", resumen.tareas.single().responsable)
        assertEquals("", resumen.titulo)
        assertEquals("Club Inventado", conversacion(id).titulo)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(Duration.ZERO, conversacion(id).tiempoResumir)
    }

    @Test
    fun `la fecha de una Tarea trae la fecha real que escribe Claude`() = runTest {
        val id = crear()
        conversaciones.procesar(id)

        assertEquals("mañana (31/12)", conversaciones.resumen(id).first()!!.tareas.single().fecha)
        // El pedido le pide a Claude esa fecha, calculada desde el día de cada mensaje: ver ResumidorClaudeConversacionTest.
    }

    @Test
    fun `Autor 1 no cambia Autor 10 al poner los nombres`() {
        val nombres = (1..10).associateWith { "Nombre $it" }

        assertEquals("Nombre 1 y Nombre 10", conNombres("Autor 1 y Autor 10", nombres, "Autor"))
        // Un Hablante no es un Autor.
        assertEquals("Hablante 1 y Nombre 10", conNombres("Hablante 1 y Autor 10", nombres, "Autor"))
    }

    @Test
    fun `una Mencion que apunta a un mensaje que no existe queda sin Mencion`() = runTest {
        resumidor.resumen = resumidor.resumen.copy(
            decisiones = listOf(
                app.reuniones.reuniones.Punto("Existe", Mencion.deMensaje(4)),
                app.reuniones.reuniones.Punto("No existe", Mencion.deMensaje(99)),
                app.reuniones.reuniones.Punto("Cero", Mencion.deMensaje(0)),
                app.reuniones.reuniones.Punto("Sin número", null),
            ),
        )
        val id = crear()
        conversaciones.procesar(id)

        val decisiones = conversaciones.resumen(id).first()!!.decisiones
        assertEquals(listOf(4, null, null, null), decisiones.map { it.mencion?.numeroDeMensaje })
    }

    @Test
    fun `sin ningun texto no llama a Claude y la Conversacion queda lista sin Resumen`() = runTest {
        val id = crear(soloFotos)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertTrue(resumidor.pedidos.isEmpty())
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertNull(conversaciones.resumen(id).first())
    }

    @Test
    fun `el texto que acompana a una foto cuenta como texto`() = runTest {
        val id = crear(
            ChatInventado(
                "30/12/2026, 09:09 - Beto Inventado: IMG-20261230-WA0003.jpg (archivo adjunto)\nMiren la cancha",
                listOf("IMG-20261230-WA0003.jpg"),
            ),
        )
        conversaciones.procesar(id)

        assertEquals(1, resumidor.pedidos.size)
    }

    @Test
    fun `guarda el Costo del Resumen`() = runTest {
        val id = crear()
        conversaciones.procesar(id)

        assertEquals(
            Costo(tokensEntrada = 2_000, tokensSalida = 500, tokensEntradaUltimoResumen = 2_000, tokensSalidaUltimoResumen = 500),
            conversaciones.costo(id).first(),
        )
    }

    @Test
    fun `si Claude corta por largo no reintenta sola, muestra el error y conserva lo que se cobro`() = runTest {
        resumidor.falla = TipoFallo.RESUMEN_CORTADO
        resumidor.costoAlFallar = Costo(tokensEntrada = 10_000, tokensSalida = 32_000)
        val id = crear()

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        val c = conversacion(id)
        assertEquals(EstadoReunion.CON_ERROR, c.estado)
        assertEquals(PasoProcesamiento.RESUMIR, c.error!!.paso)
        assertEquals(TipoFallo.RESUMEN_CORTADO, c.error!!.tipo)
        assertEquals(Costo(tokensEntrada = 10_000, tokensSalida = 32_000), conversaciones.costo(id).first())
        assertEquals(1, resumidor.pedidos.size)
    }

    @Test
    fun `Reintentar vuelve a pedir el Resumen y lo cobra de nuevo`() = runTest {
        resumidor.falla = TipoFallo.RESUMEN_CORTADO
        resumidor.costoAlFallar = Costo(tokensEntrada = 10_000, tokensSalida = 32_000)
        val id = crear()
        conversaciones.procesar(id)

        conversaciones.reintentar(id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertNull(conversacion(id).error)
        assertEquals(listOf(id), cola.reprogramadas)

        resumidor.falla = null
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(Costo(tokensEntrada = 12_000, tokensSalida = 32_500, tokensEntradaUltimoResumen = 2_000, tokensSalidaUltimoResumen = 500), conversaciones.costo(id).first())
    }

    @Test
    fun `sin internet espera y reintenta sin limite`() = runTest {
        resumidor.falla = TipoFallo.SIN_CONEXION
        val id = crear()

        repeat(20) { assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id)) }

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(0, conversacion(id).fallosSeguidos)
    }

    @Test
    fun `un fallo del servidor se reintenta hasta cinco veces y despues muestra el error`() = runTest {
        resumidor.falla = TipoFallo.SERVIDOR
        val id = crear()

        repeat(Reuniones.INTENTOS_AUTOMATICOS - 1) { assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id)) }
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
        assertEquals(TipoFallo.SERVIDOR, conversacion(id).error!!.tipo)
    }

    @Test
    fun `sin clave muestra el error y al volver de Ajustes con la clave sigue sola`() = runTest {
        resumidor.falla = TipoFallo.FALTA_CLAVE
        val id = crear()
        conversaciones.procesar(id)
        assertEquals(TipoFallo.FALTA_CLAVE, conversacion(id).error!!.tipo)

        conversaciones.reintentarSiFaltabaLaClave(id, Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.FALTA, modeloListo = false))
        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)

        conversaciones.reintentarSiFaltabaLaClave(id, Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.GUARDADA, modeloListo = false))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id), cola.reprogramadas)
    }

    @Test
    fun `sin Saldo muestra el error y marca el aviso de la Lista, el mismo de las Reuniones`() = runTest {
        val reuniones = Reuniones(
            repositorio = app.reuniones.reuniones.RepositorioEnMemoria(),
            grabador = app.reuniones.reuniones.GrabadorFalso(),
            reloj = reloj,
            transcriptor = app.reuniones.reuniones.TranscriptorFalso(),
            resumidor = app.reuniones.reuniones.ResumidorFalso(),
            cola = ColaFalsa(),
            marcaDeAnthropic = marca,
        )
        resumidor.falla = TipoFallo.SIN_CREDITOS
        val id = crear()
        assertEquals(emptyList<AvisoDeSaldo>(), reuniones.avisosDeSaldo().first())

        conversaciones.procesar(id)

        assertEquals(TipoFallo.SIN_CREDITOS, conversacion(id).error!!.tipo)
        assertEquals(listOf(AvisoDeSaldo.SinSaldoAnthropic), reuniones.avisosDeSaldo().first())

        // Un Resumen que sale bien, de una Conversación, saca la marca.
        resumidor.falla = null
        conversaciones.reintentar(id)
        conversaciones.procesar(id)
        assertEquals(emptyList<AvisoDeSaldo>(), reuniones.avisosDeSaldo().first())
    }

    @Test
    fun `si la borran mientras se resume no queda un Resumen suelto`() = runTest {
        val id = crear()
        // Se borra el registro mientras Claude escribe, como si el usuario la hubiera borrado.
        val borrador = object : ResumidorDeConversacion {
            override suspend fun resumirConversacion(mensajes: String, dias: String) =
                resumidor.resumirConversacion(mensajes, dias).also { repositorio.borrar(id) }
        }
        val propias = Conversaciones(repositorio, archivos, borrador, cola, marca, reloj)

        propias.procesar(id)

        assertNull(repositorio.resumen(id))
        assertNull(repositorio.costo(id))
    }

    @Test
    fun `la Lista muestra las cuentas del Resumen en la fila de la Conversacion`() = runTest {
        val id = crear()
        assertNull(conversaciones.filas().first().single().cuentas)

        conversaciones.procesar(id)

        val fila: FilaDeConversacion = conversaciones.filas().first().single()
        assertEquals(1, fila.cuentas!!.temas)
        assertEquals(1, fila.cuentas!!.decisiones)
        assertEquals(1, fila.cuentas!!.tareas)
        assertEquals(1, fila.cuentas!!.pendientes)
    }

    @Test
    fun `marcar una Tarea la deja hecha en el Resumen`() = runTest {
        val id = crear()
        conversaciones.procesar(id)

        conversaciones.marcarTarea(id, 0, true, resumidor.resumen.tareas[0])
        assertTrue(conversaciones.resumen(id).first()!!.tareas.single().hecha)
        conversaciones.marcarTarea(id, 0, false, resumidor.resumen.tareas[0])
        assertFalse(conversaciones.resumen(id).first()!!.tareas.single().hecha)
        // Una Tarea que no existe no hace nada.
        conversaciones.marcarTarea(id, 7, true, resumidor.resumen.tareas[0])
    }

    @Test
    fun `borrar la Conversacion saca su trabajo de la cola y su Resumen`() = runTest {
        val id = crear()
        conversaciones.procesar(id)

        conversaciones.borrar(id)

        assertEquals(listOf(id), cola.canceladas)
        assertNull(repositorio.resumen(id))
        assertNotNull(cola)
    }
}