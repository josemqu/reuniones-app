package app.reuniones.claves

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Cifra texto con AES-GCM. El resultado es Base64 de (IV + texto cifrado). */
class CifradorAesGcm(private val clave: SecretKey) {

    fun cifrar(texto: String): String {
        val iv = ByteArray(TAMANO_IV).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance(ALGORITMO)
        cipher.init(Cipher.ENCRYPT_MODE, clave, GCMParameterSpec(BITS_ETIQUETA, iv))
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(texto.toByteArray(Charsets.UTF_8)))
    }

    fun descifrar(cifrado: String): String {
        val bytes = Base64.getDecoder().decode(cifrado)
        val cipher = Cipher.getInstance(ALGORITMO)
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
