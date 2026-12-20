package app.reuniones.claves

import javax.crypto.KeyGenerator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CifradorAesGcmTest {
    private fun clave() = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()

    @Test
    fun descifraLoQueCifro() {
        val cifrador = CifradorAesGcm(clave())
        assertEquals("sk-valor-1234", cifrador.descifrar(cifrador.cifrar("sk-valor-1234")))
    }

    @Test
    fun elTextoCifradoNoContieneLaClave() {
        val texto = CifradorAesGcm(clave()).cifrar("sk-valor-1234")
        assertFalse(texto.contains("1234"))
        assertFalse(texto.contains("sk-valor"))
    }

    @Test
    fun cifrarDosVecesDaTextosDistintos() {
        val cifrador = CifradorAesGcm(clave())
        assertNotEquals(cifrador.cifrar("igual"), cifrador.cifrar("igual"))
    }

    @Test
    fun cifraConUnCipherQueNoAceptaIvAjenoComoElDelKeystore() {
        val cifrador = CifradorAesGcm(clave(), nuevoCipher = { CipherComoKeystore() })
        assertEquals("sk-valor-1234", cifrador.descifrar(cifrador.cifrar("sk-valor-1234")))
    }

    @Test
    fun loCifradoConElKeystoreSeDescifraConElCipherComun() {
        val clave = clave()
        val texto = CifradorAesGcm(clave, nuevoCipher = { CipherComoKeystore() }).cifrar("igual")
        assertEquals("igual", CifradorAesGcm(clave).descifrar(texto))
    }

    @Test
    fun conOtraClaveNoSeDescifra() {
        val texto = CifradorAesGcm(clave()).cifrar("secreto")
        assertEquals(null, CifradorAesGcm(clave()).descifrarONulo(texto))
    }
}
