package app.reuniones.datos

import android.content.Context
import androidx.room.Room
import app.reuniones.conversaciones.Audio
import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.EstadoDeAudio
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.TipoDeMensaje
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.TipoFallo
import java.time.Duration
import java.time.LocalDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Las Conversaciones en Room y SQLite de verdad. */
@RunWith(RobolectricTestRunner::class)
class RepositorioDeConversacionesRoomTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val base = Room.inMemoryDatabaseBuilder(context, BaseDeDatos::class.java).build()
    private val repositorio = RepositorioDeConversacionesRoom(base.conversaciones())

    @After
    fun cerrar() = base.close()

    private val conversacion = Conversacion(
        id = 0,
        nombreDelChat = "Club Inventado",
        tituloPuesto = "Cumple",
        autores = listOf(Autor(1, "Ana Inventada"), Autor(2, "Beto Inventado", nombrePuesto = "Beto")),
        primerMensaje = LocalDateTime.of(2026, 12, 30, 0, 0),
        ultimoMensaje = LocalDateTime.of(2026, 12, 30, 14, 27),
        cantidadDeMensajes = 2,
        cantidadDeAudios = 1,
        carpeta = "una-carpeta",
        estado = EstadoReunion.CON_ERROR,
        error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.SERVIDOR, "detalle"),
        fallosSeguidos = 2,
        forma = FormaDeTranscripcion.EN_LA_NUBE,
        tiempoTranscribir = Duration.ofSeconds(3),
        tiempoResumir = Duration.ofSeconds(4),
    )
    private val mensajes = listOf(
        Mensaje(1, 1, LocalDateTime.of(2026, 12, 30, 0, 0), TipoDeMensaje.TEXTO, "Hola\nequipo"),
        Mensaje(
            2, 2, LocalDateTime.of(2026, 12, 30, 14, 27), TipoDeMensaje.AUDIO, "",
            Audio(EstadoDeAudio.TRANSCRITO, "una-carpeta/audio-0001.opus", Duration.ofSeconds(30), "Yo llevo las sillas"),
        ),
    )

    @Test
    fun `devuelve lo mismo que se guardo`() = runBlocking {
        val id = repositorio.crear(conversacion, mensajes)

        assertEquals(conversacion.copy(id = id), repositorio.buscar(id))
        assertEquals(listOf(conversacion.copy(id = id)), repositorio.observarTodas().first())
        assertEquals(mensajes, repositorio.observarMensajes(id).first())
    }

    @Test
    fun `guardar con audios cambia la Conversacion y solo esos audios`() = runBlocking {
        val id = repositorio.crear(conversacion, mensajes + mensajes[1].copy(numero = 3))
        val otra = repositorio.crear(conversacion, mensajes)
        val nueva = conversacion.copy(id = id, estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null)
        val pendiente = mensajes[1].audio!!.copy(estado = EstadoDeAudio.PENDIENTE, transcripcion = null)

        repositorio.guardarConAudios(nueva, mapOf(2 to pendiente))

        assertEquals(nueva, repositorio.buscar(id))
        assertEquals(listOf(null, pendiente, mensajes[1].audio), repositorio.mensajes(id).map { it.audio })
        assertEquals(mensajes, repositorio.mensajes(otra))
    }

    @Test
    fun `nombrar un Autor solo cambia su nombre puesto`() = runBlocking {
        val id = repositorio.crear(conversacion, mensajes)
        val otra = repositorio.crear(conversacion, mensajes)

        repositorio.nombrarAutor(id, 1, "Ani")
        repositorio.nombrarAutor(id, 2, null)

        val autores = repositorio.buscar(id)!!.autores
        assertEquals(listOf(Autor(1, "Ana Inventada", "Ani"), Autor(2, "Beto Inventado")), autores)
        assertEquals(conversacion.autores, repositorio.buscar(otra)!!.autores)
        assertEquals(mensajes, repositorio.mensajes(id))
    }

    @Test
    fun `guarda un audio con su Costo y no toca los demas mensajes`() = runBlocking {
        val id = repositorio.crear(conversacion, mensajes)
        val sinVoz = Audio(EstadoDeAudio.SIN_VOZ, "una-carpeta/audio-0001.opus", Duration.ofSeconds(30))

        repositorio.guardarAudio(id, 2, sinVoz, Costo(segundosAudio = 30.0))
        assertEquals(listOf(mensajes[0], mensajes[1].copy(audio = sinVoz)), repositorio.mensajes(id))
        assertEquals(Costo(segundosAudio = 30.0), repositorio.costo(id))

        // Sin Costo nuevo queda el que estaba, y una Conversación borrada no deja un Costo suelto.
        repositorio.guardarAudio(id, 2, mensajes[1].audio!!)
        assertEquals(mensajes, repositorio.mensajes(id))
        assertEquals(Costo(segundosAudio = 30.0), repositorio.costo(id))
        repositorio.borrar(id)
        repositorio.guardarAudio(id, 2, sinVoz, Costo(segundosAudio = 30.0))
        assertNull(repositorio.costo(id))
    }

    @Test
    fun `quitar las rutas de los audios deja lo demas y no toca a otra Conversacion`() = runBlocking {
        val id = repositorio.crear(conversacion, mensajes)
        val otra = repositorio.crear(conversacion, mensajes)

        repositorio.quitarLasRutasDeLosAudios(id)

        val sinRuta = mensajes.map { m -> m.audio?.let { m.copy(audio = it.copy(ruta = null)) } ?: m }
        assertEquals(sinRuta, repositorio.mensajes(id))
        assertEquals(mensajes, repositorio.mensajes(otra))
    }

    @Test
    fun `borrar una no toca a la otra ni a una Reunion con el mismo id`() = runBlocking {
        val una = repositorio.crear(conversacion, mensajes)
        val otra = repositorio.crear(conversacion, mensajes)
        val db = base.openHelper.writableDatabase
        val tablas = listOf("conversaciones" to "id", "autores" to "conversacionId", "mensajes" to "conversacionId",
            "resumenes_de_conversaciones" to "conversacionId", "costos_de_conversaciones" to "conversacionId")
        for (id in listOf(una, otra)) {
            db.execSQL("INSERT INTO resumenes_de_conversaciones VALUES ($id, '[]', '[]', '[]', '[]', '[]')")
            db.execSQL("INSERT INTO costos_de_conversaciones (conversacionId) VALUES ($id)")
        }
        base.reuniones().insertar(ReunionEntidad(una, "Reunión", 0, 0, "LISTA", null))

        repositorio.borrar(una)

        for ((tabla, columna) in tablas) {
            val quedan = db.query("SELECT DISTINCT $columna FROM $tabla").use { c -> buildList { while (c.moveToNext()) add(c.getLong(0)) } }
            assertEquals(tabla, listOf(otra), quedan)
        }
        assertNull(repositorio.buscar(una))
        assertEquals(una, base.reuniones().buscar(una)?.id)
    }
}
