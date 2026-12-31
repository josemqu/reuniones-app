package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModeloFalso
import app.reuniones.reuniones.ColaFalsa
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.FormaDeTranscripcion.EN_EL_TELEFONO
import app.reuniones.reuniones.FormaDeTranscripcion.EN_LA_NUBE
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.RelojFalso
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.TranscriptorEnElTelefonoFalso
import app.reuniones.reuniones.TranscriptorFalso
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un audio que falla no frena el Resumen; una falla que afecta a todos, sí. Por la interfaz pública de [Conversaciones]. */
class FallaDeUnAudioTest {
    private class DescargadorQuieto : DescargadorDelModelo {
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
        transcriptor = nube, transcriptorEnElTelefono = telefono, almacenDelModelo = modelo, descargador = DescargadorQuieto(),
        almacenDeForma = AlmacenDeFormaEnMemoria(),
    )

    /** Tres audios que llegan y uno que no. */
    private val chat = ChatInventado(
        """
        30/12/2026, 09:00 - Ana Inventada: Hola equipo
        30/12/2026, 09:01 - Beto Inventado: PTT-1.opus (archivo adjunto)
        30/12/2026, 09:02 - Ana Inventada: PTT-2.opus (archivo adjunto)
        30/12/2026, 09:03 - Beto Inventado: PTT-3.opus (archivo adjunto)
        30/12/2026, 09:04 - Beto Inventado: PTT-4.opus (archivo adjunto)
        """.trimIndent(),
        listOf("PTT-1.opus", "PTT-2.opus", "PTT-3.opus"),
    )

    private suspend fun conversacion(id: Long) = conversaciones.conversacion(id).first()!!
    private suspend fun estados(id: Long) = conversaciones.mensajes(id).first().mapNotNull { it.audio }.map { it.estado }
    private suspend fun textos(id: Long) = conversaciones.mensajes(id).first().map { it.textoVisible() }
    private fun archivosDe(rutas: List<String>) = rutas.map { it.substringAfterLast('/') }

    /** El segundo audio (PTT-2) es el que se rompe. */
    private fun seRompeElSegundo(tipo: TipoFallo = TipoFallo.RECHAZADO) {
        nube.durante = { nube.falla = tipo.takeIf { archivosDe(nube.transcritas).last() == "PTT-2.opus" } }
    }

    private val sinFalla = listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.FALLO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO)

    @Test
    fun `un audio roto queda sin transcribir y el Resumen se hace igual`() = runTest {
        seRompeElSegundo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(sinFalla, estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertNotNull(conversaciones.resumen(id).first())
        assertEquals(listOf("Hola equipo", "[audio]", "[audio sin transcribir]", "[audio]", "[audio que no llegó]"), textos(id))
        assertTrue(resumidor.pedidos.single().first.contains("[3] 30/12/2026 09:02 · Autor 1 (Ana Inventada): [audio sin transcribir]"))
        assertTrue(resumidor.pedidos.single().first.contains("[5] 30/12/2026 09:04 · Autor 2 (Beto Inventado): [audio que no llegó]"))
    }

    @Test
    fun `una falla del telefono se reintenta sola y, si se repite, el audio queda sin transcribir`() = runTest {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { archivosDe(telefono.transcritas).last() == "PTT-1.opus" } }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(EstadoDeAudio.PENDIENTE, estados(id).first())

        // El segundo intento falla igual: ese audio se da por perdido y los otros siguen.
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))
        assertEquals(listOf(EstadoDeAudio.FALLO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(1, resumidor.pedidos.size)
    }

    @Test
    fun `una falla del telefono que pasa en el segundo intento no deja nada sin transcribir`() = runTest {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { telefono.transcritas.size == 1 } }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        conversaciones.procesar(id)

        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
    }

    @Test
    fun `si fallan todos los audios frena, muestra el error y Reintentar los prueba otra vez`() = runTest {
        nube.falla = TipoFallo.RECHAZADO
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
        assertEquals(PasoProcesamiento.TRANSCRIBIR, conversacion(id).error!!.paso)
        assertEquals(TipoFallo.RECHAZADO, conversacion(id).error!!.tipo)
        assertTrue(resumidor.pedidos.isEmpty())
        assertNull(conversaciones.resumen(id).first())

        nube.falla = null
        conversaciones.reintentar(id)
        conversaciones.procesar(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
        assertEquals(1, resumidor.pedidos.size)
    }

    @Test
    fun `sin internet espera y sigue por el audio que faltaba`() = runTest {
        nube.durante = { nube.falla = TipoFallo.SIN_CONEXION.takeIf { archivosDe(nube.transcritas).last() == "PTT-2.opus" && nube.transcritas.size == 2 } }
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)

        assertEquals(ResultadoProcesamiento.REINTENTAR_MAS_TARDE, conversaciones.procesar(id))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        assertEquals(0, conversacion(id).fallosSeguidos)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.PENDIENTE, EstadoDeAudio.PENDIENTE, EstadoDeAudio.NO_LLEGO), estados(id))

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))
        // El primer audio no se vuelve a transcribir.
        assertEquals(listOf("PTT-1.opus", "PTT-2.opus", "PTT-2.opus", "PTT-3.opus"), archivosDe(nube.transcritas))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `sin Saldo o con una clave mala frena con el error, y al seguir empieza por el audio que faltaba`() = runTest {
        for (tipo in listOf(TipoFallo.SIN_CREDITOS, TipoFallo.CLAVE_INVALIDA)) {
            nube.transcritas.clear()
            nube.durante = { nube.falla = tipo.takeIf { archivosDe(nube.transcritas).last() == "PTT-2.opus" } }
            val id = conversaciones.crearDe(chat, EN_LA_NUBE)

            conversaciones.procesar(id)

            assertEquals(EstadoReunion.CON_ERROR, conversacion(id).estado)
            assertEquals(tipo, conversacion(id).error!!.tipo)
            assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.PENDIENTE, EstadoDeAudio.PENDIENTE, EstadoDeAudio.NO_LLEGO), estados(id))
            assertTrue(resumidor.pedidos.isEmpty())

            nube.durante = {}
            nube.falla = null
            nube.transcritas.clear()
            conversaciones.reintentar(id)
            conversaciones.procesar(id)
            assertEquals(listOf("PTT-2.opus", "PTT-3.opus"), archivosDe(nube.transcritas))
            assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
            resumidor.pedidos.clear()
        }
    }

    @Test
    fun `Reintentar un audio lo prueba solo a el, sin recobrar los demas ni rehacer el Resumen`() = runTest {
        seRompeElSegundo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        val costoAntes = conversaciones.costo(id).first()!!.segundosAudio
        assertFalse(conversaciones.ofrecerRehacer(id).first())
        nube.transcritas.clear()
        nube.durante = {}
        nube.falla = null

        conversaciones.reintentarAudio(id, numero = 3)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.PENDIENTE, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
        assertTrue(id in cola.reprogramadas)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)

        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(listOf("PTT-2.opus"), archivosDe(nube.transcritas))
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        // El Resumen no se rehizo solo: se ofrece.
        assertEquals(1, resumidor.pedidos.size)
        assertTrue(conversaciones.ofrecerRehacer(id).first())
        // Solo se cobró el audio nuevo.
        assertEquals(costoAntes!! + 30.0, conversaciones.costo(id).first()!!.segundosAudio!!, 0.0)

        conversaciones.rehacerResumen(id)
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
        conversaciones.procesar(id)
        assertEquals(2, resumidor.pedidos.size)
        assertTrue(resumidor.pedidos.last().first.contains("(audio)"))
        assertFalse(conversaciones.ofrecerRehacer(id).first())
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
    }

    @Test
    fun `mientras se reintenta un audio no se puede rehacer ni pasar a la nube, y el audio no se pierde`() = runTest {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { archivosDe(telefono.transcritas).last() == "PTT-2.opus" } }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.procesar(id)
        conversaciones.procesar(id)
        telefono.durante = {}
        telefono.falla = null
        conversaciones.reintentarAudio(id, numero = 3)

        assertNull(conversaciones.avisoDeRehacer(id))
        assertNull(conversaciones.avisoDeTranscribirEnLaNube(id))
        conversaciones.rehacerResumen(id)
        conversaciones.transcribirEnLaNube(id)
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertEquals(EN_EL_TELEFONO, conversacion(id).forma)

        conversaciones.procesar(id)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
        assertNotNull(conversaciones.avisoDeRehacer(id))
    }

    @Test
    fun `mientras se rehace el Resumen no se reintenta un audio`() = runTest {
        seRompeElSegundo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        conversaciones.rehacerResumen(id)

        conversaciones.reintentarAudio(id, numero = 3)

        assertEquals(sinFalla, estados(id))
        assertEquals(EstadoReunion.ESPERANDO_PROCESAMIENTO, conversacion(id).estado)
    }

    @Test
    fun `Reintentar un audio usa la forma de la Conversacion`() = runTest {
        telefono.durante = { telefono.falla = TipoFallo.FALLO_EN_EL_TELEFONO.takeIf { archivosDe(telefono.transcritas).last() == "PTT-2.opus" } }
        val id = conversaciones.crearDe(chat, EN_EL_TELEFONO)
        conversaciones.procesar(id)
        conversaciones.procesar(id)
        assertEquals(sinFalla, estados(id))
        telefono.transcritas.clear()
        telefono.durante = {}
        telefono.falla = null

        conversaciones.reintentarAudio(id, numero = 3)
        conversaciones.procesar(id)

        assertEquals(listOf("PTT-2.opus"), archivosDe(telefono.transcritas))
        assertEquals(emptyList<String>(), nube.transcritas)
        assertEquals(EN_EL_TELEFONO, conversacion(id).forma)
    }

    @Test
    fun `si el audio sigue fallando al reintentar, queda como estaba y la Conversacion sigue Lista con su Resumen`() = runTest {
        seRompeElSegundo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)

        conversaciones.reintentarAudio(id, numero = 3)
        assertEquals(ResultadoProcesamiento.TERMINADO, conversaciones.procesar(id))

        assertEquals(sinFalla, estados(id))
        assertEquals(EstadoReunion.LISTA, conversacion(id).estado)
        assertNotNull(conversaciones.resumen(id).first())
        assertFalse(conversaciones.ofrecerRehacer(id).first())
    }

    @Test
    fun `si Reintentar falla dice por que, y volver a probar borra ese motivo`() = runTest {
        seRompeElSegundo()
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        assertTrue(conversaciones.fallasAlReintentar(id).first().isEmpty())
        nube.durante = {}
        nube.falla = TipoFallo.SIN_CREDITOS

        conversaciones.reintentarAudio(id, numero = 3)
        conversaciones.procesar(id)
        assertEquals(mapOf(3 to TipoFallo.SIN_CREDITOS), conversaciones.fallasAlReintentar(id).first().mapValues { it.value.tipo })

        nube.falla = null
        conversaciones.reintentarAudio(id, numero = 3)
        assertTrue(conversaciones.fallasAlReintentar(id).first().isEmpty())
    }

    @Test
    fun `Reintentar solo vale para un audio que fallo`() = runTest {
        val id = conversaciones.crearDe(chat, EN_LA_NUBE)
        conversaciones.procesar(id)
        val antes = cola.reprogramadas.size

        conversaciones.reintentarAudio(id, numero = 2) // transcrito
        conversaciones.reintentarAudio(id, numero = 5) // no llegó
        conversaciones.reintentarAudio(id, numero = 1) // texto

        assertEquals(antes, cola.reprogramadas.size)
        assertEquals(listOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.TRANSCRITO, EstadoDeAudio.NO_LLEGO), estados(id))
    }
}
