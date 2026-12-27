package app.reuniones.claves

import app.reuniones.reuniones.EstadoDeClave
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private class ClavesEnMemoria : Claves {
    val guardadas = mutableMapOf<Proveedor, String>()
    override fun leer(proveedor: Proveedor) = guardadas[proveedor]
    override fun guardar(proveedor: Proveedor, valor: String) { guardadas[proveedor] = valor }
    override fun borrar(proveedor: Proveedor) { guardadas.remove(proveedor) }
}

private class ClavesQueFallan : Claves {
    override fun leer(proveedor: Proveedor): String? = throw IllegalStateException("Keystore roto")
    override fun guardar(proveedor: Proveedor, valor: String) = throw IllegalStateException("Keystore roto")
    override fun borrar(proveedor: Proveedor) = throw IllegalStateException("Keystore roto")
}

class AjustesTest {
    private val claves = ClavesEnMemoria()
    private val ajustes = Ajustes(claves)

    @Test
    fun sinClavesFaltanLasDos() {
        assertEquals(listOf(Proveedor.ELEVENLABS, Proveedor.ANTHROPIC), ajustes.faltantes())
        assertNull(ajustes.vista(Proveedor.ELEVENLABS))
    }

    @Test
    fun guardarUnaClaveLaSacaDeLasFaltantes() {
        ajustes.guardar(Proveedor.ELEVENLABS, "abcdef1234567890")
        assertEquals(listOf(Proveedor.ANTHROPIC), ajustes.faltantes())
        ajustes.guardar(Proveedor.ANTHROPIC, "zzzzzzzzzzzz9999")
        assertTrue(ajustes.faltantes().isEmpty())
    }

    @Test
    fun laVistaMuestraSoloLosUltimosCaracteres() {
        ajustes.guardar(Proveedor.ANTHROPIC, "sk-ant-secreto-1234567890")
        assertEquals("••••7890", ajustes.vista(Proveedor.ANTHROPIC))
    }

    @Test
    fun unaClaveCortaMuestraMenosCaracteres() {
        ajustes.guardar(Proveedor.ANTHROPIC, "abcdef")
        val vista = ajustes.vista(Proveedor.ANTHROPIC)!!
        assertFalse(vista.contains("abcd"))
        assertTrue(vista.endsWith("ef"))
    }

    @Test
    fun laClaveSeGuardaSinEspaciosNiSaltosDeLinea() {
        ajustes.guardar(Proveedor.ELEVENLABS, "  abc123xyz\n")
        assertEquals("abc123xyz", claves.leer(Proveedor.ELEVENLABS))
    }

    @Test
    fun guardarVacioBorraLaClave() {
        ajustes.guardar(Proveedor.ELEVENLABS, "abc123xyz")
        ajustes.guardar(Proveedor.ELEVENLABS, "   ")
        assertEquals(listOf(Proveedor.ELEVENLABS, Proveedor.ANTHROPIC), ajustes.faltantes())
    }

    @Test
    fun guardarAvisaSiSeGuardo() {
        assertTrue(ajustes.guardar(Proveedor.ELEVENLABS, "abc123xyz"))
        assertEquals("abc123xyz", ajustes.clave(Proveedor.ELEVENLABS))
    }

    @Test
    fun siGuardarFallaAvisaEnVezDeTirarUnError() {
        val rotos = Ajustes(ClavesQueFallan())
        assertFalse(rotos.guardar(Proveedor.ELEVENLABS, "abc123xyz"))
        assertFalse(rotos.guardar(Proveedor.ELEVENLABS, ""))
    }

    @Test
    fun siLeerFallaLaClaveCuentaComoFaltante() {
        val rotos = Ajustes(ClavesQueFallan())
        assertNull(rotos.vista(Proveedor.ANTHROPIC))
        assertEquals(listOf(Proveedor.ELEVENLABS, Proveedor.ANTHROPIC), rotos.faltantes())
    }

    @Test
    fun reemplazarUnaClaveConservaLaOtra() {
        ajustes.guardar(Proveedor.ELEVENLABS, "primera-clave-1111")
        ajustes.guardar(Proveedor.ANTHROPIC, "otra-clave-2222")
        ajustes.guardar(Proveedor.ELEVENLABS, "nueva-clave-3333")
        assertEquals("••••3333", ajustes.vista(Proveedor.ELEVENLABS))
        assertEquals("••••2222", ajustes.vista(Proveedor.ANTHROPIC))
    }

    @Test
    fun unaClaveInvalidaSeRecuerda() {
        val invalidas = AlmacenDeClavesInvalidasEnMemoria()
        Ajustes(claves, invalidas).apply {
            guardar(Proveedor.ANTHROPIC, "clave-1111")
            anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.NO_ES_VALIDA)
        }
        assertEquals(EstadoDeClave.INVALIDA, Ajustes(claves, invalidas).estado(Proveedor.ANTHROPIC))
    }

    @Test
    fun sinConexionNoCambiaLoQueSeSabeDeLaClave() {
        ajustes.guardar(Proveedor.ANTHROPIC, "clave-1111")
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.SIN_CONEXION)
        assertEquals(EstadoDeClave.GUARDADA, ajustes.estado(Proveedor.ANTHROPIC))
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.NO_ES_VALIDA)
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.NO_RESPONDIO)
        assertEquals(EstadoDeClave.INVALIDA, ajustes.estado(Proveedor.ANTHROPIC))
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.FUNCIONA)
        assertEquals(EstadoDeClave.GUARDADA, ajustes.estado(Proveedor.ANTHROPIC))
    }

    @Test
    fun unaClaveNuevaBorraElResultadoDeLaAnterior() {
        ajustes.guardar(Proveedor.ANTHROPIC, "clave-1111")
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.NO_ES_VALIDA)
        ajustes.guardar(Proveedor.ANTHROPIC, "clave-2222")
        // El resultado de la vieja llega tarde: no es de la clave actual.
        ajustes.anotar(Proveedor.ANTHROPIC, "clave-1111", PruebaDeClave.NO_ES_VALIDA)
        assertEquals(EstadoDeClave.GUARDADA, ajustes.estado(Proveedor.ANTHROPIC))
    }
}
