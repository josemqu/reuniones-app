package app.reuniones.claves

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

/** Test de contrato: probar una clave contra un servidor falso con las respuestas de cada servicio. */
class ProbadorDeClavesTest {

    private val servidor = MockWebServer()

    private fun probador() = ProbadorDeClaves(
        urlElevenLabs = servidor.url("/").toString(),
        urlAnthropic = servidor.url("/").toString(),
    )

    @Before
    fun preparar() = servidor.start()

    @After
    fun cerrar() {
        runCatching { servidor.shutdown() }
    }

    @Test
    fun elevenLabsPideLosModelosConLaClave() = runTest {
        servidor.enqueue(MockResponse().setBody("[]"))

        assertEquals(PruebaDeClave.FUNCIONA, probador().probar(Proveedor.ELEVENLABS, "clave-falsa-1"))

        val pedido = servidor.takeRequest()
        assertEquals("GET", pedido.method)
        assertEquals("/v1/models", pedido.path)
        assertEquals("clave-falsa-1", pedido.getHeader("xi-api-key"))
    }

    @Test
    fun anthropicPideLosModelosConLaClaveYLaVersion() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"data":[]}"""))

        assertEquals(PruebaDeClave.FUNCIONA, probador().probar(Proveedor.ANTHROPIC, "clave-falsa-2"))

        val pedido = servidor.takeRequest()
        assertEquals("GET", pedido.method)
        assertEquals("/v1/models", pedido.path)
        assertEquals("clave-falsa-2", pedido.getHeader("x-api-key"))
        assertEquals("2026-10-21", pedido.getHeader("anthropic-version"))
    }

    @Test
    fun unaClaveRechazadaNoEsValida() = runTest {
        // Respuestas reales de los dos servicios a una clave inventada.
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"detail":{"type":"authentication_error","code":"unauthorized","message":"Invalid API key","status":"invalid_api_key"}}""",
        ))
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}""",
        ))

        assertEquals(PruebaDeClave.NO_ES_VALIDA, probador().probar(Proveedor.ELEVENLABS, "x"))
        assertEquals(PruebaDeClave.NO_ES_VALIDA, probador().probar(Proveedor.ANTHROPIC, "x"))
    }

    @Test
    fun unaClaveDeElevenLabsSinPermisoParaLosModelosIgualFunciona() = runTest {
        // Una clave con permisos limitados (solo Speech to Text) es válida aunque no pueda listar modelos.
        servidor.enqueue(MockResponse().setResponseCode(401).setBody(
            """{"detail":{"status":"missing_permissions","message":"The API key you used is missing the permission models_read to execute this operation."}}""",
        ))

        assertEquals(PruebaDeClave.FUNCIONA, probador().probar(Proveedor.ELEVENLABS, "clave-limitada"))
    }

    @Test
    fun unErrorDelServicioEsQueNoRespondio() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(503))

        assertEquals(PruebaDeClave.NO_RESPONDIO, probador().probar(Proveedor.ANTHROPIC, "x"))
    }

    @Test
    fun sinConexionLoDice() = runTest {
        servidor.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))

        assertEquals(PruebaDeClave.SIN_CONEXION, probador().probar(Proveedor.ELEVENLABS, "x"))
    }
}
