package app.reuniones.conversaciones

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.time.Duration
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Repositorio de Conversaciones en memoria, para los tests. */
class RepositorioDeConversacionesEnMemoria : RepositorioDeConversaciones {
    private val conversaciones = MutableStateFlow<Map<Long, Conversacion>>(emptyMap())
    private val mensajes = MutableStateFlow<Map<Long, List<Mensaje>>>(emptyMap())
    private var ultimoId = 0L

    /** Si está, crear falla con esto. */
    var falla: Exception? = null

    override fun observarTodas(): Flow<List<Conversacion>> = conversaciones.map { it.values.toList() }

    override suspend fun crear(conversacion: Conversacion, mensajes: List<Mensaje>): Long {
        falla?.let { throw it }
        val id = ++ultimoId
        this.mensajes.update { it + (id to mensajes) }
        conversaciones.update { it + (id to conversacion.copy(id = id)) }
        return id
    }

    override suspend fun buscar(id: Long): Conversacion? = conversaciones.value[id]

    override fun observarMensajes(conversacionId: Long): Flow<List<Mensaje>> = mensajes.map { it[conversacionId].orEmpty() }

    override suspend fun borrar(id: Long) {
        conversaciones.update { it - id }
        mensajes.update { it - id }
    }
}

/**
 * Un chat exportado inventado. [adjuntos] son los nombres de los otros archivos del ZIP.
 * [texto] null es un ZIP sin chat.
 */
class ChatInventado(
    val texto: String?,
    val adjuntos: List<String> = emptyList(),
    override val nombre: String = "Chat de WhatsApp con Club Inventado.zip",
    val archivoDeTexto: String = "Chat de WhatsApp con Club Inventado.txt",
) : ChatCompartido {
    private val zip by lazy {
        ByteArrayOutputStream().also { salida ->
            ZipOutputStream(salida).use { zip ->
                fun agregar(nombre: String, contenido: String) {
                    zip.putNextEntry(ZipEntry(nombre))
                    zip.write(contenido.toByteArray())
                    zip.closeEntry()
                }
                texto?.let { agregar(archivoDeTexto, it) }
                adjuntos.forEach { agregar(it, "contenido de $it") }
            }
        }.toByteArray()
    }
    override val bytes: Long get() = zip.size.toLong()
    override fun abrir(): InputStream = ByteArrayInputStream(zip)
}

/** Los archivos de los chats en memoria. Cada audio dura [duracion]. */
class ArchivosDeChatsEnMemoria : ArchivosDeChats {
    var duracion: Duration? = Duration.ofSeconds(30)

    /** Se llama en medio de la copia del ZIP: sirve para dejarla a mitad de camino o para que falle. */
    var alRecibir: suspend () -> Unit = {}

    /** Se llama con los audios ya en su carpeta y antes de devolverlos. */
    var alGuardar: suspend () -> Unit = {}

    /** Lo que dura cada audio por su nombre en el ZIP; los que no están duran [duracion]. */
    val duracionesPorNombre = mutableMapOf<String, Duration?>()

    /** El ZIP que está en el lugar temporal. */
    var temporal: ChatInventado? = null

    /** Los nombres en el ZIP de los audios de cada carpeta. */
    val carpetas = mutableMapOf<String, List<String>>()
    private var ultima = 0

    override suspend fun recibir(chat: ChatCompartido) {
        alRecibir()
        temporal = chat as ChatInventado
    }

    override suspend fun recibido(): ChatRecibido? = temporal?.let { chat ->
        object : ChatRecibido {
            override val nombre = chat.nombre
            override val archivos = listOfNotNull(chat.archivoDeTexto.takeIf { chat.texto != null }) + chat.adjuntos
            override suspend fun leerLineas(archivo: String, alLeer: (String) -> Unit) {
                if (archivo != chat.archivoDeTexto) throw IOException("No es el chat")
                chat.texto!!.lines().forEach(alLeer)
            }
        }
    }

    override suspend fun duraciones(nombres: List<String>): Map<String, Duration?> {
        val trae = temporal?.adjuntos.orEmpty().toSet()
        return nombres.filter { it in trae }.associateWith { if (it in duracionesPorNombre) duracionesPorNombre[it] else duracion }
    }

    override suspend fun descartarRecibido() {
        temporal = null
    }

    override suspend fun guardarAudios(nombres: List<String>): AudiosGuardados {
        val carpeta = "carpeta-${++ultima}"
        if (nombres.isNotEmpty()) carpetas[carpeta] = nombres
        alGuardar()
        return AudiosGuardados(carpeta, nombres.associateWith { AudioGuardado("$carpeta/$it", duracion) })
    }

    override suspend fun borrar(carpeta: String) {
        carpetas -= carpeta
    }

    override suspend fun borrarSalvo(carpetas: Set<String>) {
        this.carpetas.keys.retainAll(carpetas)
    }
}

/** La hoja de un chat recién leído, con el último día elegido y su cuenta. Las otras opciones valen lo mismo que ese día. */
fun hojaDeUnDia(nombre: String, dia: LocalDate, mensajes: Int, audios: Int = 0, minutos: Int = 0, noLlegaron: Int = 0, sinAudios: Boolean = true): ChatEnLaHoja.Leido {
    val cuenta = CuentaDeDias(mensajes, audios, minutos, noLlegaron)
    return ChatEnLaHoja.Leido(
        nombre, primerDia = dia, ultimoDia = dia, opcion = OpcionDeDias.ULTIMO_DIA, desde = dia, hasta = dia, cuenta = cuenta,
        opciones = OpcionDeDias.entries.filter { it != OpcionDeDias.OTROS }.associateWith { cuenta }, sinAudios = sinAudios,
    )
}

/** Comparte [chat], crea la Conversación con el último día y cierra la hoja. Devuelve su id. */
suspend fun Conversaciones.crearDe(chat: ChatCompartido): Long {
    recibir(chat)
    crear()
    return (enLaHoja.value as ChatEnLaHoja.Creada).id.also { cancelar() }
}