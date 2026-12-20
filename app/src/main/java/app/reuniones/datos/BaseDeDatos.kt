package app.reuniones.datos

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * La base local de la app. Cada cambio de esquema sube [version] y lleva su migración:
 * nunca se borra la base para actualizar, así no se pierden las Reuniones.
 * Los esquemas de cada versión quedan en app/schemas/.
 *
 * Versión 2: error del procesamiento en la Reunión y tablas de la Transcripción.
 * Versión 3: tabla del Resumen, con el título sugerido.
 */
@Database(
    entities = [ReunionEntidad::class, TranscripcionEntidad::class, SegmentoEntidad::class, ResumenEntidad::class],
    version = 3,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3)],
)
abstract class BaseDeDatos : RoomDatabase() {
    abstract fun reuniones(): ReunionesDao
    abstract fun transcripciones(): TranscripcionesDao
    abstract fun resumenes(): ResumenesDao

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
    /** Nombre de un valor de PasoProcesamiento, si el procesamiento falló. */
    val errorPaso: String? = null,
    /** Nombre de un valor de TipoFallo, si el procesamiento falló. */
    val errorTipo: String? = null,
)

/** Marca que la Reunión ya se transcribió, aunque la Transcripción haya salido vacía. */
@Entity(tableName = "transcripciones")
data class TranscripcionEntidad(
    @PrimaryKey val reunionId: Long,
)

@Entity(tableName = "segmentos", primaryKeys = ["reunionId", "orden"])
data class SegmentoEntidad(
    val reunionId: Long,
    val orden: Int,
    /** Número de Hablante, desde 1. */
    val hablante: Int,
    val inicioMs: Long,
    val finMs: Long,
    val texto: String,
)

/**
 * El Resumen de una Reunión. Cada parte es una lista guardada como texto JSON:
 * las partes se leen y se guardan siempre enteras.
 */
@Entity(tableName = "resumenes")
data class ResumenEntidad(
    @PrimaryKey val reunionId: Long,
    /** El título que sugirió el Resumidor. */
    val titulo: String,
    /** Lista JSON de textos. */
    val temas: String,
    /** Lista JSON de textos. */
    val decisiones: String,
    /** Lista JSON de objetos con descripcion, responsable y fecha. */
    val tareas: String,
    /** Lista JSON de textos. */
    val pendientes: String,
)

@Dao
interface ResumenesDao {
    @Query("SELECT * FROM resumenes WHERE reunionId = :reunionId")
    fun observar(reunionId: Long): Flow<ResumenEntidad?>

    @Query("SELECT * FROM resumenes WHERE reunionId = :reunionId")
    suspend fun buscar(reunionId: Long): ResumenEntidad?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(resumen: ResumenEntidad)

    @Query("DELETE FROM resumenes WHERE reunionId = :reunionId")
    suspend fun borrar(reunionId: Long)
}

data class TranscripcionConSegmentos(
    @Embedded val transcripcion: TranscripcionEntidad,
    @Relation(parentColumn = "reunionId", entityColumn = "reunionId")
    val segmentos: List<SegmentoEntidad>,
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

@Dao
abstract class TranscripcionesDao {
    @Transaction
    @Query("SELECT * FROM transcripciones WHERE reunionId = :reunionId")
    abstract fun observar(reunionId: Long): Flow<TranscripcionConSegmentos?>

    @Transaction
    @Query("SELECT * FROM transcripciones WHERE reunionId = :reunionId")
    abstract suspend fun buscar(reunionId: Long): TranscripcionConSegmentos?

    /** Reemplaza la Transcripción entera de una Reunión. */
    @Transaction
    open suspend fun guardar(reunionId: Long, segmentos: List<SegmentoEntidad>) {
        borrar(reunionId)
        insertarMarca(TranscripcionEntidad(reunionId))
        insertarSegmentos(segmentos)
    }

    @Transaction
    open suspend fun borrar(reunionId: Long) {
        borrarSegmentos(reunionId)
        borrarMarca(reunionId)
    }

    @Insert
    protected abstract suspend fun insertarMarca(marca: TranscripcionEntidad)

    @Insert
    protected abstract suspend fun insertarSegmentos(segmentos: List<SegmentoEntidad>)

    @Query("DELETE FROM segmentos WHERE reunionId = :reunionId")
    protected abstract suspend fun borrarSegmentos(reunionId: Long)

    @Query("DELETE FROM transcripciones WHERE reunionId = :reunionId")
    protected abstract suspend fun borrarMarca(reunionId: Long)
}
