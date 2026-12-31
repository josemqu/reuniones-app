package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** El permiso de la hoja y la Transcripción de los audios de una Conversación, por la interfaz pública de [Conversaciones]. */
@OptIn(ExperimentalCoroutinesApi::class)
class TranscribirAudiosTest {
    private class DescargadorFalso : DescargadorDelModelo {
        override val estado = MutableStateFlow<EstadoDeLaDescarga>(EstadoDeLaDescarga.Inactiva)
        var pedidas = 0
        override fun pedir() { pedidas++ }
        override fun cancelar() { estado.value = EstadoDeLaDescarga.Inactiva }
    }

    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z"))
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val descargador = DescargadorFalso()
    private val formas = AlmacenDeFormaEnMemoria()
    private val archivos = ArchivosDeChatsEnMemoria()
    private val conversaciones = Conversaciones(
        repositorio, archivos, resumidor, cola, reloj = reloj, transcriptor = nube, transcriptorEnElTelefono = telefono,
        almacenDelModelo = modelo, descargador = descargador, almacenDeForma = formas,
    )

    /** El último día tiene tres audios que llegaron y uno que no; el día anterior, ninguno. */
    private val chat = ChatInventado(
        """
        28/12/2026, 10:00 - Ana Inventada: PTT-0.opus (archivo adjunto)
        29/12/2026, 10:00 - Ana Inventada: Nada por hoy
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        30/12/2026, 09:03 - Beto Inventado: PTT-3.opus (archivo adjunto)
        30/12/2026, 09:04 - Beto Inventado: PTT-4.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-0.opus", "PTT-1.opus", "PTT-2.opus", "PTT-3.opus"),
    )

    private fun hoja() = conversaciones.enLaHoja.value as ChatEnLaHoja.Leido
    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun audios(id: Long) = conversaciones.mensajes(id).first().mapNotNull { it.audio }
    private fun dice(texto: String) = listOf(Segmento(1, Duration.ZERO, Duration.ofSeconds(4), texto))
    private fun archivosDe(rutas: List<String>) = rutas.map { it.substringAfterLast('/') }

    /** Cada audio dice algo distinto, según su archivo. */
    private fun cadaUnoDiceLoSuyo() {
        nube.durante = { nube.segmentos = dice("Digo ${archivosDe(nube.transcritas).last()}") }
        telefono.durante = { telefono.segmentos = dice("Digo ${archivosDe(telefono.transcritas).last()}") }
    }

    @Test
    fun `la hoja pregunta por los audios que llegaron, con precio y tiempo que cambian con los dias`() = runTest {
        conversaciones.recibir(chat)

        val delDia = hoja().permiso!!
        assertEquals(3, delDia.audios)
        assertEquals(Precios.dolaresDeTranscribir(Duration.ofSeconds(90)), delDia.dolares, 0.0)
        assertEquals(Duration.ofMillis(22_500), delDia.tiempoEnElTelefono)

        conversaciones.elegirDias(OpcionDeDias.TODO)
        assertEquals(4, hoja().permiso!!.audios)
        assertEquals(Duration.ofSeconds(120), hoja().permiso!!.duracion)
        assertEquals(Precios.dolaresDeTranscribir(Duration.ofSeconds(120)), hoja().permiso!!.dolares, 0.0)
    }

    @Test
    fun `sin audios en esos dias no pregunta, y lo marcado no se pierde`() = runTest {
        conversaciones.recibir(chat)
        conversaciones.elegirForma(EN_EL_TELEFONO)
        conversaciones.elegirDias(OpcionDeDias.OTROS)
        conversaciones.moverDesde(-1)
        conversaciones.moverHasta(-1)
        assertNull(hoja().permiso)

        conversaciones.moverHasta(1)
        assertEquals(EN_EL_TELEFONO, hoja().permiso!!.forma)
    }

    @Test
    fun `viene marcada la ultima forma usada y Ahora no no se recuerda`() = runTest {
        conversaciones.recibir(chat)
        assertEquals(EN_LA_NUBE, hoja().permiso!!.forma)

        conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.recibir(chat)
        assertEquals(EN_EL_TELEFONO, hoja().permiso!!.forma)

        conversaciones.crearDe(chat, forma = null)
        conversaciones.recibir(chat)
        assertEquals(EN_EL_TELEFONO, hoja().permiso!!.forma)
        // Cancelar tampoco cuenta como usarla.
        conversaciones.elegirForma(EN_LA_NUBE)
        conversaciones.cancelar()
        assertEquals(EN_EL_TELEFONO, formas.ultima())
    }

    @Test
    fun `Ahora no la deja Sin transcribir y nada se transcribe`() = runTest {
        val id = conversaciones.crearDe(chat, forma = null)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
        assertNull(conversacion(id).forma)
        assertEquals(emptyList<Long>(), cola.programadas)
        assertEquals(emptyList<String>(), nube.transcritas + telefono.transcritas)
    }

    @Test
    fun `en la nube transcribe en el orden del chat, sin separar Hablantes, y despues resume`() = runTest {
        cadaUnoDiceLoSuyo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id), cola.programadas)
        assertEquals(emptyList<Long>(), cola.sinInternet)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(listOf("PTT-1.opus", "PTT-2.opus", "PTT-3.opus"), archivosDe(nube.transcritas))
        assertEquals(listOf(false, false, false), nube.conHablantes)
        assertEquals(emptyList<String>(), telefono.transcritas)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(listOf("Digo PTT-1.opus", "Digo PTT-2.opus", "Digo PTT-3.opus", null), audios(id).map { it.transcripcion })
        assertEquals(90.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
        assertEquals(
            """
            [1] 30/12/2026 09:00 · Autor 1 (Ana Inventada): Hola equipo
            [2] 30/12/2026 09:01 · Autor 2 (Beto Inventado) (audio): Digo PTT-1.opus
            [3] 30/12/2026 09:02 · Autor 1 (Ana Inventada) (audio): Digo PTT-2.opus
            [4] 30/12/2026 09:03 · Autor 2 (Beto Inventado) (audio): Digo PTT-3.opus
            [5] 30/12/2026 09:04 · Autor 2 (Beto Inventado): [audio que no llegó]
            """.trimIndent(),
            resumidor.pedidos.single().first,
        )
    }

    @Test
    fun `en el telefono no pide internet ni suma Costo de audio, y el Resumen espera la red`() = runTest {
        cadaUnoDiceLoSuyo()
        resumidor.falla = TipoFallo.SIN_CONEXION
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        assertEquals(listOf(id), cola.sinInternet)
        assertFalse(conversaciones.sePuedeProcesarSinPrimerPlano(id))

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id, exigiaInternet = false))

        assertEquals(3, telefono.transcritas.size)
        assertEquals(emptyList<String>(), nube.transcritas)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        // Vuelve a la cola, ahora con internet.
        assertEquals(listOf(id), cola.reprogramadas)
        assertEquals(listOf(id), cola.sinInternet)
        assertTrue(conversaciones.sePuedeProcesarSinPrimerPlano(id))

        resumidor.falla = null
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(3, telefono.transcritas.size)
        assertNull(conversaciones.costo(id).first()!!.segundosAudio)
    }

    @Test
    fun `un corte sigue por el audio que faltaba y no suma Costo de mas`() = runTest {
        nube.durante = { if (nube.transcritas.size == 2) awaitCancellation() }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        val trabajo = launch { conversaciones.procesar(id) }
        runCurrent()
        assertEquals(EstadoReunion.TRANSCRIBIENDO, conversacion(id).estado)

        trabajo.cancelAndJoin()

        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.PENDIENTE, EstadoDeAudio.PENDIENTE, EstadoDeAudio.NO_LLEGO), audios(id).map { it.estado })
        assertEquals(Costo(segundosAudio = 30.0), conversaciones.costo(id).first())

        conversaciones.procesar(id)
        // El segundo se cortó antes de terminar: es el único que se manda otra vez.
        assertEquals(listOf("PTT-1.opus", "PTT-2.opus", "PTT-2.opus", "PTT-3.opus"), archivosDe(nube.transcritas))
        assertEquals(90.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `si la app se cierra de golpe mientras transcribe, al volver sigue`() = runTest {
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        repositorio.guardar(conversacion(id).copy(estado = EstadoReunion.TRANSCRIBIENDO))

        conversaciones.procesar(id)

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `el Costo suma los intentos fallidos que el servicio cobro`() = runTest {
        nube.falla = TipoFallo.SERVIDOR
        nube.costoAlFallar = Costo(segundosAudio = 10.0)
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(1, conversacion(id).fallosSeguidos)

        nube.falla = null
        conversaciones.procesar(id)

        assertEquals(100.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
        assertEquals(0, conversacion(id).fallosSeguidos)
    }

    @Test
    fun `si ElevenLabs no dice cuanto cobro vale lo que dura el audio`() = runTest {
        nube.segundosAudio = null
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertEquals(90.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
    }

    @Test
    fun `dice que audio transcribe con una sola barra, tambien en la Lista`() = runTest {
        archivos.duracion = Duration.ofSeconds(10)
        val vistos = mutableListOf<AvanceDeAudios?>()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertNull(conversaciones.avance(id).first())
        nube.durante = {
            nube.subir(1f)
            vistos += conversaciones.avance(id).first()
            assertEquals(vistos.last(), conversaciones.filas().first().single().avance)
        }

        conversaciones.procesar(id)

        assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), vistos.map { it!!.audio to it.total })
        // Media parte del audio en curso (la subida) más los que ya están.
        assertEquals(listOf(0.5f / 3, 1.5f / 3, 2.5f / 3), vistos.map { it!!.fraccion })
        assertNull(conversaciones.avance(id).first())
        assertNull(conversaciones.filas().first().single().avance)
    }

    @Test
    fun `un audio sin palabras no es una falla y se lee audio sin voz`() = runTest {
        nube.segmentos = emptyList()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)

        val mensaje = conversaciones.mensajes(id).first()[1]
        assertEquals(EstadoDeAudio.SIN_VOZ, mensaje.audio!!.estado)
        assertEquals("[audio sin voz]", mensaje.textoVisible())
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertTrue("(Beto Inventado): [audio sin voz]" in resumidor.pedidos.single().first)
        assertEquals(90.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
    }

    @Test
    fun `sin clave frena, nunca cambia de forma, y sigue sola con la clave`() = runTest {
        nube.falla = TipoFallo.FALTA_CLAVE
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)

        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
        assertEquals(PasoProcesamiento.TRANSCRIBIR, conversacion(id).error!!.paso)
        assertEquals(1, nube.transcritas.size)
        assertEquals(emptyList<String>(), telefono.transcritas)
        assertTrue(resumidor.pedidos.isEmpty())

        nube.falla = null
        conversaciones.reintentarSiFaltabaLaClave(id, Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.GUARDADA, modeloListo = true))
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
    }

    @Test
    fun `un audio que el servicio rechaza no traba la Conversacion`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { nube.transcritas.last() == nube.transcritas.first() } }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(listOf(EstadoDeAudio.FALLO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), audios(id).map { it.estado })
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `sin el Modelo pide la descarga y espera, y sigue cuando esta`() = runTest {
        modelo.listo = false
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        assertEquals(1, descargador.pedidas)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id, exigiaInternet = false))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)

        modelo.listo = true
        conversaciones.procesar(id, exigiaInternet = false)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(emptyList<String>(), nube.transcritas)
    }

    @Test
    fun `si fallo la descarga del Modelo muestra el error y Reintentar la pide de nuevo`() = runTest {
        modelo.listo = false
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        descargador.estado.value = EstadoDeLaDescarga.Fallida("sin espacio")
        conversaciones.procesar(id, exigiaInternet = false)
        assertEquals(TipoFallo.FALLO_LA_DESCARGA, conversacion(id).error!!.tipo)

        conversaciones.reintentar(id)

        assertEquals(EstadoDeLaDescarga.Inactiva, descargador.estado.value)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(id, id), cola.sinInternet)
    }

    @Test
    fun `si la borran mientras se transcribe no queda nada suelto`() = runTest {
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        nube.durante = { conversaciones.borrar(id) }

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(1, nube.transcritas.size)
        assertNull(repositorio.costo(id))
        assertEquals(emptyList<Mensaje>(), repositorio.mensajes(id))
    }

    @Test
    fun `suma lo que tardaron todos los audios`() = runTest {
        nube.durante = { reloj.avanzar(Duration.ofSeconds(2)) }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertEquals(Duration.ofSeconds(6), conversacion(id).tiempoTranscribir)
    }
}
