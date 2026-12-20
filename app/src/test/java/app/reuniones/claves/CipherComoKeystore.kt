package app.reuniones.claves

import java.security.AlgorithmParameters
import java.security.InvalidAlgorithmParameterException
import java.security.Key
import java.security.Provider
import java.security.SecureRandom
import java.security.spec.AlgorithmParameterSpec
import javax.crypto.Cipher
import javax.crypto.CipherSpi

/**
 * Doble de un Cipher AES-GCM del Android Keystore: al cifrar no acepta un IV ajeno
 * ("Caller-provided IV not permitted") y pone uno propio. Al descifrar sí acepta el IV.
 * Por dentro usa el AES-GCM común de la JVM.
 */
class CipherComoKeystore : Cipher(Spi(), Proveedor, "AES/GCM/NoPadding") {

    private object Proveedor : Provider("ComoKeystore", 1.0, "Doble del Android Keystore") {
        private fun readResolve(): Any = Proveedor
    }

    private class Spi : CipherSpi() {
        private val real = Cipher.getInstance("AES/GCM/NoPadding")

        override fun engineInit(modo: Int, clave: Key, params: AlgorithmParameterSpec?, azar: SecureRandom?) {
            if (modo == ENCRYPT_MODE && params != null) {
                throw InvalidAlgorithmParameterException("Caller-provided IV not permitted")
            }
            if (params == null) real.init(modo, clave) else real.init(modo, clave, params)
        }

        override fun engineInit(modo: Int, clave: Key, azar: SecureRandom?) = engineInit(modo, clave, null as AlgorithmParameterSpec?, azar)

        override fun engineInit(modo: Int, clave: Key, params: AlgorithmParameters?, azar: SecureRandom?) {
            if (params != null) throw InvalidAlgorithmParameterException("Caller-provided IV not permitted")
            engineInit(modo, clave, null as AlgorithmParameterSpec?, azar)
        }

        override fun engineSetMode(modo: String) = Unit
        override fun engineSetPadding(relleno: String) = Unit
        override fun engineGetBlockSize() = real.blockSize
        override fun engineGetOutputSize(largo: Int) = real.getOutputSize(largo)
        override fun engineGetIV(): ByteArray? = real.iv
        override fun engineGetParameters(): AlgorithmParameters? = real.parameters
        override fun engineUpdate(entrada: ByteArray, desde: Int, largo: Int): ByteArray? = real.update(entrada, desde, largo)
        override fun engineUpdate(entrada: ByteArray, desde: Int, largo: Int, salida: ByteArray, enSalida: Int) =
            real.update(entrada, desde, largo, salida, enSalida)
        override fun engineDoFinal(entrada: ByteArray, desde: Int, largo: Int): ByteArray = real.doFinal(entrada, desde, largo)
        override fun engineDoFinal(entrada: ByteArray, desde: Int, largo: Int, salida: ByteArray, enSalida: Int) =
            real.doFinal(entrada, desde, largo, salida, enSalida)
    }
}
