package app.reuniones.datos

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

/** Con archivos de verdad y una base de mentira: su contenido es el encabezado con la versión y un texto. */
@OptIn(ExperimentalCoroutinesApi::class)
class PreparacionDeLaBaseTest {
    @get:Rule
    val temporal = TemporaryFolder()

    private val carpeta by lazy { temporal.newFolder("databases") }
    private val archivo by lazy { File(carpeta, "reuniones.db") }
    private var vecesAbierta = 0

    private fun contenido(version: Int, texto: String) =
        ByteBuffer.allocate(64).putInt(60, version).array() + texto.toByteArray()

    private fun dejarBaseVieja() {
        archivo.writeBytes(contenido(12, "Reunión inventada"))
        File(carpeta, "reuniones.db-wal").writeText("lo último")
        File(carpeta, "reuniones.db-shm").writeText("índice")
    }

    private fun archivos(): Map<String, String> =
        carpeta.walkTopDown().filter { it.isFile }.associate { it.relativeTo(carpeta).path to it.readBytes().decodeToString() }

    /** Como SQLite: junta el -wal con la base y la deja en la versión nueva. */
    private fun actualizar(): String {
        vecesAbierta++
        val wal = File(carpeta, "reuniones.db-wal")
        val antes = archivo.takeIf { it.exists() }?.readBytes()?.drop(64)?.toByteArray()?.decodeToString() ?: "vacía"
        val junto = if (versionSiHay() == 13) antes else antes + (wal.takeIf { it.exists() }?.readText() ?: "")
        archivo.writeBytes(contenido(13, junto))
        wal.delete()
        return junto
    }

    private fun versionSiHay() = if (archivo.exists()) versionGuardada(archivo) else 0

    /** Toca la base y la deja a medio actualizar, con auxiliares propios. */
    private fun romper() {
        vecesAbierta++
        archivo.writeBytes(contenido(13, "a medias"))
        File(carpeta, "reuniones.db-wal").writeText("de la versión nueva")
        File(carpeta, "reuniones.db-journal").writeText("de la versión nueva")
    }

    private fun preparacion(disco: Disco = DiscoDelTelefono, abrir: () -> String = ::actualizar) =
        PreparacionDeLaBase(archivo, version = 13, abrir = abrir, cerrar = {}, disco = disco)

    @Test
    fun `si la base abre bien queda actualizada y sin copia`() = runTest {
        dejarBaseVieja()
        val preparacion = preparacion()

        assertTrue(preparacion.preparar())

        assertEquals(EstadoDeLaBase.Lista, preparacion.estado.value)
        assertEquals("Reunión inventadalo último", preparacion.base)
        assertEquals(setOf("reuniones.db", "reuniones.db-shm"), archivos().keys)
    }

    @Test
    fun `antes de actualizar la copia ya está completa`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        var copiada = emptyMap<String, String>()

        preparacion { copiada = archivos(); actualizar() }.preparar()

        for ((nombre, contenido) in vieja) assertEquals(contenido, copiada["reuniones.db.copia/$nombre"])
    }

    @Test
    fun `si la base nueva no abre vuelve la vieja y se puede reintentar`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        var falla = true
        val preparacion = preparacion {
            if (falla) {
                romper()
                throw IllegalStateException("tabla inventada")
            }
            actualizar()
        }

        assertFalse(preparacion.preparar())
        val estado = preparacion.estado.value as EstadoDeLaBase.NoSePudo
        assertNull(estado.faltan)
        assertTrue(estado.detalle, "tabla inventada" in estado.detalle)
        assertNull(preparacion.base)
        assertEquals(vieja, archivos())

        // Un trabajo en segundo plano no insiste por su cuenta.
        assertFalse(preparacion.preparar())
        assertEquals(1, vecesAbierta)

        falla = false
        assertTrue(preparacion.reintentar())
        assertEquals("Reunión inventadalo último", preparacion.base)
    }

    @Test
    fun `lo que espera a la base arranca una sola vez, aunque recien ande al reintentar`() = runTest {
        var falla = true
        val preparacion = preparacion { if (falla) error("tabla inventada") else actualizar() }
        var veces = 0
        val espera = launch { preparacion.cuandoEsteLista { veces++ } }
        assertFalse(preparacion.preparar())
        assertFalse(preparacion.reintentar())
        runCurrent()
        assertEquals(0, veces)

        falla = false
        assertTrue(preparacion.reintentar())
        espera.join()
        assertTrue(preparacion.reintentar())

        assertEquals(1, veces)
    }

    @Test
    fun `sin espacio para la copia no actualiza y dice cuánto falta`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        val preparacion = preparacion(object : Disco by DiscoDelTelefono {
            override fun libre(carpeta: File) = 100L
        })

        assertFalse(preparacion.preparar())

        assertTrue((preparacion.estado.value as EstadoDeLaBase.NoSePudo).faltan!! > 0)
        assertEquals(0, vecesAbierta)
        assertEquals(vieja, archivos())
    }

    @Test
    fun `si el disco falla mientras copia no actualiza ni deja restos`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        val preparacion = preparacion(object : Disco by DiscoDelTelefono {
            override fun copiar(desde: File, hasta: File) {
                hasta.writeText("la mit")
                throw IOException("disco lleno")
            }
        })

        assertFalse(preparacion.preparar())

        assertEquals(0, vecesAbierta)
        assertEquals(vieja, archivos())
    }

    @Test
    fun `la primera vez y sin cambio de versión no hay copia`() = runTest {
        val sinCopiar = object : Disco by DiscoDelTelefono {
            override fun copiar(desde: File, hasta: File) = error("no había que copiar")
        }
        assertTrue(preparacion(sinCopiar).preparar())
        assertTrue(preparacion(sinCopiar).preparar())
    }

    @Test
    fun `si la copia no se puede descartar la base nueva no se usa`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        var cerradas = 0
        val trabado = object : Disco by DiscoDelTelefono {
            var trabas = 1
            override fun mover(desde: File, hasta: File) {
                if (hasta.name.endsWith("descartada") && trabas-- > 0) throw IOException("no se pudo")
                DiscoDelTelefono.mover(desde, hasta)
            }
        }
        val preparacion = PreparacionDeLaBase(archivo, 13, ::actualizar, { cerradas++ }, trabado)

        assertFalse(preparacion.preparar())

        assertNull(preparacion.base)
        assertEquals(1, cerradas)
        assertEquals(vieja, archivos())
    }

    /** La app se cierra de golpe: nada de lo que sigue llega a correr. */
    private class Corte : Error("la app se cerró")

    /** Deja hacer [pasos] operaciones y corta en la siguiente, con un archivo a medio copiar si estaba copiando. */
    private class DiscoQueCorta(private var pasos: Int) : Disco {
        var corto = false
        private fun paso(aMedias: () -> Unit = {}) {
            if (corto || pasos-- == 0) {
                if (!corto) aMedias()
                corto = true
                throw Corte()
            }
        }

        override fun libre(carpeta: File) = DiscoDelTelefono.libre(carpeta)
        override fun copiar(desde: File, hasta: File) {
            paso { hasta.writeBytes(desde.readBytes().let { it.copyOf(it.size / 2) }) }
            DiscoDelTelefono.copiar(desde, hasta)
        }
        override fun escribir(archivo: File, texto: String) {
            paso { archivo.writeText(texto.take(texto.length / 2)) }
            DiscoDelTelefono.escribir(archivo, texto)
        }
        override fun mover(desde: File, hasta: File) { paso(); DiscoDelTelefono.mover(desde, hasta) }
        override fun borrar(archivo: File) {
            paso { archivo.walkTopDown().firstOrNull { it.isFile }?.takeIf { archivo.isDirectory }?.delete() }
            DiscoDelTelefono.borrar(archivo)
        }
    }

    /** Corta en cada paso posible, uno por vez, y da cuántos cortes hubo. */
    private suspend fun cortarEnCadaPaso(abrir: () -> String, despues: suspend () -> Unit): Int {
        var cortes = 0
        while (true) {
            carpeta.listFiles()!!.forEach { it.deleteRecursively() }
            dejarBaseVieja()
            val disco = DiscoQueCorta(cortes)
            try {
                preparacion(disco, abrir).preparar()
            } catch (_: Corte) {
            }
            if (!disco.corto) return cortes
            despues()
            cortes++
        }
    }

    @Test
    fun `un corte en cualquier paso de la actualización no pierde nada`() = runTest {
        val cortes = cortarEnCadaPaso(::actualizar) {
            val alAbrirOtraVez = preparacion()
            assertTrue(alAbrirOtraVez.preparar())
            assertEquals("Reunión inventadalo último", alAbrirOtraVez.base)
            assertTrue(archivos().keys.none { "copia" in it })
        }
        assertTrue("$cortes", cortes >= 8)
    }

    @Test
    fun `un corte en cualquier paso de la vuelta atrás no pierde nada`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        val cortes = cortarEnCadaPaso({ romper(); throw IllegalStateException("no abre") }) {
            val alAbrirOtraVez = preparacion { romper(); throw IllegalStateException("sigue sin abrir") }
            assertFalse(alAbrirOtraVez.preparar())
            assertEquals(vieja, archivos())
        }
        assertTrue("$cortes", cortes >= 13)
    }

    @Test
    fun `dos cortes seguidos en la vuelta atrás no pierden nada`() = runTest {
        dejarBaseVieja()
        val vieja = archivos()
        for (segundo in 0..14) {
            cortarEnCadaPaso({ romper(); throw IllegalStateException("no abre") }) {
                try {
                    preparacion(DiscoQueCorta(segundo)) { romper(); throw IllegalStateException("no abre") }.preparar()
                } catch (_: Corte) {
                }
                preparacion { romper(); throw IllegalStateException("no abre") }.preparar()
                assertEquals(vieja, archivos())
            }
        }
    }

    @Test
    fun `un corte mientras la base se actualiza vuelve a la vieja`() = runTest {
        dejarBaseVieja()
        try {
            preparacion { romper(); throw Corte() }.preparar()
        } catch (_: Corte) {
        }

        val alAbrirOtraVez = preparacion()
        assertTrue(alAbrirOtraVez.preparar())
        assertEquals("Reunión inventadalo último", alAbrirOtraVez.base)
    }
}
