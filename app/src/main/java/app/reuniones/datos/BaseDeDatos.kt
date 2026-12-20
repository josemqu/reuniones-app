package app.reuniones.datos

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * La base local de la app. Cada cambio de esquema sube [version] y lleva su migración:
 * nunca se borra la base para actualizar, así no se pierden las Reuniones.
 * Los esquemas de cada versión quedan en app/schemas/.
 */
@Database(entities = [ReunionEntidad::class], version = 1, exportSchema = true)
abstract class BaseDeDatos : RoomDatabase() {
    abstract fun reuniones(): ReunionesDao

    companion object {
        fun abrir(context: Context): BaseDeDatos =
            Room.databaseBuilder(context, BaseDeDatos::class.java, "reuniones.db").build()
    }
}

@Entity(tableName = "reuniones")
data class ReunionEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val titulo: String?,
    /** Fecha de inicio, en milisegundos desde 1970 (UTC). */
    val inicioMs: Long,
    val duracionMs: Long,
    /** Nombre de un valor de EstadoReunion. */
    val estado: String,
    val rutaGrabacion: String?,
)

@Dao
interface ReunionesDao {
    @Query("SELECT * FROM reuniones")
    fun observarTodas(): Flow<List<ReunionEntidad>>

    @Query("SELECT * FROM reuniones WHERE id = :id")
    suspend fun buscar(id: Long): ReunionEntidad?

    @Insert
    suspend fun insertar(reunion: ReunionEntidad): Long

    @Update
    suspend fun actualizar(reunion: ReunionEntidad)

    @Query("DELETE FROM reuniones WHERE id = :id")
    suspend fun borrar(id: Long)
}
