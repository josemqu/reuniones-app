package app.reuniones.datos

import android.content.Context
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Actualiza bases viejas de verdad, con Room y SQLite. Al sumar una versión alcanza con subir [BaseDeDatos.VERSION]:
 * la prueba desde la 12 pasa sola por la migración nueva.
 */
@RunWith(RobolectricTestRunner::class)
class ActualizacionDeLaBaseTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val archivo = context.getDatabasePath("reuniones.db")
    private var abierta: PreparacionDeLaBase<BaseDeDatos>? = null

    @Before
    fun vaciar() {
        archivo.parentFile!!.deleteRecursively()
        archivo.parentFile!!.mkdirs()
    }

    @After
    fun cerrar() {
        abierta?.base?.close()
    }

    private fun preparar(): PreparacionDeLaBase<BaseDeDatos> = runBlocking {
        BaseDeDatos.preparacion(context).also { abierta = it; it.preparar() }
    }

    private fun actualizarYComparar(version: Int) {
        val inventada = BaseInventada(context, version)
        inventada.crear()
        val antes = inventada.leerTodo()
        assertTrue(antes.values.all { it.size == 2 })

        val preparacion = preparar()

        assertEquals("Desde la $version", EstadoDeLaBase.Lista, preparacion.estado.value)
        preparacion.base!!.close()
        assertEquals("Desde la $version", antes, inventada.leerTodo())
        assertEquals(BaseDeDatos.VERSION, versionGuardada(archivo))
        assertTrue(archivo.parentFile!!.list()!!.none { "copia" in it })
    }

    @Test
    fun `desde la version 12 queda todo igual`() = actualizarYComparar(12)

    @Test
    fun `desde la version 11 queda todo igual`() = actualizarYComparar(11)

    @Test
    fun `una falla deja la base vieja intacta`() {
        val inventada = BaseInventada(context, 11)
        // Ya tiene la columna que la versión 12 agrega: la actualización no puede terminar.
        inventada.crear { it.execSQL("ALTER TABLE reuniones ADD COLUMN forma TEXT") }
        val bytes = archivo.readBytes()
        val antes = inventada.leerTodo()

        val preparacion = preparar()

        val estado = preparacion.estado.value as EstadoDeLaBase.NoSePudo
        assertTrue(estado.detalle, "duplicate column" in estado.detalle)
        assertArrayEquals(bytes, archivo.readBytes())
        assertEquals(antes, inventada.leerTodo())

        assertFalse(runBlocking { preparacion.reintentar() })
        assertArrayEquals(bytes, archivo.readBytes())
    }

    @Test
    fun `una base dañada no se borra ni se cambia por una vacía`() {
        BaseInventada(context, 12).crear()
        archivo.writeBytes(archivo.readBytes().also { it.fill(7, 0, 100) })
        val bytes = archivo.readBytes()

        val preparacion = preparar()

        assertTrue(preparacion.estado.value is EstadoDeLaBase.NoSePudo)
        assertArrayEquals(bytes, archivo.readBytes())
    }

    @Test
    fun `sin una base guardada empieza con una vacía`() {
        val preparacion = preparar()
        assertEquals(EstadoDeLaBase.Lista, preparacion.estado.value)
        assertEquals(emptyList<ReunionEntidad>(), runBlocking { preparacion.base!!.reuniones().observarTodas().first() })
    }
}
