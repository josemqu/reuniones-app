package app.reuniones.modelo

import java.io.File
import java.io.IOException
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** La descarga de los archivos del modelo contra un servidor falso: lo que se reintenta y lo que termina con su causa. */
class BajadorDeArchivosTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val servidor = MockWebServer()
    private lateinit var carpeta: File

    @Before
    fun preparar() {
        servidor.start()
        carpeta = temporal.newFolder("modelo")
    }

    @After
    fun cerrar() {
        runCatching { servidor.shutdown() }
    }

    private fun archivo(nombre: String, bytes: Int) = ArchivoParaBajar(nombre, servidor.url("/$nombre").toString(), bytes.toLong())

    private fun cuerpo(bytes: Int) = Buffer().write(ByteArray(bytes) { (it % 251).toByte() })

    private fun bajador(vararg archivos: ArchivoParaBajar, espacioLibre: () -> Long = { Long.MAX_VALUE }) =
        BajadorDeArchivos(OkHttpClient(), carpeta, archivos.toList(), espacioLibre)

    @Test
    fun bajaLosArchivosYLosDejaConSuTamanoExacto() = runTest {
        val uno = archivo("uno.bin", 1000)
        val dos = archivo("dos.bin", 2500)
        servidor.enqueue(MockResponse().setBody(cuerpo(1000)))
        servidor.enqueue(MockResponse().setBody(cuerpo(2500)))

        bajador(uno, dos).bajar { }

        assertEquals(1000L, File(carpeta, "uno.bin").length())
        assertEquals(2500L, File(carpeta, "dos.bin").length())
        assertFalse(File(carpeta, "uno.bin.part").exists())
        assertEquals(3500L, bajador(uno, dos).bytesBajados())
    }

    @Test
    fun siQuedoUnParcialSigueDondeQuedoConRange() = runTest {
        val grande = archivo("grande.bin", 1000)
        File(carpeta, "grande.bin.part").writeBytes(ByteArray(400) { (it % 251).toByte() })
        servidor.enqueue(MockResponse().setResponseCode(206).setBody(Buffer().write(ByteArray(600) { ((it + 400) % 251).toByte() })))

        bajador(grande).bajar { }

        assertEquals("bytes=400-", servidor.takeRequest().getHeader("Range"))
        assertEquals(1000L, File(carpeta, "grande.bin").length())
    }

    @Test
    fun unArchivoQueYaNoEstaTerminaConSuCausaEnLugarDeReintentar() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(404))

        val e = fallaDeDescarga { bajador(archivo("falta.bin", 10)).bajar { } }

        assertTrue(e.message!!, "falta.bin" in e.message!!)
    }

    @Test
    fun unPermisoNegadoTambienTerminaConSuCausa() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(403))

        val e = fallaDeDescarga { bajador(archivo("negado.bin", 10)).bajar { } }

        assertTrue(e.message!!, "403" in e.message!!)
    }

    @Test
    fun unErrorDelServidorEsUnCorteQueSeCuentaPorSuCodigo() = runTest {
        servidor.enqueue(MockResponse().setResponseCode(503))

        try {
            bajador(archivo("a.bin", 10)).bajar { }
            fail("tenía que fallar")
        } catch (e: ErrorDelServidor) {
            assertEquals(503, e.codigo)
        }
    }

    @Test
    fun unErrorDelServidorSoloSeReintentaUnasCuantasVeces() {
        val error = ErrorDelServidor(503, "a.bin")
        assertTrue(debeReintentar(error, intento = 0))
        assertFalse(debeReintentar(error, intento = INTENTOS_CON_EL_SERVIDOR_CAIDO))
        // Un corte de red no tiene tope: sigue cuando vuelve la conexión.
        assertTrue(debeReintentar(IOException("se cortó"), intento = 1000))
    }

    @Test
    fun siNoHayEspacioAntesDeEmpezarDiceCuantoFalta() = runTest {
        val e = fallaDeDescarga { bajador(archivo("a.bin", 5_000_000), espacioLibre = { 1_000_000 }).bajar { } }

        assertTrue(e.message!!, "espacio" in e.message!!)
        assertTrue(e.message!!, "4 MB" in e.message!!)
        assertEquals(0, servidor.requestCount)
    }

    @Test
    fun siSeLlenaElDiscoAMitadDeLaDescargaTerminaConLaFaltaDeEspacio() = runTest {
        servidor.enqueue(MockResponse().setBody(cuerpo(6_000_000)))
        var lleno = false

        val e = fallaDeDescarga {
            bajador(archivo("a.bin", 6_000_000), espacioLibre = { if (lleno) 0 else Long.MAX_VALUE }).bajar { lleno = true }
        }

        assertTrue(e.message!!, "espacio" in e.message!!)
        // Lo bajado se conserva: al liberar espacio sigue donde quedó.
        assertTrue(File(carpeta, "a.bin.part").length() > 0)
    }

    private suspend fun fallaDeDescarga(bloque: suspend () -> Unit): DescargaFallida {
        try {
            bloque()
        } catch (e: DescargaFallida) {
            return e
        }
        fail("tenía que terminar con una DescargaFallida")
        throw IllegalStateException()
    }
}
