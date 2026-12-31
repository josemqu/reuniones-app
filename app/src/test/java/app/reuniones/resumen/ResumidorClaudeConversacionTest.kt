package app.reuniones.resumen

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Punto
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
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

/** Test de contrato: el pedido de una Conversación a Claude, contra un servidor falso que contesta en chorro (SSE). */
class ResumidorClaudeConversacionTest {

    private val servidor = MockWebServer()
    private val mensajes = "[1] 30/12/2026 09:06 · Autor 1 (Ana Inventada): Salimos el sábado\n[2] 30/12/2026 09:07 · Autor 2 (Beto Inventado): Dale"
    private val dias = "miércoles 30/12/2026"

    private fun resumidor(cliente: OkHttpClient = OkHttpClient()) = ResumidorClaude(
        clave = { "clave-de-prueba" },
        urlBase = servidor.url("/").toString(),
        cliente = cliente,
    )

    @Before
    fun preparar() {
        servidor.start()
    }

    @After
    fun cerrar() {
        runCatching { servidor.shutdown() }
    }

    /** Un chorro como el de la API: arranca con el uso de entrada, escribe el texto de a pedazos y cierra con el motivo y la salida. */
    private fun chorro(
        texto: String = RESUMEN,
        parada: String = "end_turn",
        entrada: Int = 1234,
        salida: Int = 321,
        pedazos: Int = 3,
    ): String {
        val partes = texto.chunked((texto.length / pedazos).coerceAtLeast(1))
        return buildString {
            fun evento(nombre: String, json: String) = append("event: $nombre\ndata: $json\n\n")
            evento("message_start", """{"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","content":[],"model":"claude-sonnet-5-5","stop_reason":null,"usage":{"input_tokens":$entrada,"output_tokens":1}}}""")
            evento("content_block_start", """{"type":"content_block_start","index":0,"content_block":{"type":"text","text":""}}""")
            evento("ping", """{"type":"ping"}""")
            partes.forEach { evento("content_block_delta", """{"type":"content_block_delta","index":0,"delta":{"type":"text_delta","text":${JsonPrimitive(it)}}}""") }
            evento("content_block_stop", """{"type":"content_block_stop","index":0}""")
            evento("message_delta", """{"type":"message_delta","delta":{"stop_reason":"$parada","stop_sequence":null},"usage":{"output_tokens":$salida}}""")
            evento("message_stop", """{"type":"message_stop"}""")
        }
    }

    private fun respuesta(cuerpo: String) = MockResponse().setHeader("Content-Type", "text/event-stream").setBody(cuerpo)

    @Test
    fun `manda los mensajes y los dias con el prompt de chat, hasta 32 mil tokens y en chorro`() = runTest {
        servidor.enqueue(respuesta(chorro()))

        resumidor().resumirConversacion(mensajes, dias)

        val pedido = servidor.takeRequest()
        assertEquals("POST", pedido.method)
        assertEquals("/v1/messages", pedido.path)
        assertEquals("clave-de-prueba", pedido.getHeader("x-api-key"))
        assertEquals("2026-10-21", pedido.getHeader("anthropic-version"))
        val cuerpo = Json.parseToJsonElement(pedido.body.readUtf8()).jsonObject
        assertEquals("claude-sonnet-5-5", cuerpo["model"]!!.jsonPrimitive.content)
        assertEquals(32_000, cuerpo["max_tokens"]!!.jsonPrimitive.int)
        assertEquals("true", cuerpo["stream"]!!.jsonPrimitive.content)
        val prompt = cuerpo["messages"]!!.jsonArray.single().jsonObject["content"]!!.jsonPrimitive.content
        assertTrue(prompt.contains(mensajes))
        assertTrue(prompt.contains(dias))
        assertFalse(prompt.contains("{{"))
        // Instrucciones propias de un chat, con la Mención numérica y el «Autor N».
        assertTrue(prompt.contains("chat de WhatsApp") || prompt.contains("chats de WhatsApp"))
        assertTrue(prompt.contains("Autor 2"))
        assertTrue(prompt.contains("mañana (31/12)"))
    }

    @Test
    fun `el esquema pide la Mencion como numero y no pide titulo`() = runTest {
        servidor.enqueue(respuesta(chorro()))

        resumidor().resumirConversacion(mensajes, dias)

        val esquema = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject["output_config"]!!
            .jsonObject["format"]!!.jsonObject["schema"]!!.jsonObject
        val propiedades = esquema["properties"]!!.jsonObject
        assertEquals(setOf("temas", "decisiones", "tareas", "pendientes"), propiedades.keys)
        for (parte in listOf("decisiones", "tareas", "pendientes")) {
            val mencion = propiedades[parte]!!.jsonObject["items"]!!.jsonObject["properties"]!!.jsonObject["mencion"]!!.jsonObject
            assertEquals(JsonArray(listOf(JsonPrimitive("integer"), JsonPrimitive("null"))), mencion["type"])
        }
    }

    @Test
    fun `arma el Resumen con las Menciones como numeros de mensaje y sin titulo`() = runTest {
        servidor.enqueue(respuesta(chorro()))

        val resumida = resumidor().resumirConversacion(mensajes, dias)

        assertEquals("", resumida.resumen.titulo)
        assertEquals(listOf("Salida del sábado"), resumida.resumen.temas)
        assertEquals(listOf(Punto("Salen a las 10", Mencion.deMensaje(2))), resumida.resumen.decisiones)
        assertEquals(listOf(Tarea("Llevar las sillas", "Autor 1", "mañana (31/12)", mencion = Mencion.deMensaje(12))), resumida.resumen.tareas)
        assertEquals(listOf(Punto("¿Quién maneja?", null)), resumida.resumen.pendientes)
        assertEquals(12, resumida.resumen.tareas.single().mencion!!.numeroDeMensaje)
    }

    @Test
    fun `lee los tokens del uso, la entrada al empezar y la salida al terminar`() = runTest {
        servidor.enqueue(respuesta(chorro(entrada = 50_000, salida = 4_200)))

        val resumida = resumidor().resumirConversacion(mensajes, dias)

        assertEquals(50_000L, resumida.tokensEntrada)
        assertEquals(4_200L, resumida.tokensSalida)
    }

    @Test
    fun `si Claude corta por largo lanza un fallo que no se reintenta y conserva lo que se cobro`() = runTest {
        servidor.enqueue(respuesta(chorro(texto = RESUMEN.take(40), parada = "max_tokens", entrada = 80_000, salida = 32_000)))

        val fallo = fallo()

        assertEquals(TipoFallo.RESUMEN_CORTADO, fallo.tipo)
        assertFalse(fallo.tipo.reintentable)
        assertEquals(Costo(tokensEntrada = 80_000, tokensSalida = 32_000), fallo.costo)
    }

    @Test
    fun `una respuesta que tarda mas que el limite del pedido entero igual se lee`() = runTest {
        // Con la respuesta entera, este cliente la cortaría a los 300 ms; en chorro solo cuenta la pausa entre líneas.
        val cliente = OkHttpClient.Builder().callTimeout(300, TimeUnit.MILLISECONDS).readTimeout(5, TimeUnit.SECONDS).build()
        servidor.enqueue(respuesta(chorro()).throttleBody(250, 100, TimeUnit.MILLISECONDS))

        val resumida = resumidor(cliente).resumirConversacion(mensajes, dias)

        assertEquals(listOf("Salida del sábado"), resumida.resumen.temas)
    }

    @Test
    fun `si la conexion se corta ya empezada la respuesta cuenta como fallo del servidor y no como falta de internet`() = runTest {
        servidor.enqueue(respuesta(chorro()).setSocketPolicy(SocketPolicy.DISCONNECT_DURING_RESPONSE_BODY))

        val fallo = fallo()

        // Sin internet se reintenta sin límite y cada intento puede cobrarse: un corte a mitad de camino cuenta como intento.
        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertEquals(Costo(tokensEntrada = 1234, tokensSalida = 1), fallo.costo)
        assertFalse(fallo.stackTraceToString().contains("clave-de-prueba"))
    }

    @Test
    fun `si no hay conexion al empezar es falta de internet`() = runTest {
        servidor.shutdown()

        assertEquals(TipoFallo.SIN_CONEXION, fallo().tipo)
    }

    @Test
    fun `un error que llega dentro del chorro es un fallo del servicio`() = runTest {
        val cuerpo = "event: message_start\ndata: {\"type\":\"message_start\",\"message\":{\"usage\":{\"input_tokens\":10}}}\n\n" +
            "event: error\ndata: {\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}\n\n"
        servidor.enqueue(respuesta(cuerpo))

        val fallo = fallo()

        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertTrue(fallo.tipo.reintentable)
        assertEquals(Costo(tokensEntrada = 10), fallo.costo)
    }

    @Test
    fun `un corte antes de saber el uso no inventa un Costo`() = runTest {
        servidor.enqueue(respuesta("event: ping\ndata: {\"type\":\"ping\"}\n\n"))

        assertNull(fallo().costo)
    }

    @Test
    fun `un chorro que termina sin decir como termino no se entiende`() = runTest {
        servidor.enqueue(respuesta(chorro().substringBefore("event: message_delta")))

        val fallo = fallo()
        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertEquals(Costo(tokensEntrada = 1234, tokensSalida = 1), fallo.costo)
    }

    @Test
    fun `un JSON roto en el texto no se entiende`() = runTest {
        servidor.enqueue(respuesta(chorro(texto = "no es json")))

        val fallo = fallo()
        assertEquals(TipoFallo.SERVIDOR, fallo.tipo)
        assertEquals(Costo(tokensEntrada = 1234, tokensSalida = 321), fallo.costo)
    }

    @Test
    fun `los errores de HTTP se clasifican como en una Reunion`() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody("""{"type":"error","error":{"type":"authentication_error","message":"x"}}"""))
        assertEquals(TipoFallo.CLAVE_INVALIDA, fallo().tipo)

        servidor.enqueue(MockResponse().setResponseCode(429).setBody("""{"type":"error","error":{"type":"rate_limit_error","message":"x"}}"""))
        assertEquals(TipoFallo.LIMITE_DE_USO, fallo().tipo)

        servidor.enqueue(MockResponse().setResponseCode(402).setBody("""{"type":"error","error":{"type":"billing_error","message":"x"}}"""))
        assertEquals(TipoFallo.SIN_CREDITOS, fallo().tipo)

        servidor.enqueue(MockResponse().setResponseCode(529).setBody("""{"type":"error","error":{"type":"overloaded_error","message":"x"}}"""))
        assertEquals(TipoFallo.SERVIDOR, fallo().tipo)
    }

    @Test
    fun `sin clave no manda nada`() = runTest {
        val sinClave = ResumidorClaude(clave = { null }, urlBase = servidor.url("/").toString())

        try {
            sinClave.resumirConversacion(mensajes, dias)
            fail("Se esperaba un FalloDeServicio")
        } catch (e: FalloDeServicio) {
            assertEquals(TipoFallo.FALTA_CLAVE, e.tipo)
        }
        assertEquals(0, servidor.requestCount)
        assertNull(servidor.takeRequest(100, TimeUnit.MILLISECONDS))
    }

    @Test
    fun `el pedido de una Reunion sigue igual con 8 mil tokens y sin chorro`() = runTest {
        servidor.enqueue(MockResponse().setBody(checkNotNull(javaClass.getResource("/anthropic/respuesta.json")).readText()))

        resumidor().resumir("[0:00:00] Hablante 1: Hola")

        val cuerpo = Json.parseToJsonElement(servidor.takeRequest().body.readUtf8()).jsonObject
        assertEquals(8000, cuerpo["max_tokens"]!!.jsonPrimitive.int)
        assertNull(cuerpo["stream"])
    }

    private suspend fun fallo(): FalloDeServicio {
        try {
            resumidor().resumirConversacion(mensajes, dias)
        } catch (e: FalloDeServicio) {
            return e
        }
        fail("Se esperaba un FalloDeServicio")
        error("inalcanzable")
    }

    private companion object {
        val RESUMEN = """
            {"temas":["Salida del sábado"],
             "decisiones":[{"texto":"Salen a las 10","mencion":2}],
             "tareas":[{"descripcion":"Llevar las sillas","responsable":"Autor 1","fecha":"mañana (31/12)","mencion":12}],
             "pendientes":[{"texto":"¿Quién maneja?","mencion":null}]}
        """.trimIndent().replace("\n", "")
    }
}
