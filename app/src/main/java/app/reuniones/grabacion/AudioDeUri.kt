package app.reuniones.grabacion

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import app.reuniones.reuniones.AudioACargar
import java.io.FileNotFoundException
import java.io.InputStream
import java.time.Instant

/**
 * Un audio que el usuario eligió en el selector de archivos de Android.
 * Lee el nombre, el tamaño y la fecha que da quien guarda el archivo (Descargas, Drive, WhatsApp).
 */
class AudioDeUri(private val context: Context, private val uri: Uri) : AudioACargar {

    override val nombre: String = columna(OpenableColumns.DISPLAY_NAME) { getString(it) }
        ?: uri.lastPathSegment?.substringAfterLast('/')
        ?: "Audio"

    override val bytes: Long? = columna(OpenableColumns.SIZE) { getLong(it) }?.takeIf { it > 0 }

    override val fecha: Instant? =
        columna(DocumentsContract.Document.COLUMN_LAST_MODIFIED) { getLong(it) }?.takeIf { it > 0 }?.let(Instant::ofEpochMilli)

    override fun abrir(): InputStream =
        context.contentResolver.openInputStream(uri) ?: throw FileNotFoundException("No se pudo abrir el audio")

    /** Una columna del archivo. Vacío si quien lo guarda no la da. */
    private fun <T> columna(nombre: String, leer: android.database.Cursor.(Int) -> T): T? = try {
        context.contentResolver.query(uri, arrayOf(nombre), null, null, null)?.use { cursor ->
            val indice = cursor.getColumnIndex(nombre)
            if (indice >= 0 && cursor.moveToFirst() && !cursor.isNull(indice)) cursor.leer(indice) else null
        }
    } catch (e: Exception) {
        null
    }
}
