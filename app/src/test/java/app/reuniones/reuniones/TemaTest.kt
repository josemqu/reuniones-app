package app.reuniones.reuniones

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private class AlmacenDeTemaEnMemoria(var valor: String? = null) : AlmacenDeTema {
    override fun leer() = valor
    override fun guardar(valor: String) { this.valor = valor }
}

class TemaTest {
    private val almacen = AlmacenDeTemaEnMemoria()

    @Test
    fun porDefectoSigueAlSistema() {
        assertEquals(Tema.SISTEMA, PreferenciaDeTema(almacen).actual())
    }

    @Test
    fun laEleccionSeGuardaYSobreviveAlReinicio() {
        PreferenciaDeTema(almacen).elegir(Tema.OSCURO)

        assertEquals(Tema.OSCURO, PreferenciaDeTema(almacen).actual())
    }

    @Test
    fun unValorGuardadoDesconocidoVuelveASistema() {
        almacen.valor = "violeta"

        assertEquals(Tema.SISTEMA, PreferenciaDeTema(almacen).actual())
    }

    @Test
    fun sistemaUsaElModoDelTelefono() {
        assertTrue(Tema.SISTEMA.esOscuro(sistemaOscuro = true))
        assertFalse(Tema.SISTEMA.esOscuro(sistemaOscuro = false))
    }

    @Test
    fun claroYOscuroIgnoranAlTelefono() {
        assertFalse(Tema.CLARO.esOscuro(sistemaOscuro = true))
        assertTrue(Tema.OSCURO.esOscuro(sistemaOscuro = false))
    }
}
