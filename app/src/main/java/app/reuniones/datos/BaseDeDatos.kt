package app.reuniones.datos

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.ColumnInfo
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
 * La app la abre solo por [PreparacionDeLaBase], que antes de actualizar hace una copia.
 * Los esquemas de cada versión quedan en app/schemas/.
 *
 * Versión 2: error del procesamiento en la Reunión y tablas de la Transcripción.
 * Versión 3: tabla del Resumen, con el título sugerido.
 * Versión 4: tabla de los nombres de los Hablantes.
 * Versión 5: cuántas veces seguidas falló el servicio al procesar la Reunión.
 * Versión 6: qué Tareas del Resumen marcó el usuario como hechas.
 * Versión 7: si la Grabación de la Reunión es un audio cargado.
 * Versión 8: tabla del Costo de cada Reunión. Las Reuniones de antes no tienen fila: quedan sin datos.
 * Versión 9: cuánto tardaron Transcribir y Resumir en cada Reunión. Las de antes quedan sin datos.
 * Versión 10: el detalle del rechazo de un servicio.
 * Versión 11: tokens del último Resumen en el Costo. Las Reuniones de antes quedan sin ese dato.
 * Versión 12: con qué forma se pidió la Transcripción (en el teléfono o en la nube). Las de antes quedan sin dato: fueron en la nube.
 * Versión 13: tablas de las Conversaciones de WhatsApp (ConversacionesEnLaBase.kt). Las de las Reuniones no cambian.
 */
@Database(
    entities = [
        ReunionEntidad::class, TranscripcionEntidad::class, SegmentoEntidad::class, ResumenEntidad::class, HablanteEntidad::class, CostoEntidad::class,
        ConversacionEntidad::class, AutorEntidad::class, MensajeEntidad::class, ResumenDeConversacionEntidad::class, CostoDeConversacionEntidad::class,
    ],
    version = BaseDeDatos.VERSION,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8),
        AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12),
        AutoMigration(from = 12, to = 13),
    ],
)
abstract class BaseDeDatos : RoomDatabase() {
    abstract fun reuniones(): ReunionesDao
    abstract fun transcripciones(): TranscripcionesDao
    abstract fun resumenes(): ResumenesDao
    abstract fun hablantes(): HablantesDao
    abstract fun costos(): CostosDao
    abstract fun conversaciones(): ConversacionesDao

    companion object {
        const val VERSION = 13
        private const val NOMBRE = "reuniones.db"

        /** La única puerta a la base. Hasta que no está lista, nadie más la puede abrir. */
        fun preparacion(context: Context): PreparacionDeLaBase<BaseDeDatos> = PreparacionDeLaBase(
            archivo = context.getDatabasePath(NOMBRE),
            version = VERSION,
            abrir = { abrir(context) },
            cerrar = { it.close() },
        )

        /** Abre la base y la actualiza en el momento, no en la primera consulta. Si falla, la deja cerrada. */
        private fun abrir(context: Context): BaseDeDatos {
            val base = Room.databaseBuilder(context, BaseDeDatos::class.java, NOMBRE)
                .openHelperFactory(AperturaSinBorrar)
                .build()
            try {
                val abierta = base.openHelper.writableDatabase
                // Pasa la versión nueva del -wal al archivo, para no hacer otra copia en el próximo arranque.
                if (versionGuardada(context.getDatabasePath(NOMBRE)) != VERSION) {
                    abierta.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
                }
                return base
            } catch (e: Throwable) {
                base.close()
                throw e
            }
        }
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
    /** Lo que el servicio dijo del rechazo, si lo dijo. */
    val errorDetalle: String? = null,
    /** Fallos seguidos del servicio en el paso actual, sin contar la falta de internet. */
    @ColumnInfo(defaultValue = "0") val fallosSeguidos: Int = 0,
    /** Si la Grabación es un audio que el usuario cargó. Las Reuniones de antes de la versión 7 son grabadas. */
    @ColumnInfo(defaultValue = "0") val cargada: Boolean = false,
    /** Cuánto tardó Transcribir, en milisegundos. Vacío si no se midió. */
    val tiempoTranscribirMs: Long? = null,
    /** Cuánto tardó Resumir, en milisegundos. Vacío si no se midió. */
    val tiempoResumirMs: Long? = null,
    /** Con qué forma se pidió la Transcripción: el nombre de FormaDeTranscripcion. Vacío si no se pidió o es de antes de la versión 12. */
    val forma: String? = null,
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
    /**
     * Lista JSON con los lugares (desde 0) de las Tareas hechas. Las demás están abiertas.
     * Las Tareas de antes de la versión 6 quedan abiertas.
     */
    @ColumnInfo(defaultValue = "[]") val tareasHechas: String = "[]",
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

/** El nombre que el usuario le puso a un Hablante de una Reunión. Sin fila, es "Hablante N". */
@Entity(tableName = "hablantes", primaryKeys = ["reunionId", "numero"])
data class HablanteEntidad(
    val reunionId: Long,
    /** Número de Hablante, desde 1. */
    val numero: Int,
    val nombre: String,
)

@Dao
interface HablantesDao {
    @Query("SELECT * FROM hablantes WHERE reunionId = :reunionId")
    fun observar(reunionId: Long): Flow<List<HablanteEntidad>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(hablante: HablanteEntidad)

    @Query("DELETE FROM hablantes WHERE reunionId = :reunionId AND numero = :numero")
    suspend fun borrar(reunionId: Long, numero: Int)

    @Query("DELETE FROM hablantes WHERE reunionId = :reunionId")
    suspend fun borrarTodos(reunionId: Long)
}

/**
 * El Costo acumulado de una Reunión. Sin fila, la Reunión no tiene datos (por ejemplo, si es de antes de la versión 8).
 * Cada columna vacía es "sin datos" de ese servicio, no cero.
 */
@Entity(tableName = "costos")
data class CostoEntidad(
    @PrimaryKey val reunionId: Long,
    /** Segundos de audio enviados a ElevenLabs. */
    val segundosAudio: Double?,
    /** Tokens de entrada de Claude. */
    val tokensEntrada: Long?,
    /** Tokens de salida de Claude. */
    val tokensSalida: Long?,
    /** Tokens de entrada del último Resumen bien escrito. */
    val tokensEntradaUltimoResumen: Long? = null,
    /** Tokens de salida del último Resumen bien escrito. */
    val tokensSalidaUltimoResumen: Long? = null,
)

@Dao
interface CostosDao {
    @Query("SELECT * FROM costos WHERE reunionId = :reunionId")
    fun observar(reunionId: Long): Flow<CostoEntidad?>

    @Query("SELECT * FROM costos WHERE reunionId = :reunionId")
    suspend fun buscar(reunionId: Long): CostoEntidad?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(costo: CostoEntidad)
}

data class TranscripcionConSegmentos(
    @Embedded val transcripcion: TranscripcionEntidad,
    @Relation(parentColumn = "reunionId", entityColumn = "reunionId")
    val segmentos: List<SegmentoEntidad>,
)

@Dao
abstract class ReunionesDao {
    @Query("SELECT * FROM reuniones")
    abstract fun observarTodas(): Flow<List<ReunionEntidad>>

    @Query("SELECT * FROM reuniones WHERE id = :id")
    abstract suspend fun buscar(id: Long): ReunionEntidad?

    @Insert
    abstract suspend fun insertar(reunion: ReunionEntidad): Long

    @Update
    abstract suspend fun actualizar(reunion: ReunionEntidad)

    /** Borra la Reunión con su Transcripción, su Resumen, los nombres de sus Hablantes y su Costo: todo o nada. */
    @Transaction
    open suspend fun borrarConTodo(id: Long) {
        borrarSegmentos(id)
        borrarTranscripcion(id)
        borrarResumen(id)
        borrarHablantes(id)
        borrarCosto(id)
        borrar(id)
    }

    @Query("DELETE FROM costos WHERE reunionId = :id")
    protected abstract suspend fun borrarCosto(id: Long)

    @Query("DELETE FROM segmentos WHERE reunionId = :id")
    protected abstract suspend fun borrarSegmentos(id: Long)

    @Query("DELETE FROM transcripciones WHERE reunionId = :id")
    protected abstract suspend fun borrarTranscripcion(id: Long)

    @Query("DELETE FROM resumenes WHERE reunionId = :id")
    protected abstract suspend fun borrarResumen(id: Long)

    @Query("DELETE FROM hablantes WHERE reunionId = :id")
    protected abstract suspend fun borrarHablantes(id: Long)

    @Query("DELETE FROM reuniones WHERE id = :id")
    protected abstract suspend fun borrar(id: Long)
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
