package app.reuniones

import android.app.Application
import app.reuniones.claves.ClavesCifradas
import app.reuniones.claves.Proveedor
import app.reuniones.conversaciones.Conversaciones
import app.reuniones.conversaciones.nombresUsados
import app.reuniones.datos.ArchivosDeChatsEnDisco
import app.reuniones.datos.RepositorioDeConversacionesRoom
import app.reuniones.datos.duracionDeAudio
import app.reuniones.datos.BaseDeDatos
import app.reuniones.datos.EstadoDeLaBase
import app.reuniones.datos.RepositorioRoom
import app.reuniones.grabacion.GrabadorMediaRecorder
import app.reuniones.grabacion.RelojDelSistema
import app.reuniones.procesamiento.ColaWorkManager
import app.reuniones.procesamiento.ProcesarConversacionTrabajo
import app.reuniones.procesamiento.TRABAJO_DE_CONVERSACION
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.datos.AlmacenDeLecturaDeSaldoPreferencias
import app.reuniones.datos.AlmacenDeFormaPreferencias
import app.reuniones.datos.AlmacenDeSinSaldoPreferencias
import app.reuniones.modelo.AlmacenDelModeloEnDisco
import app.reuniones.modelo.DescargadorWorkManager
import app.reuniones.reuniones.AlmacenDelModelo
import app.reuniones.transcripcion.TranscriptorSherpa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import app.reuniones.datos.ClavesDeSaldo
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.saldo.LectorDeSaldoElevenLabs
import app.reuniones.datos.AlmacenDeTemaPreferencias
import app.reuniones.reuniones.PreferenciaDeTema
import app.reuniones.reuniones.Reuniones
import app.reuniones.resumen.ResumidorClaude
import app.reuniones.transcripcion.TranscriptorElevenLabs

/**
 * Arma el núcleo una sola vez; lo comparten la pantalla, el servicio de Grabación y el procesamiento.
 * Los tres esperan a que la base esté lista ([prepararBase]) antes de usar [reuniones].
 */
class ReunionesApp : Application() {
    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val preparacion by lazy { BaseDeDatos.preparacion(this) }

    val estadoDeLaBase: StateFlow<EstadoDeLaBase> get() = preparacion.estado

    override fun onCreate() {
        super.onCreate()
        alcance.launch {
            // También si la base falló al abrir y anduvo recién con «Reintentar».
            preparacion.cuandoEsteLista {
                conversaciones.recuperarInterrumpidas()
                // Al terminar o fallar la descarga del Modelo, lo que lo esperaba sigue solo o muestra el error.
                launch { reuniones.vigilarLaDescarga() }
                launch { conversaciones.vigilarLaDescarga() }
            }
        }
    }

    /** Espera a que la base esté abierta y actualizada. Da false si no se pudo: entonces [reuniones] no se puede usar. */
    suspend fun prepararBase(): Boolean = preparacion.preparar()

    /** El usuario tocó Reintentar en la pantalla de la base. */
    fun reintentarBase() {
        alcance.launch { preparacion.reintentar() }
    }

    /** Las claves de los servicios. Una sola instancia: la usan Ajustes y el procesamiento. */
    val claves: ClavesCifradas by lazy { ClavesCifradas(this) }

    /** El Tema elegido (Sistema, Claro u Oscuro). */
    val tema: PreferenciaDeTema by lazy { PreferenciaDeTema(AlmacenDeTemaPreferencias(this)) }

    /** El Saldo de ElevenLabs. Una sola instancia: la usan Ajustes, la Lista y el procesamiento. */
    val consultaDeSaldo: ConsultaDeSaldo by lazy {
        ConsultaDeSaldo(
            lector = LectorDeSaldoElevenLabs(clave = { claves.leer(Proveedor.ELEVENLABS) }),
            almacen = AlmacenDeLecturaDeSaldoPreferencias(this),
            reloj = RelojDelSistema,
            sinSaldo = AlmacenDeSinSaldoPreferencias(this, clave = ClavesDeSaldo.ELEVENLABS_SIN_SALDO),
        )
    }

    /** La marca «Sin Saldo» de Anthropic: la comparten las Reuniones y las Conversaciones, y la lee el aviso de la Lista. */
    private val sinSaldoDeAnthropic: SinSaldoDeAnthropic by lazy { SinSaldoDeAnthropic(AlmacenDeSinSaldoPreferencias(this)) }

    /** Claude. Una sola instancia: resume Reuniones y Conversaciones. */
    private val resumidor: ResumidorClaude by lazy { ResumidorClaude(clave = { claves.leer(Proveedor.ANTHROPIC) }) }

    /** ElevenLabs. Una sola instancia: transcribe Reuniones y los audios de las Conversaciones. */
    private val transcriptor by lazy { TranscriptorElevenLabs(clave = { claves.leer(Proveedor.ELEVENLABS) }) }

    /** Los archivos del modelo de la Transcripción en el teléfono: los usan la descarga, Ajustes y el transcriptor. */
    private val almacenDelModelo: AlmacenDelModelo by lazy { AlmacenDelModeloEnDisco(this) }

    private val transcriptorEnElTelefono by lazy { TranscriptorSherpa(this, almacenDelModelo) }
    private val descargador by lazy { DescargadorWorkManager(this) }
    private val almacenDeForma by lazy { AlmacenDeFormaPreferencias(this) }

    /** Solo con la base lista (ver [prepararBase]). Si no, falla en lugar de abrirla por su cuenta. */
    val reuniones: Reuniones by lazy {
        val base = checkNotNull(preparacion.base) { "La base todavía no está lista" }
        Reuniones(
            repositorio = RepositorioRoom(base.reuniones(), base.transcripciones(), base.resumenes(), base.hablantes(), base.costos()),
            grabador = GrabadorMediaRecorder(this),
            reloj = RelojDelSistema,
            transcriptor = transcriptor,
            resumidor = resumidor,
            cola = ColaWorkManager(this),
            marcaDeAnthropic = sinSaldoDeAnthropic,
            consultaDeSaldo = consultaDeSaldo,
            transcriptorEnElTelefono = transcriptorEnElTelefono,
            almacenDelModelo = almacenDelModelo,
            almacenDeForma = almacenDeForma,
            descargador = descargador,
            nombresDeConversaciones = repositorioDeConversaciones.observarTodas().map(::nombresUsados),
        )
    }

    /** Las Conversaciones de WhatsApp. Solo con la base lista, igual que [reuniones]. */
    val conversaciones: Conversaciones by lazy {
        val base = checkNotNull(preparacion.base) { "La base todavía no está lista" }
        Conversaciones(
            repositorio = repositorioDeConversaciones,
            archivos = ArchivosDeChatsEnDisco(
                temporal = File(filesDir, "chat-recibido"),
                conversaciones = File(filesDir, "conversaciones"),
                duracion = ::duracionDeAudio,
            ),
            resumidor = resumidor,
            cola = ColaWorkManager(this, prefijo = TRABAJO_DE_CONVERSACION, trabajo = ProcesarConversacionTrabajo::class.java),
            marcaDeAnthropic = sinSaldoDeAnthropic,
            reloj = RelojDelSistema,
            nombresDeReuniones = reuniones.nombresUsados(),
            transcriptor = transcriptor,
            transcriptorEnElTelefono = transcriptorEnElTelefono,
            almacenDelModelo = almacenDelModelo,
            descargador = descargador,
            almacenDeForma = almacenDeForma,
            consultaDeSaldo = consultaDeSaldo,
        )
    }

    /** Las Conversaciones en la base: las comparten [conversaciones] y los nombres que ofrecen las Reuniones. */
    private val repositorioDeConversaciones: RepositorioDeConversacionesRoom by lazy {
        RepositorioDeConversacionesRoom(checkNotNull(preparacion.base) { "La base todavía no está lista" }.conversaciones())
    }

    /** De a uno y en el orden en que se piden. */
    private val enOrden = Dispatchers.Default.limitedParallelism(1)

    /**
     * Lo que se toca en la hoja «Compartir». Con un chat muy largo, elegir días tarda: va fuera de la pantalla, que no se congela,
     * y en orden, para que «Crear Conversación» use siempre los últimos días elegidos.
     */
    fun enLaHoja(hacer: suspend Conversaciones.() -> Unit) {
        alcance.launch(enOrden) { if (prepararBase()) conversaciones.hacer() }
    }

    /** Hace algo con las Conversaciones que no se corta al girar la pantalla ni al cambiar de app. Espera a que la base esté lista. */
    fun conLasConversaciones(hacer: suspend Conversaciones.() -> Unit) {
        alcance.launch { if (prepararBase()) conversaciones.hacer() }
    }
}
