package app.reuniones.transcripcion

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.textoTranscripcion
import java.io.File
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Test de contrato: el Transcriptor contra un servidor falso con la respuesta real de Scribe v3. */
class TranscriptorElevenLabsTest {

    @get:Rule val carpeta = TemporaryFolder()

    private val servidor = MockWebServer()
    private lateinit var grabacion: File
    private var clave: String? = "clave-de-prueba"

    private fun transcriptor() = TranscriptorElevenLabs(
        clave = { clave },
        urlBase = servidor.url("/").toString(),
    )

    @Before
    fun preparar() {
        servidor.start()
        grabacion = carpeta.newFile("grabacion.m4a").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
    }

    @After
    fun cerrar() {
        runCatching { servidor.shutdown() }
    }

    @Test
    fun avisaCuantoSubioDelAudioHastaTerminar() = runTest {
        grabacion.writeBytes(ByteArray(200_000) { it.toByte() })
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))
        val avisos = mutableListOf<Float>()

        transcriptor().transcribir(grabacion.path) { avisos += it }

        assertTrue("avisó varias veces: $avisos", avisos.size > 2)
        assertEquals(avisos.sorted(), avisos)
        assertEquals(1f, avisos.last(), 0f)
    }

    @Test
    fun mandaLaGrabacionConSeparacionDeHablantesYEnEspanol() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        transcriptor().transcribir(grabacion.path)

        val pedido = servidor.takeRequest()
        assertEquals("POST", pedido.method)
        assertEquals("/v1/speech-to-text", pedido.path)
        assertEquals("clave-de-prueba", pedido.getHeader("xi-api-key"))
        assertTrue(pedido.getHeader("Content-Type")!!.startsWith("multipart/form-data"))
        val cuerpo = pedido.body.readUtf8()
        assertTrue(cuerpo.contiene("model_id", "scribe_v3"))
        assertTrue(cuerpo.contiene("language_code", "spa"))
        assertTrue(cuerpo.contiene("diarize", "true"))
        assertTrue(cuerpo.contiene("tag_audio_events", "false"))
        assertTrue(cuerpo.contiene("timestamps_granularity", "word"))
        assertTrue(cuerpo.contains("name=\"file\"; filename=\"grabacion.m4a\""))
    }

    @Test
    fun unAudioDeUnaSolaVozSeMandaSinSepararHablantes() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"text":"Hola equipo","words":[{"text":"Hola","start":0.1,"end":0.4,"type":"word","speaker_id":null},{"text":" ","start":0.4,"end":0.5,"type":"spacing"},{"text":"equipo","start":0.5,"end":0.9,"type":"word"}]}"""))

        val transcrita = transcriptor().transcribir(grabacion.path, conHablantes = false)

        assertTrue(servidor.takeRequest().body.readUtf8().contiene("diarize", "false"))
        assertEquals(listOf("Hola equipo"), transcrita.segmentos.map { it.texto })
    }

    @Test
    fun separaLaRespuestaRealPorHablante() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        val segmentos = transcriptor().transcribir(grabacion.path).segmentos

        // transcripcion.txt es lo que armó el script de prueba con la misma respuesta.
        assertEquals(recurso("transcripcion.txt").trim(), textoTranscripcion(segmentos))
        assertEquals(setOf(1, 2, 3), segmentos.map { it.hablante }.toSet())
    }

    @Test
    fun unaGrabacionSinPalabrasDaUnaTranscripcionVacia() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"language_code":"spa","text":"","words":[]}"""))

        assertTrue(transcriptor().transcribir(grabacion.path).segmentos.isEmpty())
    }

    @Test
    fun informaLosSegundosDeAudioQueSeMandaron() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        assertEquals(47.421375, transcriptor().transcribir(grabacion.path).segundosAudio!!, 0.0)
    }

    @Test
    fun siLaRespuestaNoTraeLaDuracionUsaElFinDeLaUltimaPalabra() = runTest {
        servidor.enqueue(
            MockResponse().setBody(
                """{"text":"Hola","words":[{"text":"Hola","start":0.5,"end":12.25,"type":"word","speaker_id":"speaker_0"}]}""",
            ),
        )

        assertEquals(12.25, transcriptor().transcribir(grabacion.path).segundosAudio!!, 0.0)
    }

    @Test
    fun siLaRespuestaNoTraeDuracionNiPalabrasElUsoQuedaSinDatos() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"language_code":"spa","text":"","words":[]}"""))

        assertNull(transcriptor().transcribir(grabacion.path).segundosAudio)
    }

    @Test
    fun unaClaveInvalidaEsUnFalloQueNoSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":{"status":"invalid_api_key"}}"""))

        val fallo = fallo()

        assertEquals(TipoFallo.CLAVE_INVALIDA, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun elLimiteDeUsoSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(429).setBody("""{"detail":{"status":"quota_exceeded"}}"""))

        val fallo = fallo()

        assertEquals(TipoFallo.LIMITE_DE_USO, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
    }

    @Test
    fun unErrorDelServidorSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(503))

        val fallo = fallo()

        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
    }

    @Test
    fun sinConexionSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CONEXION, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
    }

    @Test
    fun siSeCortaAMitadDeLaSubidaSeReintentaSinMostrarLaClave() = runTest {
        grabacion.writeBytes(ByteArray(2 * 1024 * 1024))
        servidor.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_DURING_REQUEST_BODY))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CONEXION, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
        assertFalse(fallo.stackTraceToString().contains("clave-de-prueba"))
    }

    @Test
    fun siSeCortaAMitadDeLaRespuestaSeReintenta() = runTest {
        servidor.enqueue(
            MockResponse().setBody(recurso("respuesta.json")).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
        )

        assertEquals(TipoFallo.SIN_CONEXION, fallo().tipo)
    }

    @Test
    fun sinClaveNoMandaNada() = runTest {
        clave = null

        val fallo = fallo()

        assertEquals(TipoFallo.FALTA_CLAVE, fallo.tipo)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun laClaveNoApareceEnElMensajeDeError() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody("clave-de-prueba no sirve"))

        assertFalse(fallo().message.orEmpty().contains("clave-de-prueba"))
    }

    @Test
    fun lasReglasDeCreditoDeAnthropicNoAplicanAElevenLabs() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(429).setBody(
            """{"detail":{"status":"enforced_spend_limit_reached","message":"Spend limit reached."}}""",
        ))
        servidor.enqueue(MockResponse().setResponseCode(400).setBody(
            """{"detail":{"status":"bad_request","message":"Your credit balance is too low."}}""",
        ))

        assertEquals(TipoFallo.LIMITE_DE_USO, fallo().tipo)
        assertEquals(TipoFallo.RECHAZADO, fallo().tipo)
    }

    @Test
    fun sinCreditosEsUnFalloPropioQueNoSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"detail":{"status":"quota_exceeded","message":"This request exceeds your quota of 10000."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CREDITOS, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun unaClaveSinPermisoParaSpeechToTextEsUnFalloPropio() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"detail":{"status":"missing_permissions","message":"The API key you used is missing the permission speech_to_text."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_PERMISO, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun otroMotivoDe401MuestraElMensajeDelServicio() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"detail":{"status":"detected_unusual_activity","message":"Free Tier usage disabled."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.RECHAZADO, fallo.tipo)
        assertEquals("Free Tier usage disabled.", fallo.detalle)
    }

    private suspend fun fallo(): FalloDeServicio {
        try {
            transcriptor().transcribir(grabacion.path)
        } catch (e: FalloDeServicio) {
            return e
        }
        fail("Se esperaba un FalloDeServicio")
        error("inalcanzable")
    }

    private fun String.contiene(campo: String, valor: String) =
        Regex("name=\"$campo\"\\r\\n(?:[^\\r\\n]+\\r\\n)*\\r\\n$valor\\r\\n").containsMatchIn(this)

    private fun recurso(nombre: String): String =
        checkNotNull(javaClass.getResource("/elevenlabs/$nombre")) { "Falta el recurso $nombre" }.readText()
}
