package app.reuniones.datos

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Una base de una versión vieja, armada con el esquema guardado en app/schemas/ y dos filas inventadas por tabla.
 * En la fila N todos los números valen N, así las filas de distintas tablas se corresponden.
 */
class BaseInventada(private val context: Context, private val version: Int) {
    private val esquema: JsonObject = Json.parseToJsonElement(
        File("schemas/app.reuniones.datos.BaseDeDatos/$version.json").readText(),
    ).jsonObject.getValue("database").jsonObject

    /** Cada tabla con sus columnas y el tipo de cada una. */
    private val tablas: Map<String, Map<String, String>> = esquema.getValue("entities").jsonArray.associate { entidad ->
        entidad.jsonObject.texto("tableName") to entidad.jsonObject.getValue("fields").jsonArray.associate {
            it.jsonObject.texto("columnName") to it.jsonObject.texto("affinity")
        }
    }

    val archivo: File = context.getDatabasePath("reuniones.db")

    fun crear(ademas: (SQLiteDatabase) -> Unit = {}) = SQLiteDatabase.openOrCreateDatabase(archivo, null).use { db ->
        for (entidad in esquema.getValue("entities").jsonArray.map { it.jsonObject }) {
            val tabla = entidad.texto("tableName")
            db.execSQL(entidad.texto("createSql").replace("\${TABLE_NAME}", tabla))
            entidad["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject.texto("createSql").replace("\${TABLE_NAME}", tabla)) }
        }
        esquema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        for ((tabla, columnas) in tablas) {
            for (fila in 1..2) {
                val valores = columnas.map { (columna, tipo) -> if (tipo == "TEXT") "$columna inventada $fila" else fila }
                db.execSQL(
                    "INSERT INTO `$tabla` (${columnas.keys.joinToString { "`$it`" }}) VALUES (${columnas.keys.joinToString { "?" }})",
                    valores.toTypedArray<Any>(),
                )
            }
        }
        db.version = version
        ademas(db)
    }

    /** Todo lo guardado en las tablas de esta versión. Lo que agregó una versión más nueva no se mira. */
    fun leerTodo(): Map<String, List<List<String?>>> =
        SQLiteDatabase.openDatabase(archivo.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            tablas.mapValues { (tabla, columnas) ->
                db.rawQuery("SELECT ${columnas.keys.joinToString { "`$it`" }} FROM `$tabla` ORDER BY rowid", null).use { it.filas() }
            }
        }

    private fun Cursor.filas(): List<List<String?>> = buildList {
        while (moveToNext()) add(List(columnCount) { getString(it) })
    }

    private fun JsonObject.texto(clave: String) = getValue(clave).jsonPrimitive.content
}
