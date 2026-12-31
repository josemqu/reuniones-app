package app.reuniones.conversaciones

import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Punto
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Resumida
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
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

    override suspend fun mensajes(conversacionId: Long): List<Mensaje> = mensajes.value[conversacionId].orEmpty()

    /** Cuántas veces se escribió algo de una Conversación o de sus audios: cada una es un lugar donde un corte puede dejarla a medias. */
    var escrituras = 0

    override suspend fun guardarConAudios(conversacion: Conversacion, audios: Map<Int, Audio>) {
        guardar(conversacion)
        mensajes.update { todos ->
            todos + (conversacion.id to todos[conversacion.id].orEmpty().map { m -> audios[m.numero]?.let { m.copy(audio = it) } ?: m })
        }
    }

    override suspend fun guardar(conversacion: Conversacion) {
        escrituras++
        // Como la base: cambia una Conversación que existe y no crea una que se borró.
        conversaciones.update { if (conversacion.id in it) it + (conversacion.id to conversacion) else it }
    }

    override suspend fun nombrarAutor(conversacionId: Long, numero: Int, nombrePuesto: String?) {
        conversaciones.update { todas ->
            val c = todas[conversacionId] ?: return@update todas
            todas + (conversacionId to c.copy(autores = c.autores.map { if (it.numero == numero) it.copy(nombrePuesto = nombrePuesto) else it }))
        }
    }

    private val resumenes = MutableStateFlow<Map<Long, Resumen>>(emptyMap())
    private val costos = MutableStateFlow<Map<Long, Costo>>(emptyMap())

    override fun observarResumen(conversacionId: Long): Flow<Resumen?> = resumenes.map { it[conversacionId] }

    override suspend fun resumen(conversacionId: Long): Resumen? = resumenes.value[conversacionId]

    override suspend fun guardarResumen(conversacionId: Long, resumen: Resumen) {
        resumenes.update { it + (conversacionId to resumen) }
    }

    override fun observarCosto(conversacionId: Long): Flow<Costo?> = costos.map { it[conversacionId] }

    override suspend fun costo(conversacionId: Long): Costo? = costos.value[conversacionId]

    override suspend fun guardarCosto(conversacionId: Long, costo: Costo) {
        costos.update { it + (conversacionId to costo) }
    }

    override suspend fun guardarAudio(conversacionId: Long, mensaje: Int, audio: Audio, costo: Costo?) {
        escrituras++
        if (mensajes(conversacionId).none { it.numero == mensaje }) return
        mensajes.update { todos ->
            todos + (conversacionId to todos.getValue(conversacionId).map { if (it.numero == mensaje) it.copy(audio = audio) else it })
        }
        if (costo != null) guardarCosto(conversacionId, costo)
    }

    override suspend fun quitarLasRutasDeLosAudios(conversacionId: Long) {
        mensajes.update { todos ->
            val delChat = todos[conversacionId] ?: return@update todos
            todos + (conversacionId to delChat.map { m -> m.audio?.let { m.copy(audio = it.copy(ruta = null)) } ?: m })
        }
    }

    override suspend fun borrar(id: Long) {
        conversaciones.update { it - id }
        mensajes.update { it - id }
        resumenes.update { it - id }
        costos.update { it - id }
    }
}

/** Resumidor de Conversaciones que no llama a Claude: devuelve lo que el test le pide, o falla. */
class ResumidorDeConversacionFalso : ResumidorDeConversacion {
    var resumen = Resumen(
        titulo = "Un título que se ignora",
        temas = listOf("La salida del sábado"),
        decisiones = listOf(Punto("Salen a las 10.", Mencion.deMensaje(2))),
        tareas = listOf(Tarea("Llevar las sillas", "Autor 1", "mañana (31/12)", mencion = Mencion.deMensaje(3))),
        pendientes = listOf(Punto("¿Quién maneja?", Mencion.deMensaje(2))),
    )
    var falla: TipoFallo? = null

    /** El uso que informa un intento fallido, como un servicio que cobra aunque falle. */
    var costoAlFallar: Costo? = null
    var tokensEntrada: Long? = 2_000
    var tokensSalida: Long? = 500

    /** Lo que se le mandó en cada pedido: los mensajes y los días. */
    val pedidos = mutableListOf<Pair<String, String>>()

    /** Las instrucciones de mentira: se suman al pedido completo, para armar un largo justo. */
    var instrucciones = ""

    /** Los mensajes y los días de cada vez que se pidió el pedido completo (la hoja lo mide al elegir días). */
    val medidos = mutableListOf<Pair<String, String>>()

    override fun pedidoCompleto(mensajes: String, dias: String): String {
        medidos += mensajes to dias
        return instrucciones + mensajes + "\n" + dias
    }

    override suspend fun resumirConversacion(mensajes: String, dias: String): Resumida {
        pedidos += mensajes to dias
        falla?.let { throw FalloDeServicio(it, "falla de prueba", costo = costoAlFallar) }
        return Resumida(resumen, tokensEntrada, tokensSalida)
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

/** Comparte [chat], crea la Conversación con el último día y cierra la hoja. Sin [forma], contesta «Ahora no». Devuelve su id. */
suspend fun Conversaciones.crearDe(chat: ChatCompartido, forma: FormaDeTranscripcion? = null): Long {
    recibir(chat)
    elegirForma(forma)
    crear()
    return (enLaHoja.value as ChatEnLaHoja.Creada).id.also { cancelar() }
}