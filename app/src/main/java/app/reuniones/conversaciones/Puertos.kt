package app.reuniones.conversaciones

import java.io.IOException
import java.io.InputStream
import java.time.Duration
import kotlinx.coroutines.flow.Flow

/** Dónde se guardan las Conversaciones. En la app es Room; en los tests, memoria. */
interface RepositorioDeConversaciones {
    fun observarTodas(): Flow<List<Conversacion>>

    /** Guarda una Conversación nueva con sus Autores y sus mensajes, todo o nada. Ignora su id y devuelve el nuevo. */
    suspend fun crear(conversacion: Conversacion, mensajes: List<Mensaje>): Long

    suspend fun buscar(id: Long): Conversacion?

    /** Los mensajes, en el orden del chat. */
    fun observarMensajes(conversacionId: Long): Flow<List<Mensaje>>

    /** Borra la Conversación con todo lo suyo, menos sus archivos. */
    suspend fun borrar(id: Long)
}

/** El ZIP que manda WhatsApp al exportar un chat. */
interface ChatCompartido {
    /** El nombre del archivo, con su extensión. */
    val nombre: String

    /** Cuánto pesa. Vacío si no se sabe. */
    val bytes: Long?

    /** Abre el ZIP para leerlo. Quien lo abre lo cierra. */
    fun abrir(): InputStream
}

/**
 * Los archivos de los chats: el que se está compartiendo, en un lugar temporal (hay uno solo), y los audios de cada Conversación.
 * El ZIP viene de afuera: los nombres de adentro solo sirven para buscar, nunca para elegir dónde escribir.
 */
interface ArchivosDeChats {
    /**
     * Copia el ZIP entero al lugar temporal.
     * @throws SinEspacioParaElChat si no entra.
     */
    suspend fun recibir(chat: ChatCompartido)

    /**
     * El ZIP que está en el lugar temporal. Vacío si no hay o si no se terminó de copiar.
     * @throws IOException si no es un ZIP sano.
     */
    suspend fun recibido(): ChatRecibido?

    /**
     * Lo que dura cada audio de [nombres] del ZIP recibido, sin dejar nada guardado. Sin dato (null) si no se puede medir.
     * Un nombre que el ZIP no trae no está en el resultado.
     */
    suspend fun duraciones(nombres: List<String>): Map<String, Duration?>

    /** Vacía el lugar temporal. */
    suspend fun descartarRecibido()

    /**
     * Saca del ZIP recibido los audios de [nombres] y los guarda en una carpeta nueva. Si falla, no deja nada.
     * @throws SinEspacioParaElChat si no entran.
     */
    suspend fun guardarAudios(nombres: List<String>): AudiosGuardados

    /** Borra la carpeta de una Conversación con sus audios. */
    suspend fun borrar(carpeta: String)

    /** Borra las carpetas que no están en [carpetas]: son de una creación que se cortó. */
    suspend fun borrarSalvo(carpetas: Set<String>)
}

/** Un ZIP ya copiado. [archivos] son los nombres de adentro, sin carpetas y en su orden. */
interface ChatRecibido {
    /** El nombre con el que llegó. */
    val nombre: String
    val archivos: List<String>

    suspend fun leerLineas(archivo: String, alLeer: (String) -> Unit)
}

/** [audios]: por su nombre en el ZIP. */
data class AudiosGuardados(val carpeta: String, val audios: Map<String, AudioGuardado>)

data class AudioGuardado(val ruta: String, val duracion: Duration?)

class SinEspacioParaElChat : IOException("No hay lugar para el chat")