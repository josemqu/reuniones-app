package app.reuniones.claves

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Claves guardadas cifradas en el teléfono. La clave de cifrado vive en el Android Keystore
 * y no sale de ahí. Los datos cifrados van en SharedPreferences, que una actualización
 * de la app conserva.
 */
class ClavesCifradas(context: Context) : Claves {
    private val prefs = context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
    private val cifrador by lazy { CifradorAesGcm(claveDelKeystore()) }

    override fun leer(proveedor: Proveedor): String? =
        prefs.getString(proveedor.name, null)?.let { cifrador.descifrarONulo(it) }

    override fun guardar(proveedor: Proveedor, valor: String) {
        prefs.edit().putString(proveedor.name, cifrador.cifrar(valor)).apply()
    }

    override fun borrar(proveedor: Proveedor) {
        prefs.edit().remove(proveedor.name).apply()
    }

    private fun claveDelKeystore(): SecretKey {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keystore.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generador.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generador.generateKey()
    }

    private companion object {
        const val ARCHIVO = "claves"
        const val ALIAS = "reuniones-claves"
    }
}
