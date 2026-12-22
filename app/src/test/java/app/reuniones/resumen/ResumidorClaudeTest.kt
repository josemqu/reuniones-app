package app.reuniones.resumen

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Punto
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import java.io.File
import java.time.Duration
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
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
import org.junit.Test

/** Test de contrato: el Resumidor contra un servidor falso con la respuesta real de Claude. */
class ResumidorClaudeTest {

    private val servidor = MockWebServer()
    private var clave: String? = "clave-de-prueba"
    private val transcripcion = "[0:00:00] Hablante 1: Bueno, arranquemos.\n[0:00:06] Hablante 2: Dale."

    private fun resumidor() = ResumidorClaude(
        clave = { clave },
        urlBase = servidor.url("/").toString(),
    )

    @Before
    fun preparar() {
        servidor.start()
    }

    @After
    fun cerrar() {
        runCatching { servidor.shutdown() }
    }

    @Test
    fun mandaLaTranscripcionConElPromptYElEsquemaDelScriptDePrueba() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        resumidor().resumir(transcripcion)

        val pedido = servidor.takeRequest()
        assertEquals("POST", pedido.method)
        assertEquals("/v1/messages", pedido.path)
        assertEquals("clave-de-prueba", pedido.getHeader("x-api-key"))
        assertEquals("2026-10-21", pedido.getHeader("anthropic-version"))
        val cuerpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("claude-sonnet-5-5", cuerpo["model"]!!.jsonPrimitive.content)
        assertEquals(8000, cuerpo["max_tokens"]!!.jsonPrimitive.int)
        val mensaje = cuerpo["messages"]!!.jsonArray.single().jsonObject
        assertEquals("user", mensaje["role"]!!.jsonPrimitive.content)
        val prompt = scriptDePrueba("resumen-prompt.md").replace("{{TRANSCRIPCION}}", transcripcion)
        assertEquals(prompt, mensaje["content"]!!.jsonPrimitive.content)
        val formato = cuerpo["output_config"]!!.jsonObject["format"]!!.jsonObject
        assertEquals("json_schema", formato["type"]!!.jsonPrimitive.content)
        assertEquals(Json.parseToJsonElement(scriptDePrueba("resumen-schema.json")), formato["schema"])
    }

    @Test
    fun leeElResumenDeLaRespuestaReal() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        val resumen = resumidor().resumir(transcripcion).resumen

        assertEquals(
            Resumen(
                titulo = "Organización de la feria de libros",
                temas = listOf(
                    "Fecha y lugar de la feria de libros del club",
                    "Cantidad de mesas necesarias y cómo conseguirlas",
                    "Difusión de la feria con carteles",
                    "Si se cobra entrada o es gratis",
                ),
                decisiones = listOf(Punto("La feria se hará el sábado 14 en el salón grande.", Mencion(Duration.ofSeconds(6)))),
                tareas = listOf(
                    Tarea("Confirmar la reserva del salón grande para el sábado 14", "Hablante 2", "el viernes", mencion = Mencion(Duration.ofSeconds(65))),
                    Tarea("Pedir unas 20 mesas a la escuela", "Hablante 1", "esta semana", mencion = Mencion(Duration.ZERO)),
                    Tarea("Armar los carteles para difundir la feria", "Hablante 3", null),
                ),
                pendientes = listOf(
                    Punto("¿Se cobra entrada o es gratis? Hay que hablarlo con la comisión y retomarlo en la próxima reunión."),
                ),
            ),
            resumen,
        )
    }

    @Test
    fun leeLosTokensDeEntradaYSalidaDelCampoUsage() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))

        val resumida = resumidor().resumir(transcripcion)

        assertEquals(1601L, resumida.tokensEntrada)
        assertEquals(327L, resumida.tokensSalida)
    }

    @Test
    fun siLaRespuestaNoTraeUsageLosTokensQuedanSinDatos() = runTest {
        val sinUso = Json.parseToJsonElement(recurso("respuesta.json")).jsonObject - "usage"
        servidor.enqueue(MockResponse().setBody(JsonObject(sinUso).toString()))

        val resumida = resumidor().resumir(transcripcion)

        assertNull(resumida.tokensEntrada)
        assertNull(resumida.tokensSalida)
    }

    @Test
    fun unaRespuestaCortadaPorLargoInformaElUsoQueSeCobro() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json").replace("\"end_turn\"", "\"max_tokens\"")))

        assertEquals(Costo(tokensEntrada = 1601, tokensSalida = 327), fallo().costo)
    }

    @Test
    fun unaClaveInvalidaEsUnFalloQueNoSeReintenta() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(401)
                .setBody("""{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""),
        )

        val fallo = fallo()

        assertEquals(TipoFallo.CLAVE_INVALIDA, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun elLimiteDeUsoSeReintenta() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(429)
                .setBody("""{"type":"error","error":{"type":"rate_limit_error","message":"rate limited"}}"""),
        )

        assertEquals(TipoFallo.LIMITE_DE_USO, fallo().tipo)
    }

    @Test
    fun unServidorSobrecargadoSeReintenta() = runTest {
        servidor.enqueue(
            MockResponse().setResponseCode(529)
                .setBody("""{"type":"error","error":{"type":"overloaded_error","message":"Overloaded"}}"""),
        )

        val fallo = fallo()

        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
    }

    @Test
    fun sinConexionSeReintenta() = runTest {
        servidor.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertEquals(TipoFallo.SIN_CONEXION, fallo().tipo)
    }

    @Test
    fun siSeCortaAMitadDeLaRespuestaSeReintentaSinMostrarLaClave() = runTest {
        servidor.enqueue(
            MockResponse().setBody(recurso("respuesta.json")).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY),
        )

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CONEXION, fallo.tipo)
        assertFalse(fallo.stackTraceToString().contains("clave-de-prueba"))
    }

    @Test
    fun unaRespuestaCortadaPorLargoSeReintenta() = runTest {
        val cortada = recurso("respuesta.json").replace("\"end_turn\"", "\"max_tokens\"")
        servidor.enqueue(MockResponse().setBody(cortada))

        val fallo = fallo()

        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
    }

    @Test
    fun sinClaveNoMandaNada() = runTest {
        clave = " "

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
    fun sinSaldoEnAnthropicEsSinCreditos() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(402).setBody(
            """{"type":"error","error":{"type":"billing_error","message":"Your credit balance is too low."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CREDITOS, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun unBadRequestConCreditBalanceEsSinCreditos() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(400).setBody(
            """{"type":"error","error":{"type":"invalid_request_error","message":"Your credit balance is too low to access the Anthropic API."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.SIN_CREDITOS, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
    }

    @Test
    fun unLimiteDeGastoAplicadoEsSinCreditosAunqueSeaUn429() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(429).setBody(
            """{"type":"error","error":{"type":"enforced_spend_limit_reached","message":"Spend limit reached."}}""",
        ))

        assertEquals(TipoFallo.SIN_CREDITOS, fallo().tipo)
    }

    @Test
    fun unLimiteDeUsoComunSigueSiendoReintentable() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(429).setBody(
            """{"type":"error","error":{"type":"rate_limit_error","message":"Too many requests."}}""",
        ))

        assertEquals(TipoFallo.LIMITE_DE_USO, fallo().tipo)
    }

    @Test
    fun unaClaveSinPermisoEnAnthropicEsSinPermiso() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403).setBody(
            """{"type":"error","error":{"type":"permission_error","message":"Your API key does not have permission to use the specified resource."}}""",
        ))

        assertEquals(TipoFallo.SIN_PERMISO, fallo().tipo)
    }

    @Test
    fun elLimiteDeGastoDeAnthropicMuestraElMensajeDelServicio() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(400).setBody(
            """{"type":"error","error":{"type":"invalid_request_error","message":"Workspace spend limit reached."}}""",
        ))

        val fallo = fallo()

        assertEquals(TipoFallo.RECHAZADO, fallo.tipo)
        assertEquals("Workspace spend limit reached.", fallo.detalle)
    }

    private suspend fun fallo(): FalloDeServicio {
        try {
            resumidor().resumir(transcripcion)
        } catch (e: FalloDeServicio) {
            return e
        }
        fail("Se esperaba un FalloDeServicio")
        error("inalcanzable")
    }

    private fun recurso(nombre: String): String =
        checkNotNull(javaClass.getResource("/anthropic/$nombre")) { "Falta el recurso $nombre" }.readText()

    /** El prompt y el esquema fijados en script-prueba/: la app tiene que mandar exactamente eso. */
    private fun scriptDePrueba(nombre: String): String = File("../script-prueba/$nombre").readText()

    @Test
    fun sinHablantesMandaElPromptSinHablantes() = runTest {
        servidor.enqueue(MockResponse().setBody(recurso("respuesta.json")))
        val sinHablantes = "[0:00:00] Bueno, arranquemos.\n[0:00:06] Dale."

        resumidor().resumir(sinHablantes, conHablantes = false)

        val cuerpo = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject
        val contenido = cuerpo["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content
        val esperado = File("src/main/resources/resumen/prompt-sin-hablantes.md").readText().replace("{{TRANSCRIPCION}}", sinHablantes)
        assertEquals(esperado, contenido)
        // No es el prompt con Hablantes: ese pide citar Hablantes que esta Transcripción no tiene.
        assertFalse(contenido == File("src/main/resources/resumen/prompt.md").readText().replace("{{TRANSCRIPCION}}", sinHablantes))
    }
}
