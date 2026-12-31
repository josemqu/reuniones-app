package app.reuniones.datos

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Update
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import app.reuniones.conversaciones.Audio
import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.EstadoDeAudio
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.RepositorioDeConversaciones
import app.reuniones.conversaciones.TipoDeMensaje
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.TipoFallo
import app.reuniones.servicios.puntosAJson
import app.reuniones.servicios.puntosDesdeJson
import app.reuniones.servicios.tareasAJson
import app.reuniones.servicios.tareasDesdeJson
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

// Las tablas de las Conversaciones (versión 13). Las fechas son texto ISO sin zona horaria: "2026-12-30T14:27".

@Entity(tableName = "conversaciones")
data class ConversacionEntidad(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val nombreDelChat: String,
    /** El título que puso el usuario. Vacío, vale el nombre del chat. */
    val tituloPuesto: String?,
    val primerMensaje: String,
    val ultimoMensaje: String,
    val cantidadDeMensajes: Int,
    val cantidadDeAudios: Int,
    /** El nombre de la carpeta de sus audios. */
    val carpeta: String,
    /** Nombre de un valor de EstadoReunion. */
    val estado: String,
    /** Nombre de un valor de PasoProcesamiento, si el procesamiento falló. */
    val errorPaso: String?,
    /** Nombre de un valor de TipoFallo, si el procesamiento falló. */
    val errorTipo: String?,
    val errorDetalle: String?,
    @ColumnInfo(defaultValue = "0") val fallosSeguidos: Int,
    /** Nombre de un valor de FormaDeTranscripcion. Vacío si no se pidió transcribir. */
    val forma: String?,
    val tiempoTranscribirMs: Long?,
    val tiempoResumirMs: Long?,
)

/** Un Autor de una Conversación. El nombre de WhatsApp no cambia; el que puso el usuario va aparte. */
@Entity(tableName = "autores", primaryKeys = ["conversacionId", "numero"])
data class AutorEntidad(
    val conversacionId: Long,
    /** Desde 1, por orden de aparición. */
    val numero: Int,
    val nombreDeWhatsApp: String,
    val nombrePuesto: String?,
)

@Entity(tableName = "mensajes", primaryKeys = ["conversacionId", "numero"])
data class MensajeEntidad(
    val conversacionId: Long,
    /** Desde 1, en el orden del chat. */
    val numero: Int,
    /** El número del Autor. */
    val autor: Int,
    val fecha: String,
    /** Nombre de un valor de TipoDeMensaje. */
    val tipo: String,
    val texto: String,
    /** Nombre de un valor de EstadoDeAudio. Vacío si el mensaje no es un audio, como las tres columnas que siguen. */
    val audioEstado: String?,
    val audioRuta: String?,
    val audioDuracionMs: Long?,
    val transcripcion: String?,
)

/** El Resumen de una Conversación. Guarda sus partes como [ResumenEntidad]. No tiene título: es el de la Conversación. */
@Entity(tableName = "resumenes_de_conversaciones")
data class ResumenDeConversacionEntidad(
    @PrimaryKey val conversacionId: Long,
    val temas: String,
    val decisiones: String,
    val tareas: String,
    val pendientes: String,
    @ColumnInfo(defaultValue = "[]") val tareasHechas: String,
)

/** El Costo acumulado de una Conversación, con las mismas columnas que [CostoEntidad]. */
@Entity(tableName = "costos_de_conversaciones")
data class CostoDeConversacionEntidad(
    @PrimaryKey val conversacionId: Long,
    val segundosAudio: Double?,
    val tokensEntrada: Long?,
    val tokensSalida: Long?,
    val tokensEntradaUltimoResumen: Long?,
    val tokensSalidaUltimoResumen: Long?,
)

data class ConversacionConAutores(
    @Embedded val conversacion: ConversacionEntidad,
    @Relation(parentColumn = "id", entityColumn = "conversacionId")
    val autores: List<AutorEntidad>,
)

@Dao
abstract class ConversacionesDao {
    @Transaction
    @Query("SELECT * FROM conversaciones")
    abstract fun observarTodas(): Flow<List<ConversacionConAutores>>

    @Transaction
    @Query("SELECT * FROM conversaciones WHERE id = :id")
    abstract suspend fun buscar(id: Long): ConversacionConAutores?

    @Query("SELECT * FROM mensajes WHERE conversacionId = :id ORDER BY numero")
    abstract fun observarMensajes(id: Long): Flow<List<MensajeEntidad>>

    @Query("SELECT * FROM mensajes WHERE conversacionId = :id ORDER BY numero")
    abstract suspend fun mensajes(id: Long): List<MensajeEntidad>

    /** Cambia los datos de la Conversación. Sus Autores y sus mensajes no se tocan. */
    @Update
    abstract suspend fun actualizar(conversacion: ConversacionEntidad)

    /** Cambia el nombre que el usuario le puso a un Autor. */
    @Query("UPDATE autores SET nombrePuesto = :nombrePuesto WHERE conversacionId = :conversacionId AND numero = :numero")
    abstract suspend fun nombrarAutor(conversacionId: Long, numero: Int, nombrePuesto: String?)

    @Query("SELECT * FROM resumenes_de_conversaciones WHERE conversacionId = :id")
    abstract fun observarResumen(id: Long): Flow<ResumenDeConversacionEntidad?>

    @Query("SELECT * FROM resumenes_de_conversaciones WHERE conversacionId = :id")
    abstract suspend fun buscarResumen(id: Long): ResumenDeConversacionEntidad?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun guardarResumen(resumen: ResumenDeConversacionEntidad)

    @Query("SELECT * FROM costos_de_conversaciones WHERE conversacionId = :id")
    abstract fun observarCosto(id: Long): Flow<CostoDeConversacionEntidad?>

    @Query("SELECT * FROM costos_de_conversaciones WHERE conversacionId = :id")
    abstract suspend fun buscarCosto(id: Long): CostoDeConversacionEntidad?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun guardarCosto(costo: CostoDeConversacionEntidad)

    /** Guarda cómo quedó un audio y el Costo nuevo, si viene: todo o nada. Sin el mensaje no guarda ninguno de los dos. */
    @Transaction
    open suspend fun guardarAudio(id: Long, numero: Int, estado: String, ruta: String?, duracionMs: Long?, transcripcion: String?, costo: CostoDeConversacionEntidad?) {
        if (actualizarAudio(id, numero, estado, ruta, duracionMs, transcripcion) == 0) return
        if (costo != null) guardarCosto(costo)
    }

    @Query(
        "UPDATE mensajes SET audioEstado = :estado, audioRuta = :ruta, audioDuracionMs = :duracionMs, transcripcion = :transcripcion " +
            "WHERE conversacionId = :id AND numero = :numero",
    )
    protected abstract suspend fun actualizarAudio(id: Long, numero: Int, estado: String, ruta: String?, duracionMs: Long?, transcripcion: String?): Int

    /** Cambia la Conversación y sus [audios], por el número de su mensaje: todo o nada. */
    @Transaction
    open suspend fun actualizarConAudios(conversacion: ConversacionEntidad, audios: Map<Int, Audio>) {
        actualizar(conversacion)
        for ((numero, audio) in audios) {
            actualizarAudio(conversacion.id, numero, audio.estado.name, audio.ruta, audio.duracion?.toMillis(), audio.transcripcion)
        }
    }

    /** Deja sin ruta los audios de la Conversación. Lo demás de cada mensaje no cambia. */
    @Query("UPDATE mensajes SET audioRuta = NULL WHERE conversacionId = :id")
    abstract suspend fun quitarLasRutasDeLosAudios(id: Long)

    /** Guarda la Conversación con lo suyo: todo o nada. [autores] y [mensajes] reciben el id nuevo. */
    @Transaction
    open suspend fun crear(
        conversacion: ConversacionEntidad,
        autores: (Long) -> List<AutorEntidad>,
        mensajes: (Long) -> List<MensajeEntidad>,
    ): Long {
        val id = insertar(conversacion)
        insertarAutores(autores(id))
        insertarMensajes(mensajes(id))
        return id
    }

    /** Borra la Conversación con sus mensajes, sus Autores, su Resumen y su Costo: todo o nada. */
    @Transaction
    open suspend fun borrarConTodo(id: Long) {
        borrarMensajes(id)
        borrarAutores(id)
        borrarResumen(id)
        borrarCosto(id)
        borrar(id)
    }

    @Insert
    protected abstract suspend fun insertar(conversacion: ConversacionEntidad): Long

    @Insert
    protected abstract suspend fun insertarAutores(autores: List<AutorEntidad>)

    @Insert
    protected abstract suspend fun insertarMensajes(mensajes: List<MensajeEntidad>)

    @Query("DELETE FROM mensajes WHERE conversacionId = :id")
    protected abstract suspend fun borrarMensajes(id: Long)

    @Query("DELETE FROM autores WHERE conversacionId = :id")
    protected abstract suspend fun borrarAutores(id: Long)

    @Query("DELETE FROM resumenes_de_conversaciones WHERE conversacionId = :id")
    protected abstract suspend fun borrarResumen(id: Long)

    @Query("DELETE FROM costos_de_conversaciones WHERE conversacionId = :id")
    protected abstract suspend fun borrarCosto(id: Long)

    @Query("DELETE FROM conversaciones WHERE id = :id")
    protected abstract suspend fun borrar(id: Long)
}

/** Guarda las Conversaciones en la base local (Room). */
class RepositorioDeConversacionesRoom(private val dao: ConversacionesDao) : RepositorioDeConversaciones {
    override fun observarTodas(): Flow<List<Conversacion>> = dao.observarTodas().map { todas -> todas.map { it.aConversacion() } }

    override suspend fun crear(conversacion: Conversacion, mensajes: List<Mensaje>): Long = dao.crear(
        conversacion.copy(id = 0).aEntidad(),
        autores = { id -> conversacion.autores.map { AutorEntidad(id, it.numero, it.nombreDeWhatsApp, it.nombrePuesto) } },
        mensajes = { id -> mensajes.map { it.aEntidad(id) } },
    )

    override suspend fun buscar(id: Long): Conversacion? = dao.buscar(id)?.aConversacion()

    override fun observarMensajes(conversacionId: Long): Flow<List<Mensaje>> =
        dao.observarMensajes(conversacionId).map { mensajes -> mensajes.map { it.aMensaje() } }

    override suspend fun mensajes(conversacionId: Long): List<Mensaje> = dao.mensajes(conversacionId).map { it.aMensaje() }

    override suspend fun guardar(conversacion: Conversacion) = dao.actualizar(conversacion.aEntidad())

    override suspend fun guardarConAudios(conversacion: Conversacion, audios: Map<Int, Audio>) =
        dao.actualizarConAudios(conversacion.aEntidad(), audios)

    override suspend fun nombrarAutor(conversacionId: Long, numero: Int, nombrePuesto: String?) =
        dao.nombrarAutor(conversacionId, numero, nombrePuesto)

    override fun observarResumen(conversacionId: Long): Flow<Resumen?> =
        dao.observarResumen(conversacionId).map { it?.aResumen() }

    override suspend fun resumen(conversacionId: Long): Resumen? = dao.buscarResumen(conversacionId)?.aResumen()

    override suspend fun guardarResumen(conversacionId: Long, resumen: Resumen) =
        dao.guardarResumen(resumen.aEntidad(conversacionId))

    override fun observarCosto(conversacionId: Long): Flow<Costo?> = dao.observarCosto(conversacionId).map { it?.aCosto() }

    override suspend fun costo(conversacionId: Long): Costo? = dao.buscarCosto(conversacionId)?.aCosto()

    override suspend fun guardarCosto(conversacionId: Long, costo: Costo) = dao.guardarCosto(costo.aEntidad(conversacionId))

    override suspend fun guardarAudio(conversacionId: Long, mensaje: Int, audio: Audio, costo: Costo?) = dao.guardarAudio(
        conversacionId, mensaje, audio.estado.name, audio.ruta, audio.duracion?.toMillis(), audio.transcripcion, costo?.aEntidad(conversacionId),
    )

    override suspend fun quitarLasRutasDeLosAudios(conversacionId: Long) = dao.quitarLasRutasDeLosAudios(conversacionId)

    override suspend fun borrar(id: Long) = dao.borrarConTodo(id)
}

private fun Costo.aEntidad(conversacionId: Long) = CostoDeConversacionEntidad(
    conversacionId, segundosAudio, tokensEntrada, tokensSalida, tokensEntradaUltimoResumen, tokensSalidaUltimoResumen,
)

private fun CostoDeConversacionEntidad.aCosto() =
    Costo(segundosAudio, tokensEntrada, tokensSalida, tokensEntradaUltimoResumen, tokensSalidaUltimoResumen)

/** Las partes del Resumen, sin título: el de una Conversación es el del chat. */
private fun Resumen.aEntidad(conversacionId: Long) = ResumenDeConversacionEntidad(
    conversacionId = conversacionId,
    temas = textos(temas),
    decisiones = puntosAJson(decisiones).toString(),
    tareas = tareasAJson(tareas).toString(),
    pendientes = puntosAJson(pendientes).toString(),
    tareasHechas = JsonArray(tareas.indices.filter { tareas[it].hecha }.map(::JsonPrimitive)).toString(),
)

private fun ResumenDeConversacionEntidad.aResumen(): Resumen {
    val hechas = Json.parseToJsonElement(tareasHechas).jsonArray.mapNotNull { it.jsonPrimitive.intOrNull }.toSet()
    return Resumen(
        titulo = "",
        temas = textos(temas),
        decisiones = puntosDesdeJson(Json.parseToJsonElement(decisiones)),
        tareas = tareasDesdeJson(Json.parseToJsonElement(tareas)).mapIndexed { i, tarea -> tarea.copy(hecha = i in hechas) },
        pendientes = puntosDesdeJson(Json.parseToJsonElement(pendientes)),
    )
}

private fun Conversacion.aEntidad() = ConversacionEntidad(
    id = id,
    nombreDelChat = nombreDelChat,
    tituloPuesto = tituloPuesto,
    primerMensaje = primerMensaje.toString(),
    ultimoMensaje = ultimoMensaje.toString(),
    cantidadDeMensajes = cantidadDeMensajes,
    cantidadDeAudios = cantidadDeAudios,
    carpeta = carpeta,
    estado = estado.name,
    errorPaso = error?.paso?.name,
    errorTipo = error?.tipo?.name,
    errorDetalle = error?.detalle,
    fallosSeguidos = fallosSeguidos,
    forma = forma?.name,
    tiempoTranscribirMs = tiempoTranscribir?.toMillis(),
    tiempoResumirMs = tiempoResumir?.toMillis(),
)

private fun ConversacionConAutores.aConversacion() = with(conversacion) {
    Conversacion(
        id = id,
        nombreDelChat = nombreDelChat,
        tituloPuesto = tituloPuesto,
        autores = autores.sortedBy { it.numero }.map { Autor(it.numero, it.nombreDeWhatsApp, it.nombrePuesto) },
        primerMensaje = LocalDateTime.parse(primerMensaje),
        ultimoMensaje = LocalDateTime.parse(ultimoMensaje),
        cantidadDeMensajes = cantidadDeMensajes,
        cantidadDeAudios = cantidadDeAudios,
        carpeta = carpeta,
        estado = EstadoReunion.valueOf(estado),
        error = if (errorPaso != null && errorTipo != null) {
            ErrorProcesamiento(PasoProcesamiento.valueOf(errorPaso), TipoFallo.valueOf(errorTipo), errorDetalle)
        } else {
            null
        },
        fallosSeguidos = fallosSeguidos,
        forma = forma?.let(FormaDeTranscripcion::valueOf),
        tiempoTranscribir = tiempoTranscribirMs?.let(Duration::ofMillis),
        tiempoResumir = tiempoResumirMs?.let(Duration::ofMillis),
    )
}

private fun Mensaje.aEntidad(conversacionId: Long) = MensajeEntidad(
    conversacionId = conversacionId,
    numero = numero,
    autor = autor,
    fecha = fecha.toString(),
    tipo = tipo.name,
    texto = texto,
    audioEstado = audio?.estado?.name,
    audioRuta = audio?.ruta,
    audioDuracionMs = audio?.duracion?.toMillis(),
    transcripcion = audio?.transcripcion,
)

private fun MensajeEntidad.aMensaje() = Mensaje(
    numero = numero,
    autor = autor,
    fecha = LocalDateTime.parse(fecha),
    tipo = TipoDeMensaje.valueOf(tipo),
    texto = texto,
    audio = audioEstado?.let {
        Audio(EstadoDeAudio.valueOf(it), audioRuta, audioDuracionMs?.let(Duration::ofMillis), transcripcion)
    },
)
