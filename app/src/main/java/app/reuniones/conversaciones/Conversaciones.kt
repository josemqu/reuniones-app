package app.reuniones.conversaciones

import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.filaDeLista
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** En qué está el chat que se está compartiendo. Es lo que muestra la hoja «Compartir». */
sealed interface ChatEnLaHoja {
    data object Leyendo : ChatEnLaHoja

    /** El chat se leyó. [dia] es el último con mensajes, el que se va a guardar; las cuentas son de ese día. */
    data class Leido(
        val nombre: String,
        val dia: LocalDate,
        val mensajes: Int,
        val audios: Int,
        /** El usuario ya tocó «Crear Conversación». */
        val creando: Boolean = false,
    ) : ChatEnLaHoja

    /** No quedó nada guardado. */
    data class NoSePudo(val motivo: Motivo) : ChatEnLaHoja

    /** Ya está la Conversación. La pantalla la abre y llama a [Conversaciones.cancelar] para cerrar la hoja. */
    data class Creada(val id: Long) : ChatEnLaHoja

    enum class Motivo { FORMATO_DESCONOCIDO, FALTA_ESPACIO }
}

/**
 * Las Conversaciones de WhatsApp. No sabe de Android.
 * Recibe el ZIP de un chat, lo lee, y guarda los días elegidos en un [RepositorioDeConversaciones] y sus audios en [ArchivosDeChats].
 *
 * Hay un solo chat en la hoja por vez, y vive acá y no en la pantalla: girar el teléfono o cambiar de app no lo pierde.
 */
class Conversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val archivos: ArchivosDeChats,
) {
    private val _enLaHoja = MutableStateFlow<ChatEnLaHoja?>(null)

    /** El chat que se está compartiendo. Vacío (null) si la hoja no está. */
    val enLaHoja: StateFlow<ChatEnLaHoja?> = _enLaHoja.asStateFlow()

    /** Cuida [trabajo], [leido] y [limpio]. */
    private val turno = Mutex()

    /** Lo que se está copiando, leyendo o creando. */
    private var trabajo: Job? = null

    @Volatile
    private var leido: ChatLeido? = null
    private var limpio = false

    private class ChatLeido(val nombre: String, val mensajes: List<MensajeLeido>)

    /**
     * La app se abrió. La primera vez borra lo que quedó de una creación que se cortó; después no hace nada.
     * Con [seguirConElChat] (Android cerró la app con la hoja abierta), vuelve a leer el chat que ya estaba copiado.
     */
    suspend fun alAbrir(seguirConElChat: Boolean = false) = trabajar {
        if (limpio) return@trabajar null
        val quedo = seguirConElChat && try {
            archivos.recibido() != null
        } catch (e: IOException) {
            false
        }
        if (!quedo) archivos.descartarRecibido()
        borrarLoQueQuedoAMedias()
        if (quedo) leyendo { leer() } else null
    }

    /** Llegó un chat compartido. Lo copia y lo lee. Reemplaza al que estaba en la hoja, que se borra. Vuelve cuando terminó. */
    suspend fun recibir(chat: ChatCompartido) = trabajar {
        trabajo?.cancelAndJoin()
        archivos.descartarRecibido()
        borrarLoQueQuedoAMedias()
        leyendo {
            archivos.recibir(chat)
            leer()
        }
    }

    /** Crea la Conversación con el último día del chat leído y descarta el resto. Vuelve cuando terminó. */
    suspend fun crear() = trabajar {
        val chat = leido
        val actual = _enLaHoja.value
        // Un segundo toque no crea otra.
        if (chat == null || actual !is ChatEnLaHoja.Leido || actual.creando) return@trabajar null
        _enLaHoja.value = actual.copy(creando = true)
        suspend { guardar(chat, actual.dia..actual.dia) }
    }

    /** Cierra la hoja: para lo que se esté haciendo y borra lo que llegó. Una Conversación ya creada queda. */
    suspend fun cancelar() = turno.withLock {
        trabajo?.cancelAndJoin()
        trabajo = null
        leido = null
        _enLaHoja.value = null
        archivos.descartarRecibido()
    }

    /** Las filas de la Lista, de la más nueva a la más vieja por su último mensaje. */
    fun filas(): Flow<List<FilaDeConversacion>> = repositorio.observarTodas().map { todas ->
        todas.sortedByDescending { it.ultimoMensaje }.map(::filaDeLista)
    }

    /** Una Conversación por su id. Vacío si no existe. */
    fun conversacion(id: Long): Flow<Conversacion?> =
        repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } }

    /** Los mensajes de una Conversación, en el orden del chat. */
    fun mensajes(id: Long): Flow<List<Mensaje>> = repositorio.observarMensajes(id)

    /** Borra la Conversación entera, con sus audios. */
    suspend fun borrar(id: Long) {
        val conversacion = repositorio.buscar(id) ?: return
        // Primero los audios: si se corta acá, la Conversación sigue en la Lista y se puede volver a borrar.
        archivos.borrar(conversacion.carpeta)
        repositorio.borrar(id)
    }

    /**
     * Prepara un trabajo con el turno tomado, lo larga y espera a que termine sin el turno, así [cancelar] puede pararlo.
     * [preparar] da null si no hay nada que hacer.
     */
    private suspend fun trabajar(preparar: suspend () -> (suspend () -> Unit)?): Unit = coroutineScope {
        val nuevo = turno.withLock {
            preparar()?.let { hacer -> launch { intentar(hacer) }.also { trabajo = it } }
        }
        nuevo?.join()
    }

    private fun leyendo(hacer: suspend () -> Unit): suspend () -> Unit {
        leido = null
        _enLaHoja.value = ChatEnLaHoja.Leyendo
        return hacer
    }

    private suspend fun intentar(hacer: suspend () -> Unit) {
        val motivo = try {
            return hacer()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SinEspacioParaElChat) {
            ChatEnLaHoja.Motivo.FALTA_ESPACIO
        } catch (e: Exception) {
            ChatEnLaHoja.Motivo.FORMATO_DESCONOCIDO
        }
        leido = null
        archivos.descartarRecibido()
        _enLaHoja.value = ChatEnLaHoja.NoSePudo(motivo)
    }

    /** Solo antes de crear la primera de esta apertura: una carpeta sin Conversación es de una creación que se cortó. */
    private suspend fun borrarLoQueQuedoAMedias() {
        if (limpio) return
        archivos.borrarSalvo(repositorio.observarTodas().first().map { it.carpeta }.toSet())
        limpio = true
    }

    private suspend fun leer() {
        val recibido = archivos.recibido() ?: throw IOException("No llegó el chat")
        val archivo = archivoDelChat(recibido.archivos) ?: throw IOException("El ZIP no trae un chat")
        val contexto = currentCoroutineContext()
        val lector = LectorDeChat()
        recibido.leerLineas(archivo) {
            contexto.ensureActive()
            lector.linea(it)
        }
        val mensajes = lector.terminar()
        // Un chat que solo tiene avisos de WhatsApp tampoco sirve: no hay nada para guardar.
        val dia = mensajes.maxOfOrNull { it.fecha.toLocalDate() } ?: throw IOException("Ninguna línea es un mensaje")
        val nombre = nombreDelChat(texto = archivo, zip = recibido.nombre)
        val delDia = mensajes.filter { it.fecha.toLocalDate() == dia }
        contexto.ensureActive()
        leido = ChatLeido(nombre, mensajes)
        _enLaHoja.value = ChatEnLaHoja.Leido(nombre, dia, delDia.size, delDia.count { it.tipo == TipoDeMensaje.AUDIO })
    }

    private suspend fun guardar(chat: ChatLeido, dias: ClosedRange<LocalDate>) {
        val elegidos = chat.mensajes.filter { it.fecha.toLocalDate() in dias }
        val recibido = archivos.recibido() ?: throw IOException("El chat ya no está")
        val queLlegaron = recibido.archivos.toSet()
        val guardados = archivos.guardarAudios(
            elegidos.filter { it.tipo == TipoDeMensaje.AUDIO }.mapNotNull { it.archivo }.distinct().filter { it in queLlegaron },
        )
        var creada = false
        try {
            val autores = elegidos.map { it.autor }.distinct().mapIndexed { i, nombre -> Autor(i + 1, nombre) }
            val numeros = autores.associate { it.nombreDeWhatsApp to it.numero }
            val mensajes = elegidos.mapIndexed { i, m ->
                Mensaje(i + 1, numeros.getValue(m.autor), m.fecha, m.tipo, m.texto, m.audio(guardados))
            }
            val conversacion = Conversacion(
                id = 0,
                nombreDelChat = chat.nombre,
                autores = autores,
                primerMensaje = mensajes.minOf { it.fecha },
                ultimoMensaje = mensajes.maxOf { it.fecha },
                cantidadDeMensajes = mensajes.size,
                cantidadDeAudios = mensajes.count { it.tipo == TipoDeMensaje.AUDIO },
                carpeta = guardados.carpeta,
                estado = if (guardados.audios.isEmpty()) EstadoReunion.LISTA else EstadoReunion.SIN_TRANSCRIBIR,
            )
            // Guardarla no se corta a la mitad: o queda entera, o no queda.
            withContext(NonCancellable) {
                val id = repositorio.crear(conversacion, mensajes)
                creada = true
                leido = null
                _enLaHoja.value = ChatEnLaHoja.Creada(id)
                archivos.descartarRecibido()
            }
        } finally {
            if (!creada) withContext(NonCancellable) { archivos.borrar(guardados.carpeta) }
        }
    }

    private fun MensajeLeido.audio(guardados: AudiosGuardados): Audio? {
        if (tipo != TipoDeMensaje.AUDIO) return null
        val guardado = guardados.audios[archivo] ?: return Audio(EstadoDeAudio.NO_LLEGO)
        return Audio(EstadoDeAudio.PENDIENTE, guardado.ruta, guardado.duracion)
    }
}
