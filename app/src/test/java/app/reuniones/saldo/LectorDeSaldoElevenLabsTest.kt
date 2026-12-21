package app.reuniones.saldo

import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Saldo
import app.reuniones.reuniones.TipoFallo
import java.time.Instant
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Test de contrato: el pedido de Saldo contra un servidor falso con las respuestas de ElevenLabs. */
class LectorDeSaldoElevenLabsTest {
    private val servidor = MockWebServer()

    private fun lector(clave: String? = "clave-falsa-1") =
        LectorDeSaldoElevenLabs(url = servidor.url("/").toString(), clave = { clave })

    @Before fun preparar() = servidor.start()
    @After fun cerrar() { runCatching { servidor.shutdown() } }

    @Test
    fun pideLaSuscripcionConLaClaveYCalculaElSaldo() = runTest {
        servidor.enqueue(MockResponse().setBody("""{"tier":"creator","character_count":3660,"character_limit":10000,"next_character_count_reset_unix":1798761600}"""))

        val saldo = lector().leer()

        assertEquals(Saldo(6_340, 10_000, Instant.ofEpochSecond(1_798_761_600)), saldo)
        val pedido = servidor.takeRequest()
        assertEquals("GET", pedido.method)
        assertEquals("/v1/user/subscription", pedido.path)
        assertEquals("clave-falsa-1", pedido.getHeader("xi-api-key"))
    }

    @Test
    fun sinPermisoUserReadEsSinPermiso() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(401).setBody("""{"detail":{"status":"missing_permissions","message":"falta user_read"}}"""))
        assertEquals(TipoFallo.SIN_PERMISO, fallo { lector().leer() })
    }

    @Test
    fun sinClaveEsFaltaClaveYNoPideNada() = runTest {
        assertEquals(TipoFallo.FALTA_CLAVE, fallo { lector(clave = null).leer() })
        assertEquals(0, servidor.requestCount)
    }

    private suspend fun fallo(bloque: suspend () -> Unit): TipoFallo {
        try { bloque() } catch (e: FalloDeServicio) { return e.tipo }
        fail("Tenía que fallar")
        error("inalcanzable")
    }
}
