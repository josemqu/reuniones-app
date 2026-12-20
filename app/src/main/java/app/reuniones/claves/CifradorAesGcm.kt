package app.reuniones.claves

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Cifra texto con AES-GCM. El resultado es Base64 de (IV + texto cifrado).
 * El IV lo elige el Cipher al cifrar, como exige una clave del Android Keystore.
 */
class CifradorAesGcm(
    private val clave: SecretKey,
    private val nuevoCipher: () -> Cipher = { Cipher.getInstance(ALGORITMO) },
) {

    fun cifrar(texto: String): String {
        // Sin IV propio: el Android Keystore no acepta uno ajeno y pone uno al azar.
        val cipher = nuevoCipher()
        cipher.init(Cipher.ENCRYPT_MODE, clave)
        val iv = cipher.iv
        check(iv.size == TAMANO_IV) { "IV inesperado" }
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(texto.toByteArray(Charsets.UTF_8)))
    }

    fun descifrar(cifrado: String): String {
        val bytes = Base64.getDecoder().decode(cifrado)
        val cipher = nuevoCipher()
        cipher.init(
            Cipher.DECRYPT_MODE, clave,
            GCMParameterSpec(BITS_ETIQUETA, bytes.copyOfRange(0, TAMANO_IV)),
        )
        return String(cipher.doFinal(bytes.copyOfRange(TAMANO_IV, bytes.size)), Charsets.UTF_8)
    }

    /** Como [descifrar], pero devuelve null si no se puede (otra clave o datos dañados). */
    fun descifrarONulo(cifrado: String): String? =
        try { descifrar(cifrado) } catch (_: Exception) { null }

    private companion object {
        const val ALGORITMO = "AES/GCM/NoPadding"
        const val TAMANO_IV = 12
        const val BITS_ETIQUETA = 128
    }
}
