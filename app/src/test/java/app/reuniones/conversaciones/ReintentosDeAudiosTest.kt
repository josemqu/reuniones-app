package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los reintentos de los audios y las salidas de sus errores, por la interfaz pública de [Conversaciones]. */
@OptIn(ExperimentalCoroutinesApi::class)
class ReintentosDeAudiosTest {
    private class DescargadorDePrueba : DescargadorDelModelo {
        override val estado = MutableStateFlow<EstadoDeLaDescarga>(EstadoDeLaDescarga.Inactiva)
        override fun pedir() {}
        override fun cancelar() {}
    }

    private val repositorio = RepositorioDeConversacionesEnMemoria()
    private val resumidor = ResumidorDeConversacionFalso()
    private val cola = ColaFalsa()
    private val nube = TranscriptorFalso().apply { segundosAudio = 30.0 }
    private val telefono = TranscriptorEnElTelefonoFalso()
    private val modelo = AlmacenDelModeloFalso().apply { listo = true }
    private val conversaciones = Conversaciones(
        repositorio, ArchivosDeChatsEnMemoria(), resumidor, cola, reloj = RelojFalso(Instant.parse("2026-12-30T20:00:00Z")),
        transcriptor = nube, transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, descargador = DescargadorDePrueba(),
    )

    /** Un texto (mensaje 1) y tres audios (mensajes 2, 3 y 4). */
    private val chat = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        30/12/2026, 09:03 - Beto Inventado: PTT-3.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus", "PTT-3.opus"),
    )
    private val soloAudios = ChatInventado("30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)", listOf("PTT-1.opus"))

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun estados(id: Long) = conversaciones.mensajes(id).first().mapNotNull { it.audio?.estado }
    private fun probados() = nube.transcritas.map { it.substringAfterLast('/').removeSuffix(".opus") }

    private fun fallan(tipo: TipoFallo, vararg audios: String) {
        nube.durante = { nube.falla = tipo.takeIf { probados().last() in audios } }
    }

    private fun andaTodo() {
        nube.durante = {}
        nube.falla = null
        nube.transcritas.clear()
    }

    private companion object {
        val T = EstadoDeAudio.TRANSCRITO
        val F = EstadoDeAudio.FALLO
        val P = EstadoDeAudio.PENDIENTE
    }

    /** Una Conversación Lista con los audios 2 y 3 sin transcribir. */
    private suspend fun conDosAudiosRotos(): Long {
        fallan(TipoFallo.RECHAZADO, "PTT-2", "PTT-3")
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertEquals(listOf(T, F, F), estados(id))
        andaTodo()
        return id
    }

    @Test
    fun `reintentar un segundo audio no corta el pedido en curso y espera su turno`() = runTest {
        val id = conDosAudiosRotos()
        val costo = conversaciones.costo(id).first()!!.segundosAudio!!
        conversaciones.reintentarAudio(id, numero = 3)
        val pedidos = cola.reprogramadas.size
        nube.durante = { if (nube.transcritas.size == 1) conversaciones.reintentarAudio(id, numero = 4) }

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals("no reemplaza el trabajo que está corriendo", pedidos, cola.reprogramadas.size)
        assertEquals(listOf("PTT-2", "PTT-3"), probados())
        assertEquals(listOf(T, T, T), estados(id))
        assertEquals(costo + 60.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)
    }

    @Test
    fun `si el trabajo ya termino, reintentar otro audio vuelve a la cola`() = runTest {
        val id = conDosAudiosRotos()
        conversaciones.reintentarAudio(id, numero = 3)
        conversaciones.procesar(id)
        val pedidos = cola.reprogramadas.size

        conversaciones.reintentarAudio(id, numero = 4)

        assertEquals(pedidos + 1, cola.reprogramadas.size)
    }

    @Test
    fun `si Android corta el trabajo, reintentar otro audio vuelve a la cola`() = runTest {
        val id = conDosAudiosRotos()
        conversaciones.reintentarAudio(id, numero = 3)
        nube.durante = { awaitCancellation() }
        val trabajo = launch { conversaciones.procesar(id) }
        runCurrent()
        trabajo.cancelAndJoin()
        val pedidos = cola.reprogramadas.size

        conversaciones.reintentarAudio(id, numero = 4)

        assertEquals(pedidos + 1, cola.reprogramadas.size)
        assertEquals(listOf(T, P, P), estados(id))
    }

    @Test
    fun `un audio rechazado en la nube se reintenta solo una vez, despues de los demas`() = runTest {
        nube.durante = { nube.falla = TipoFallo.RECHAZADO.takeIf { probados() == listOf("PTT-1") } }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(listOf("PTT-1", "PTT-2", "PTT-3", "PTT-1"), probados())
        assertEquals(listOf(T, T, T), estados(id))
        assertEquals(1, resumidor.pedidos.size)
    }

    @Test
    fun `un audio rechazado dos veces queda sin transcribir`() = runTest {
        fallan(TipoFallo.RECHAZADO, "PTT-1")
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        conversaciones.procesar(id)

        assertEquals(listOf("PTT-1", "PTT-2", "PTT-3", "PTT-1"), probados())
        assertEquals(listOf(F, T, T), estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `el segundo intento de un rechazado no se regala otra vez tras un corte de internet`() = runTest {
        nube.durante = {
            nube.falla = when (probados().last()) {
                "PTT-1" -> TipoFallo.RECHAZADO
                "PTT-2" -> TipoFallo.SIN_CONEXION.takeIf { nube.transcritas.size == 2 }
                else -> null
            }
        }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        conversaciones.procesar(id)

        assertEquals(2, probados().count { it == "PTT-1" })
        assertEquals(listOf(F, T, T), estados(id))
    }

    @Test
    fun `un audio sin archivo o muy grande no se reintenta`() = runTest {
        for (tipo in listOf(TipoFallo.AUDIO_MUY_GRANDE, TipoFallo.SIN_GRABACION)) {
            andaTodo()
            fallan(tipo, "PTT-1")
            val id = conversaciones.crearDe(chat, EN_LA_NUBE)
            conversaciones.procesar(id)
            assertEquals(listOf("PTT-1", "PTT-2", "PTT-3"), probados())
            assertEquals(listOf(F, T, T), estados(id))
        }
    }

    @Test
    fun `si al reintentar un audio falla el servicio, se ve el error y no se pierde nada`() = runTest {
        for (tipo in listOf(TipoFallo.CLAVE_INVALIDA, TipoFallo.SIN_PERMISO, TipoFallo.SIN_CREDITOS, TipoFallo.FALTA_CLAVE)) {
            val id = conDosAudiosRotos()
            val resumen = conversaciones.resumen(id).first()
            resumidor.pedidos.clear()
            nube.falla = tipo
            conversaciones.reintentarAudio(id, numero = 3)
            conversaciones.reintentarAudio(id, numero = 4)

            assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

            assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
            assertEquals(tipo, conversacion(id).error?.tipo)
            assertEquals(PasoProcesamiento.TRANSCRIBIR, conversacion(id).error?.paso)
            assertEquals(listOf(T, P, P), estados(id))
            assertEquals(resumen, conversaciones.resumen(id).first())
            // Hasta que el usuario haga algo, no se vuelve a pedir.
            nube.transcritas.clear()
            conversaciones.procesar(id)
            assertEquals(emptyList<String>(), probados())

            nube.falla = null
            val pedidos = cola.reprogramadas.size
            conversaciones.reintentarSiFaltabaLaClave(id, Configuracion(EstadoDeClave.GUARDADA, EstadoDeClave.GUARDADA, modeloListo = false))
            // Sin clave, sigue solo cuando la clave está. En los demás casos lo pide el usuario.
            assertEquals(if (tipo == TipoFallo.FALTA_CLAVE) pedidos + 1 else pedidos, cola.reprogramadas.size)
            if (tipo != TipoFallo.FALTA_CLAVE) conversaciones.reintentar(id)
            conversaciones.procesar(id)
            assertNull(conversacion(id).error)
            assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
            assertEquals(listOf(T, T, T), estados(id))
            assertTrue("el Resumen no se rehace solo", resumidor.pedidos.isEmpty())
        }
    }

    @Test
    fun `con ese error a la vista se puede rehacer el Resumen sin esos audios`() = runTest {
        val id = conDosAudiosRotos()
        nube.falla = TipoFallo.CLAVE_INVALIDA
        conversaciones.reintentarAudio(id, numero = 3)
        conversaciones.procesar(id)
        nube.transcritas.clear()

        assertNotNull(conversaciones.avisoDeRehacer(id))
        conversaciones.rehacerResumen(id)
        conversaciones.procesar(id)

        assertEquals(emptyList<String>(), probados())
        assertEquals(2, resumidor.pedidos.size)
        assertEquals(listOf(T, F, F), estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertNull(conversacion(id).error)
    }

    @Test
    fun `con ese error a la vista se pueden borrar los audios`() = runTest {
        val id = conDosAudiosRotos()
        nube.falla = TipoFallo.CLAVE_INVALIDA
        conversaciones.reintentarAudio(id, numero = 3)
        conversaciones.procesar(id)

        assertEquals(AvisoDeBorrarAudios(audios = 3, sinTranscribir = 2), conversaciones.avisoDeBorrarAudios(id).first())
        conversaciones.borrarLosAudios(id)

        assertEquals(listOf(T, F, F), estados(id))
        assertNull(conversacion(id).error)
        assertNull(conversaciones.avisoDeBorrarAudios(id).first())
    }

    @Test
    fun `si fallaron todos los audios se puede resumir solo los textos, y despues transcribir`() = runTest {
        for (pedir in listOf<suspend (Long) -> Unit>({ conversaciones.resumirSoloLosTextos(it) }, { conversaciones.rehacerResumen(it) })) {
            andaTodo()
            resumidor.pedidos.clear()
            nube.falla = TipoFallo.RECHAZADO
            val id = conversaciones.crearDe(chat, EN_LA_NUBE)
            conversaciones.procesar(id)
            assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
            assertTrue(resumidor.pedidos.isEmpty())
            nube.transcritas.clear()

            pedir(id)
            conversaciones.procesar(id)

            assertEquals(1, resumidor.pedidos.size)
            assertNotNull(conversaciones.resumen(id).first())
            assertEquals("no se prueba ningún audio sin permiso", emptyList<String>(), probados())
            assertEquals(EstadoReunion.SIN_TRANSCRIBIR, conversacion(id).estado)
            assertEquals(3, conversaciones.permisoDeAudios(id).first()!!.audios)
        }
    }

    @Test
    fun `al abrir la app, lo que tenia permiso y no termino vuelve a la cola sin duplicarse`() = runTest {
        val lista = conversaciones.crearDe(chat, EN_LA_NUBE).also { conversaciones.procesar(it) }
        val conError = conversaciones.crearDe(chat, EN_LA_NUBE).also { nube.falla = TipoFallo.CLAVE_INVALIDA; conversaciones.procesar(it) }
        val reintento = conDosAudiosRotos().also { conversaciones.reintentarAudio(it, numero = 3) }
        val reintentoConError = conDosAudiosRotos().also {
            conversaciones.reintentarAudio(it, numero = 3)
            nube.falla = TipoFallo.CLAVE_INVALIDA
            conversaciones.procesar(it)
        }
        val sinTranscribir = conversaciones.crearDe(chat)
        val espera = conversaciones.crearDe(chat, EN_LA_NUBE)
        modelo.listo = false
        val esperaElModelo = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        cola.programadas.clear()
        cola.reprogramadas.clear()
        cola.sinInternet.clear()

        conversaciones.recuperarInterrumpidas()

        assertEquals(listOf(reintento, espera, esperaElModelo), cola.programadas)
        assertEquals("no reemplaza un trabajo que ya esté en la cola", emptyList<Long>(), cola.reprogramadas)
        assertEquals(listOf(esperaElModelo), cola.sinInternet)
        assertTrue(listOf(lista, conError, reintentoConError, sinTranscribir).none { it in cola.programadas })
    }

    @Test
    fun `pasar a la nube guarda la forma, el estado y los audios en una sola escritura`() = runTest {
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.procesar(id)
        val antes = repositorio.escrituras

        conversaciones.transcribirEnLaNube(id)

        assertEquals(antes + 1, repositorio.escrituras)
        assertEquals(EN_LA_NUBE, conversacion(id).forma)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(listOf(P, P, P), estados(id))
    }

    /** Una Conversación del teléfono, Lista, con un audio que se pidió reintentar cuando el Modelo ya no estaba. */
    private suspend fun reintentoSinModelo(): Long {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { telefono.transcritas.last().endsWith("PTT-2.opus") } }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        repeat(2) { conversaciones.procesar(id) }
        assertEquals(listOf(T, F, T), estados(id))
        modelo.listo = false
        conversaciones.reintentarAudio(id, numero = 3)
        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        return id
    }

    @Test
    fun `un reintento que espera el Modelo sigue al bajar, o muestra el error si la descarga falla`() = runTest {
        val id = reintentoSinModelo()
        val pedidos = cola.reprogramadas.size
        conversaciones.alCambiarLaDescarga(EstadoDeLaDescarga.Fallida("sin espacio"))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(TipoFallo.FALLO_LA_DESCARGA, conversacion(id).error?.tipo)

        conversaciones.reintentar(id)
        modelo.listo = true
        conversaciones.alCambiarLaDescarga(EstadoDeLaDescarga.Inactiva)

        assertNull(conversacion(id).error)
        assertEquals(pedidos + 2, cola.reprogramadas.size)
    }

    @Test
    fun `al borrar el Modelo, un reintento que lo esperaba no lo vuelve a bajar`() = runTest {
        val id = reintentoSinModelo()

        conversaciones.devolverLasDelModelo()

        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(listOf(T, F, T), estados(id))
        cola.programadas.clear()
        conversaciones.recuperarInterrumpidas()
        assertEquals(emptyList<Long>(), cola.programadas)
    }

    @Test
    fun `si fallaron todos y no hay textos, no se ofrece resumir y pedirlo no hace nada`() = runTest {
        nube.falla = TipoFallo.RECHAZADO
        val id = conversaciones.crearDe(soloAudios, EN_LA_NUBE)
        conversaciones.procesar(id)

        assertNull(conversaciones.avisoDeRehacer(id))
        conversaciones.resumirSoloLosTextos(id)

        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
    }
}
