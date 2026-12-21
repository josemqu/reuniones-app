package app.reuniones.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatoSinSaldoTest {
    @Test
    fun elAvisoSinSaldoNombraAlServicio() {
        assertEquals("Sin Saldo en ElevenLabs", textoDeAvisoSinSaldo("ElevenLabs"))
        assertEquals("Sin Saldo en Anthropic", textoDeAvisoSinSaldo("Anthropic"))
    }
}
