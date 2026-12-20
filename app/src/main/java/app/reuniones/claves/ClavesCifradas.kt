package app.reuniones.claves

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.IOException
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

/**
 * Claves guardadas cifradas en el teléfono. La clave de cifrado vive en el Android Keystore
 * y no sale de ahí. Los datos cifrados van en SharedPreferences, que una actualización
 * de la app conserva.
 *
 * Usá una sola instancia para toda la app ([app.reuniones.ReunionesApp.claves]).
 * Igual, crear la clave del Keystore está sincronizado: dos instancias a la vez no pisan
 * la clave (si la pisaran, lo ya cifrado no se podría leer).
 */
class ClavesCifradas(context: Context) : Claves {
    private val prefs = context.applicationContext.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)
    private val cifrador by lazy { CifradorAesGcm(claveDelKeystore()) }

    /** Null si no hay clave o si no se puede descifrar (por ejemplo, el Keystore falla). */
    override fun leer(proveedor: Proveedor): String? = try {
        prefs.getString(proveedor.name, null)?.let { cifrador.descifrarONulo(it) }
    } catch (_: Exception) {
        null
    }

    /** Guarda en el momento (commit) para saber si salió bien. @throws Exception si falla. */
    override fun guardar(proveedor: Proveedor, valor: String) {
        val cifrado = cifrador.cifrar(valor)
        if (!prefs.edit().putString(proveedor.name, cifrado).commit()) throw IOException("No se pudo guardar la clave")
    }

    override fun borrar(proveedor: Proveedor) {
        if (!prefs.edit().remove(proveedor.name).commit()) throw IOException("No se pudo borrar la clave")
    }

    private companion object {
        const val ARCHIVO = "claves"
        const val ALIAS = "reuniones-claves"

        fun claveDelKeystore(): SecretKey = synchronized(this) {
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
            generador.generateKey()
        }
    }
}
