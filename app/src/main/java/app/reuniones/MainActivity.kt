package app.reuniones

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import app.reuniones.ui.Llegada
import app.reuniones.ui.theme.Pizarra
import app.reuniones.reuniones.Tema
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.produceState
import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.lifecycleScope
import app.reuniones.claves.Ajustes
import app.reuniones.conversaciones.ChatEnLaHoja
import app.reuniones.conversaciones.Conversaciones
import app.reuniones.datos.ChatDeUri
import app.reuniones.reuniones.TareaAbiertaDeConversacion
import app.reuniones.reuniones.TareaAbiertaDeReunion
import app.reuniones.reuniones.juntarFilas
import app.reuniones.reuniones.juntarTareas
import app.reuniones.ui.conversacion.CargarHoja
import app.reuniones.ui.conversacion.CompartirHoja
import app.reuniones.ui.conversacion.PasoDeCarga
import app.reuniones.ui.conversacion.PasosDeWhatsAppHoja
import app.reuniones.conversaciones.appDeWhatsAppInstalada
import app.reuniones.ui.conversacion.ConversacionScreen
import app.reuniones.ui.conversacion.LocalReintentoDeAudios
import app.reuniones.ui.conversacion.ComplementosDeConversacion
import app.reuniones.conversaciones.EstadisticasDeConversacion
import app.reuniones.conversaciones.falloUnReintento
import app.reuniones.conversaciones.mas
import kotlinx.coroutines.flow.combine
import app.reuniones.ui.conversacion.LocalReproduccionDeAudios
import app.reuniones.ui.conversacion.ReintentoDeAudios
import app.reuniones.ui.conversacion.ReproduccionDeAudios
import app.reuniones.datos.AlmacenDeClavesInvalidasPreferencias
import app.reuniones.datos.EstadoDeLaBase
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.grabacion.AudioDeUri
import app.reuniones.grabacion.ServicioGrabacion
import app.reuniones.reuniones.EstadoPermiso
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.Reuniones
import app.reuniones.ui.BaseSinActualizarScreen
import app.reuniones.ui.TranscribirDialog
import app.reuniones.ui.ajustes.AjustesScreen
import app.reuniones.ui.permisos.AntesDeGrabarScreen
import app.reuniones.reuniones.AccionDePermiso
import app.reuniones.reuniones.AntesDeGrabar
import app.reuniones.reuniones.estadoDelPermiso
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.reuniones.ui.grabando.BARRAS_DEL_MEDIDOR
import app.reuniones.ui.grabando.GrabandoScreen
import app.reuniones.ui.lista.ListaScreen
import app.reuniones.ui.reunion.Reproduccion
import app.reuniones.ui.reunion.ReunionScreen
import app.reuniones.ui.theme.ReunionesTheme
import kotlinx.coroutines.CancellationException
import java.time.Duration
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val app get() = application as ReunionesApp

    /** Solo con la base lista: antes, la app no muestra ninguna pantalla que la use. */
    private val reuniones: Reuniones by lazy { app.reuniones }
    private val ajustes by lazy { Ajustes((application as ReunionesApp).claves, AlmacenDeClavesInvalidasPreferencias(this)) }
    private val preferenciaDeTema by lazy { (application as ReunionesApp).tema }
    private val reproduccion: Reproduccion by viewModels()
    private val reproduccionDeAudios: ReproduccionDeAudios by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Si la app se cerró de golpe en medio de una Grabación, la Reunión sigue con lo grabado.
        lifecycleScope.launch {
            app.estadoDeLaBase.first { it == EstadoDeLaBase.Lista }
            reuniones.recuperarInterrumpidas()
        }
        app.conLasConversaciones { alAbrir(seguirConElChat = savedInstanceState?.getBoolean(CHAT_EN_LA_HOJA) == true) }
        // Al girar la pantalla, el chat de este intent ya se recibió.
        if (savedInstanceState == null) recibirChat(intent)
        setContent {
            var tema by remember { mutableStateOf(preferenciaDeTema.actual()) }
            val oscuro = tema.esOscuro(isSystemInDarkTheme())
            // Los íconos de las barras del sistema siguen al Tema elegido en Ajustes, no al del teléfono.
            DisposableEffect(oscuro) {
                enableEdgeToEdge(
                    statusBarStyle = if (oscuro) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (oscuro) {
                        SystemBarStyle.dark(VELO_OSCURO)
                    } else {
                        SystemBarStyle.light(VELO_CLARO, VELO_OSCURO)
                    },
                )
                onDispose {}
            }
            ReunionesTheme(oscuro = oscuro) {
                val estadoDeLaBase by app.estadoDeLaBase.collectAsState()
                when (val base = estadoDeLaBase) {
                    // Dura un instante: solo el fondo, nunca una Lista vacía.
                    EstadoDeLaBase.Preparando -> Box(Modifier.fillMaxSize().background(Pizarra.colores.fondo))
                    is EstadoDeLaBase.NoSePudo -> BaseSinActualizarScreen(base, onReintentar = app::reintentarBase)
                    EstadoDeLaBase.Lista -> AppReuniones(
                        reuniones = reuniones,
                        conversaciones = app.conversaciones,
                        conLasConversaciones = app::conLasConversaciones,
                        enLaHoja = app::enLaHoja,
                        reproduccion = reproduccion,
                        reproduccionDeAudios = reproduccionDeAudios,
                        ajustes = ajustes,
                        tema = tema,
                        onTema = { elegido -> preferenciaDeTema.elegir(elegido); tema = elegido },
                        estadoPermisos = ::estadoPermisos,
                        marcarPedido = ::marcarPedido,
                        iniciar = { ServicioGrabacion.iniciar(this) },
                        terminar = { ServicioGrabacion.terminar(this) },
                        pausar = { ServicioGrabacion.pausar(this) },
                        reanudar = { ServicioGrabacion.reanudar(this) },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        recibirChat(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val chat = if (app.estadoDeLaBase.value == EstadoDeLaBase.Lista) app.conversaciones.enLaHoja.value else null
        outState.putBoolean(CHAT_EN_LA_HOJA, chat is ChatEnLaHoja.Leyendo || chat is ChatEnLaHoja.Leido)
    }

    /** Si el [intent] trae un chat compartido, lo copia ya: no se sabe cuánto dura el permiso para leerlo. */
    private fun recibirChat(intent: Intent) {
        if (intent.action != Intent.ACTION_SEND) return
        // Al volver desde «Recientes», Android repite el intent con el que se abrió la app.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val uri = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        // Un file:// podría apuntar a un archivo privado de esta misma app.
        if (uri.scheme != ContentResolver.SCHEME_CONTENT) return
        app.conLasConversaciones { recibir(ChatDeUri(app, uri)) }
    }

    private val preferencias by lazy { getSharedPreferences("permisos", MODE_PRIVATE) }

    /** Android no dice si un permiso quedó bloqueado: se deduce de que ya se pidió y no se puede volver a pedir. */
    private fun estadoPermiso(permiso: String): EstadoPermiso = estadoDelPermiso(
        concedido = ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED,
        pedidoAntes = preferencias.getBoolean(permiso, false),
        sePuedePedirOtraVez = ActivityCompat.shouldShowRequestPermissionRationale(this, permiso),
    )

    private fun estadoPermisos() = AntesDeGrabar(
        microfono = estadoPermiso(Manifest.permission.RECORD_AUDIO),
        // Antes de Android 13 las notificaciones no piden permiso.
        notificaciones = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            estadoPermiso(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            EstadoPermiso.CONCEDIDO
        },
    )

    private fun marcarPedido(permiso: String) = preferencias.edit().putBoolean(permiso, true).apply()
}

/** Si la hoja «Compartir» estaba abierta cuando Android cerró la app. */
private const val CHAT_EN_LA_HOJA = "chatEnLaHoja"

private const val NINGUNA = -1L

/** Las pantallas de la app. [profundidad] dice hacia dónde se mueve el cambio: más hondo, hacia adelante. */
private sealed class Pantalla(val profundidad: Int) {
    data object Lista : Pantalla(0)
    data object Permisos : Pantalla(1)
    data object Grabando : Pantalla(1)
    data class DeReunion(val id: Long) : Pantalla(1)
    data class DeConversacion(val id: Long) : Pantalla(1)
    data object Ajustes : Pantalla(2)
}

/** Grabando sube desde abajo, donde está el botón Grabar; las demás entran de costado. Volver hace el camino inverso. */
private fun cambioDePantalla(desde: Pantalla, hacia: Pantalla): ContentTransform {
    val sentido = if (hacia.profundidad >= desde.profundidad) 1 else -1
    val entrada = tween<IntOffset>(350, easing = Llegada)
    val salida = tween<IntOffset>(200, easing = Llegada)
    val aparece = fadeIn(tween(250, delayMillis = 50))
    val desaparece = fadeOut(tween(150))
    return if (hacia == Pantalla.Grabando || desde == Pantalla.Grabando) {
        (slideInVertically(entrada) { it / 8 * sentido } + aparece) togetherWith (slideOutVertically(salida) { -it / 8 * sentido } + desaparece)
    } else {
        (slideInHorizontally(entrada) { it / 6 * sentido } + aparece) togetherWith (slideOutHorizontally(salida) { -it / 6 * sentido } + desaparece)
    }
}

/** Velos de la barra de navegación de 3 botones, los mismos que usa enableEdgeToEdge por defecto. */
private val VELO_CLARO = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val VELO_OSCURO = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/** Navegación simple: Lista, Grabando, una Reunión o una Conversación abierta, o Ajustes. La hoja «Compartir» va sobre la Lista. */
@Composable
private fun AppReuniones(
    reuniones: Reuniones,
    conversaciones: Conversaciones,
    conLasConversaciones: (suspend Conversaciones.() -> Unit) -> Unit,
    enLaHoja: (suspend Conversaciones.() -> Unit) -> Unit,
    reproduccion: Reproduccion,
    reproduccionDeAudios: ReproduccionDeAudios,
    ajustes: Ajustes,
    tema: Tema,
    onTema: (Tema) -> Unit,
    estadoPermisos: () -> AntesDeGrabar,
    marcarPedido: (String) -> Unit,
    iniciar: () -> Unit,
    terminar: () -> Unit,
    pausar: () -> Unit,
    reanudar: () -> Unit,
) {
    val filasDeReuniones by remember { reuniones.filas() }.collectAsState(initial = emptyList())
    val filasDeConversaciones by remember { conversaciones.filas() }.collectAsState(initial = emptyList())
    val filas = remember(filasDeReuniones, filasDeConversaciones) { juntarFilas(filasDeReuniones, filasDeConversaciones, ZoneId.systemDefault()) }
    val chatEnLaHoja by conversaciones.enLaHoja.collectAsState()
    val tareasDeReuniones by remember { reuniones.tareasAbiertas() }.collectAsState(initial = emptyList())
    val tareasDeConversaciones by remember { conversaciones.tareasAbiertas() }.collectAsState(initial = emptyList())
    val tareasAbiertas = remember(tareasDeReuniones, tareasDeConversaciones) { juntarTareas(tareasDeReuniones, tareasDeConversaciones, ZoneId.systemDefault()) }
    val avisosDeSaldo by remember { reuniones.avisosDeSaldo() }.collectAsState(initial = emptyList())
    val enCurso by reuniones.enCurso.collectAsState()
    val porConfirmar by reuniones.porConfirmarTranscripcion.collectAsState()
    val pausadaPorLlamada by reuniones.pausadaPorLlamada.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var verGrabando by rememberSaveable { mutableStateOf(false) }
    var abierta by rememberSaveable { mutableLongStateOf(NINGUNA) }
    // Aparte de «abierta»: una Reunión y una Conversación pueden tener el mismo id.
    var conversacionAbierta by rememberSaveable { mutableLongStateOf(NINGUNA) }
    // La Mención tocada en «Tareas abiertas»: la Reunión abierta la atiende y la suelta.
    // Se guarda en milisegundos, como el resto del estado de la pantalla, y se suelta al salir de la Reunión.
    var mencionAlAbrirMs by rememberSaveable { mutableLongStateOf(NINGUNA) }
    var verPermisos by rememberSaveable { mutableStateOf(false) }
    var enAjustes by rememberSaveable { mutableStateOf(false) }
    // La hoja del botón «Cargar»: la pregunta o los pasos para exportar un chat. Y si ya se probó abrir WhatsApp sin tenerlo.
    var cargar by rememberSaveable { mutableStateOf(PasoDeCarga.NINGUNO) }
    var noEstaWhatsApp by rememberSaveable { mutableStateOf(false) }
    // Llegó un chat: la hoja va sobre la Lista. Una Grabación en curso sigue, y se vuelve a ella desde la Lista.
    LaunchedEffect(chatEnLaHoja != null) {
        if (chatEnLaHoja != null) {
            enAjustes = false
            cargar = PasoDeCarga.NINGUNO
            verGrabando = false
            abierta = NINGUNA
            conversacionAbierta = NINGUNA
        }
    }
    LaunchedEffect(chatEnLaHoja) {
        val creada = chatEnLaHoja as? ChatEnLaHoja.Creada ?: return@LaunchedEffect
        conversacionAbierta = creada.id
        conLasConversaciones { cancelar() }
    }
    // El audio de una Reunión sigue al ir a Ajustes y volver; al salir de la Reunión, se corta.
    LaunchedEffect(abierta) {
        if (abierta == NINGUNA) {
            reproduccion.soltar()
            mencionAlAbrirMs = NINGUNA
        } else {
            // No suenan a la vez un audio de una Conversación y una Grabación.
            reproduccionDeAudios.soltar()
        }
    }
    // Lo mismo con los audios de una Conversación: siguen al ir a Ajustes y volver, y se cortan al salir de ella.
    LaunchedEffect(conversacionAbierta) {
        if (conversacionAbierta == NINGUNA) reproduccionDeAudios.soltar() else reproduccion.soltar()
    }
    // Lo que muestran Ajustes y «Antes de grabar». Las claves se vuelven a leer cada vez que algo cambia en Ajustes.
    val modelo by remember { reuniones.estadoDelModelo() }.collectAsState(initial = null)
    var cambiosDeClaves by remember { mutableStateOf(0) }
    val configuracion = remember(cambiosDeClaves, modelo) { ajustes.configuracion(modeloListo = modelo is EstadoDelModelo.Listo) }
    // El tiempo del chip rojo de la Lista, mientras haya una Grabación en curso.
    var tiempoLista by remember { mutableStateOf(Duration.ZERO) }
    LaunchedEffect(enCurso?.id) {
        while (enCurso != null) {
            tiempoLista = reuniones.tiempoGrabado()
            delay(1000)
        }
    }

    val context = LocalContext.current
    var permisos by remember { mutableStateOf(estadoPermisos()) }
    // Al volver de los ajustes del teléfono, o de un diálogo del sistema, se vuelve a leer.
    val ciclo = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(ciclo) {
        val observador = LifecycleEventObserver { _, evento ->
            if (evento == Lifecycle.Event.ON_RESUME) permisos = estadoPermisos()
        }
        ciclo.addObserver(observador)
        onDispose { ciclo.removeObserver(observador) }
    }
    val pedirMicrofono = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        marcarPedido(Manifest.permission.RECORD_AUDIO)
        permisos = estadoPermisos()
    }
    val pedirNotificaciones = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        marcarPedido(Manifest.permission.POST_NOTIFICATIONS)
        permisos = estadoPermisos()
    }
    val abrirAjustesDelSistema = {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
        )
    }
    fun pedir(accion: AccionDePermiso, permiso: String, lanzador: (String) -> Unit) = when (accion) {
        AccionDePermiso.PEDIR -> lanzador(permiso)
        AccionDePermiso.ABRIR_AJUSTES_DEL_SISTEMA -> abrirAjustesDelSistema()
        AccionDePermiso.NINGUNA -> Unit
    }
    val noSeLeyo = stringResource(R.string.cargar_audio_error)
    val elegirAudio = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        // Cancelar el selector no crea nada.
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                abierta = reuniones.cargar(AudioDeUri(context, uri)).id
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // Un archivo roto, sin permiso o que no es audio: no queda nada creado.
                snackbar.showSnackbar(noSeLeyo)
            }
        }
    }

    val grabar = {
        if (permisos.microfono == EstadoPermiso.CONCEDIDO) {
            verPermisos = false
            iniciar()
            verGrabando = true
        } else {
            // Sin micrófono no se puede grabar: se explica en «Antes de grabar».
            verPermisos = true
        }
    }
    // Primer uso: sin Reuniones se muestra sola. Con Reuniones, solo cuando se toca Grabar sin permisos.
    val mostrarPermisos = permisos.hayQueMostrarla && (filas.isEmpty() || verPermisos)

    val pantalla = when {
        enAjustes -> Pantalla.Ajustes
        verGrabando && enCurso != null -> Pantalla.Grabando
        abierta != NINGUNA -> Pantalla.DeReunion(abierta)
        conversacionAbierta != NINGUNA -> Pantalla.DeConversacion(conversacionAbierta)
        mostrarPermisos && enCurso == null -> Pantalla.Permisos
        else -> Pantalla.Lista
    }
    AnimatedContent(
        pantalla,
        Modifier.fillMaxSize().background(Pizarra.colores.fondo),
        transitionSpec = { cambioDePantalla(initialState, targetState) },
        label = "pantalla",
    ) { actual ->
        when (actual) {
            Pantalla.Ajustes -> {
                val estadisticasGlobales by remember { combine(reuniones.estadisticasGlobales(), conversaciones.estadisticasGlobales()) { de, conversadas -> de.mas(conversadas) } }
                    .collectAsState(initial = EstadisticasGlobales())
                AjustesScreen(
                    ajustes = ajustes,
                    configuracion = configuracion,
                    modelo = modelo,
                    avisosDeSaldo = avisosDeSaldo,
                    estadisticas = estadisticasGlobales,
                    tema = tema,
                    onTema = onTema,
                    onVolver = {
                        enAjustes = false
                        // Con una Grabación en curso, Volver lleva a Grabando: Ajustes no la deja sin camino.
                        if (enCurso != null) verGrabando = true
                        // Una Reunión que falló por falta de clave solo ofrece «Ir a Ajustes»: al volver con esa clave, sigue sola.
                        val id = abierta
                        if (id != NINGUNA) {
                            scope.launch { reuniones.reintentarSiFaltabaLaClave(id, configuracion) }
                        }
                        // Lo mismo con una Conversación: al volver con la clave puesta, sigue sola.
                        val conversacion = conversacionAbierta
                        if (conversacion != NINGUNA) {
                            conLasConversaciones { reintentarSiFaltabaLaClave(conversacion, configuracion) }
                        }
                    },
                    onCambio = { cambiosDeClaves++ },
                )
            }
            Pantalla.Grabando -> {
                var tiempo by remember { mutableStateOf(Duration.ZERO) }
                var guardadoHace by remember { mutableStateOf<Duration?>(null) }
                var niveles by remember { mutableStateOf(emptyList<Float>()) }
                LaunchedEffect(Unit) {
                    // Al terminar, la pantalla se va con el último tiempo puesto.
                    while (enCurso != null) {
                        tiempo = reuniones.tiempoGrabado()
                        guardadoHace = reuniones.guardadoHace()
                        niveles = (niveles + reuniones.nivelDeSonido()).takeLast(BARRAS_DEL_MEDIDOR)
                        delay(100)
                    }
                }
                BackHandler { verGrabando = false }
                GrabandoScreen(
                    tiempo = tiempo,
                    pausada = enCurso?.estado == EstadoReunion.PAUSADA,
                    porLlamada = pausadaPorLlamada,
                    niveles = niveles,
                    guardadoHace = guardadoHace,
                    onPausar = pausar,
                    onSeguir = reanudar,
                    onTerminar = {
                        terminar()
                        verGrabando = false
                    },
                    onVolver = { verGrabando = false },
                )
            }
            is Pantalla.DeReunion -> {
                // El id sale de la pantalla y no de «abierta»: al salir, la Reunión se sigue viendo mientras se va.
                val id = actual.id
                val reunion by remember(id) { reuniones.reunion(id) }.collectAsState(initial = null)
                val transcripcion by remember(id) { reuniones.transcripcion(id) }.collectAsState(initial = null)
                val resumen by remember(id) { reuniones.resumen(id) }.collectAsState(initial = null)
                val nombres by remember(id) { reuniones.nombresHablantes(id) }.collectAsState(initial = emptyMap())
                val nombresParaElegir by remember(id) { reuniones.nombresParaElegir(id) }.collectAsState(initial = emptyList())
                val estadisticas by remember(id) { reuniones.estadisticas(id) }.collectAsState(initial = Estadisticas())
                val avance by remember(id) { reuniones.avance(id) }.collectAsState(initial = null)
                val descargaDelModelo by remember(id) { reuniones.descargaQueEspera(id) }.collectAsState(initial = null)
                // Se vuelve a calcular cuando cambia lo que decide si se puede rehacer o qué se pierde.
                val avisoDeRehacer by produceState<AvisoDeRehacer?>(null, id, reunion?.estado, resumen, transcripcion) {
                    value = reuniones.avisoDeRehacer(id)
                }
                val avisoDeLaNube by produceState<AvisoDeTranscribirEnLaNube?>(null, id, reunion?.estado, reunion?.forma, resumen) {
                    value = reuniones.avisoDeTranscribirEnLaNube(id)
                }
                BackHandler { abierta = NINGUNA }
                reunion?.let {
                    ReunionScreen(
                        reunion = it,
                        transcripcion = transcripcion,
                        resumen = resumen,
                        nombres = nombres,
                        nombresParaElegir = nombresParaElegir,
                        estadisticas = estadisticas,
                        avance = avance,
                        descargaDelModelo = descargaDelModelo,
                        onCambiarTitulo = { titulo -> scope.launch { reuniones.cambiarTitulo(it.id, titulo) } },
                        onNombrarHablante = { hablante, nombre, todasSusVoces -> scope.launch { reuniones.nombrarHablante(it.id, hablante, nombre, todasSusVoces) } },
                        onVolver = { abierta = NINGUNA },
                        onAjustes = { enAjustes = true },
                        onReintentar = { scope.launch { reuniones.reintentar(it.id) } },
                        onTranscribir = { scope.launch { reuniones.preguntarSiTranscribir(it.id) } },
                        avisoDeRehacer = avisoDeRehacer,
                        onRehacerResumen = { scope.launch { reuniones.rehacerResumen(it.id) } },
                        avisoDeTranscribirEnLaNube = avisoDeLaNube,
                        onTranscribirEnLaNube = { scope.launch { reuniones.transcribirEnLaNube(it.id) } },
                        onMarcarTarea = { indice, tarea, hecha -> scope.launch { reuniones.marcarTarea(it.id, indice, tarea, hecha) } },
                        reproduccion = reproduccion,
                        mencionInicial = if (mencionAlAbrirMs == NINGUNA) null else Mencion(Duration.ofMillis(mencionAlAbrirMs)),
                        onMencionAtendida = { mencionAlAbrirMs = NINGUNA },
                        onBorrarGrabacion = { scope.launch { reuniones.borrarGrabacion(it.id) } },
                        onBorrarReunion = {
                            abierta = NINGUNA
                            scope.launch { reuniones.borrar(it.id) }
                        },
                    )
                }
            }
            is Pantalla.DeConversacion -> {
                val id = actual.id
                val conversacion by remember(id) { conversaciones.conversacion(id) }.collectAsState(initial = null)
                val mensajes by remember(id) { conversaciones.mensajes(id) }.collectAsState(initial = emptyList())
                val resumenDeConversacion by remember(id) { conversaciones.resumen(id) }.collectAsState(initial = null)
                val nombresDeAutores by remember(id) { conversaciones.nombresParaElegir(id) }.collectAsState(initial = emptyList())
                val avanceDeAudios by remember(id) { conversaciones.avance(id) }.collectAsState(initial = null)
                val ofrecerRehacer by remember(id) { conversaciones.ofrecerRehacer(id) }.collectAsState(initial = false)
                val fallasAlReintentar by remember(id) { conversaciones.fallasAlReintentar(id) }.collectAsState(initial = emptyMap())
                val estadisticasDeConversacion by remember(id) { conversaciones.estadisticas(id) }.collectAsState(initial = EstadisticasDeConversacion())
                // Se vuelven a calcular cuando cambia lo que decide si se puede, o qué se pierde.
                val avisoDeRehacerConversacion by produceState<AvisoDeRehacer?>(null, id, conversacion?.estado, conversacion?.error, resumenDeConversacion, mensajes) {
                    value = conversaciones.avisoDeRehacer(id)
                }
                val avisoDeLaNubeConversacion by produceState<AvisoDeTranscribirEnLaNube?>(null, id, conversacion?.estado, conversacion?.error, conversacion?.forma, resumenDeConversacion, mensajes) {
                    value = conversaciones.avisoDeTranscribirEnLaNube(id)
                }
                val permisoDeAudios by remember(id) { conversaciones.permisoDeAudios(id) }.collectAsState(initial = null)
                val avisoDeBorrarAudios by remember(id) { conversaciones.avisoDeBorrarAudios(id) }.collectAsState(initial = null)
                val descargaDeConversacion by remember(id) { conversaciones.descargaQueEspera(id) }.collectAsState(initial = null)
                BackHandler { conversacionAbierta = NINGUNA }
                conversacion?.let {
                  CompositionLocalProvider(
                      LocalReproduccionDeAudios provides reproduccionDeAudios,
                      LocalReintentoDeAudios provides ReintentoDeAudios(
                          puedeReintentar = it.estado == EstadoReunion.LISTA && it.forma != null && mensajes.any { m -> m.audio?.ruta != null },
                          onReintentar = { numero -> conLasConversaciones { reintentarAudio(id, numero) } },
                          ofrecerRehacer = ofrecerRehacer && it.estado == EstadoReunion.LISTA,
                          freno = it.error.takeIf { _ -> it.falloUnReintento },
                          fallas = fallasAlReintentar,
                      ),
                  ) {
                    ConversacionScreen(
                        conversacion = it,
                        mensajes = mensajes,
                        resumen = resumenDeConversacion,
                        avance = avanceDeAudios,
                        descargaDelModelo = descargaDeConversacion,
                        onVolver = { conversacionAbierta = NINGUNA },
                        onAjustes = { enAjustes = true },
                        onReintentar = { conLasConversaciones { reintentar(id) } },
                        onMarcarTarea = { indice, tarea, hecha -> conLasConversaciones { marcarTarea(id, indice, hecha, esperada = tarea) } },
                        onCambiarTitulo = { titulo -> conLasConversaciones { cambiarTitulo(id, titulo) } },
                        onNombrarAutor = { autor, nombre, todas -> conLasConversaciones { nombrarAutor(id, autor, nombre, todas) } },
                        nombresParaElegir = nombresDeAutores,
                        complementos = ComplementosDeConversacion(
                            estadisticas = estadisticasDeConversacion,
                            avisoDeRehacer = avisoDeRehacerConversacion,
                            onRehacerResumen = { conLasConversaciones { rehacerResumen(id) } },
                            avisoDeTranscribirEnLaNube = avisoDeLaNubeConversacion,
                            onTranscribirEnLaNube = { conLasConversaciones { transcribirEnLaNube(id) } },
                        ),
                        permisoDeAudios = permisoDeAudios,
                        onTranscribirAudios = { forma -> conLasConversaciones { transcribirLosAudios(id, forma) } },
                        onResumirSoloLosTextos = { conLasConversaciones { resumirSoloLosTextos(id) } },
                        avisoDeBorrarAudios = avisoDeBorrarAudios,
                        onBorrarAudios = {
                            // Antes de borrar los archivos: un audio que suena no puede quedar abierto sobre un archivo que ya no está.
                            reproduccionDeAudios.soltar()
                            conLasConversaciones { borrarLosAudios(id) }
                        },
                        onBorrar = {
                            conversacionAbierta = NINGUNA
                            conLasConversaciones { borrar(id) }
                        },
                    )
                  }
                }
            }
            Pantalla.Permisos -> {
                BackHandler(enabled = filas.isNotEmpty()) { verPermisos = false }
                AntesDeGrabarScreen(
                    estado = permisos,
                    onMicrofono = { pedir(it, Manifest.permission.RECORD_AUDIO, pedirMicrofono::launch) },
                    onNotificaciones = { pedir(it, Manifest.permission.POST_NOTIFICATIONS, pedirNotificaciones::launch) },
                    configuracion = configuracion,
                    onAjustes = { enAjustes = true },
                    onGrabar = grabar,
                    onVolver = if (filas.isNotEmpty()) ({ verPermisos = false }) else null,
                )
            }
            Pantalla.Lista -> ListaScreen(
                filas = filas,
                tareasAbiertas = tareasAbiertas,
                tiempoGrabado = tiempoLista,
                avisosDeSaldo = avisosDeSaldo,
                onMarcarTarea = { tarea ->
                    when (tarea) {
                        is TareaAbiertaDeReunion -> scope.launch { reuniones.marcarTarea(tarea.reunion.id, tarea.indice, tarea.tarea, hecha = true) }
                        is TareaAbiertaDeConversacion -> conLasConversaciones { marcarTarea(tarea.conversacion.id, tarea.indice, hecha = true, esperada = tarea.tarea) }
                    }
                },
                onAjustes = { enAjustes = true },
                onGrabar = { if (enCurso != null) verGrabando = true else grabar() },
                onCargar = { noEstaWhatsApp = false; cargar = PasoDeCarga.ELEGIR },
                onAbrir = { reunion ->
                    if (enCurso?.id == reunion.id) {
                        verGrabando = true
                    } else if (reunion.estado != EstadoReunion.GRABANDO && reunion.estado != EstadoReunion.PAUSADA) {
                        mencionAlAbrirMs = NINGUNA
                        abierta = reunion.id
                    }
                },
                onAbrirConversacion = { conversacionAbierta = it.id },
                onAbrirMencion = { reunion, mencion ->
                    if (reunion.estado != EstadoReunion.GRABANDO && reunion.estado != EstadoReunion.PAUSADA) {
                        mencionAlAbrirMs = mencion.inicio.toMillis()
                        abierta = reunion.id
                    }
                },
                onReintentar = { reunion -> scope.launch { reuniones.reintentar(reunion.id) } },
                snackbar = snackbar,
            )
        }
    }

    // De a una hoja por vez: primero la pregunta de una Reunión, si está.
    chatEnLaHoja?.takeIf { porConfirmar == null && it !is ChatEnLaHoja.Creada }?.let { chat ->
        CompartirHoja(
            chat,
            onElegir = { enLaHoja { elegirDias(it) } },
            onMoverDesde = { enLaHoja { moverDesde(it) } },
            onMoverHasta = { enLaHoja { moverHasta(it) } },
            onCrear = { enLaHoja { crear() } },
            onCancelar = { conLasConversaciones { cancelar() } },
            onUsarLosDiasQueEntran = { enLaHoja { usarLosDiasQueEntran() } },
            onVerLosPasos = { noEstaWhatsApp = false; cargar = PasoDeCarga.PASOS },
            onElegirForma = { enLaHoja { elegirForma(it) } },
            configuracion = configuracion,
        )
    }

    // La hoja de «Cargar» va sobre la Lista, y cede el lugar a las hojas de un chat o de una pregunta.
    if (chatEnLaHoja == null && porConfirmar == null) {
        when (cargar) {
            PasoDeCarga.NINGUNO -> Unit
            PasoDeCarga.ELEGIR -> CargarHoja(
                onUnAudio = {
                    cargar = PasoDeCarga.NINGUNO
                    elegirAudio.launch(arrayOf("audio/*"))
                },
                onUnChat = { cargar = PasoDeCarga.PASOS },
                onCerrar = { cargar = PasoDeCarga.NINGUNO },
            )
            PasoDeCarga.PASOS -> PasosDeWhatsAppHoja(
                noEstaWhatsApp = noEstaWhatsApp,
                onAbrirWhatsApp = {
                    val paquete = appDeWhatsAppInstalada { context.packageManager.getLaunchIntentForPackage(it) != null }
                    val intent = paquete?.let { context.packageManager.getLaunchIntentForPackage(it) }
                    val abierto = intent != null && try {
                        context.startActivity(intent)
                        true
                    } catch (e: ActivityNotFoundException) {
                        false
                    }
                    if (abierto) cargar = PasoDeCarga.NINGUNO else noEstaWhatsApp = true
                },
                onVolver = { noEstaWhatsApp = false; cargar = PasoDeCarga.ELEGIR },
                onCerrar = { cargar = PasoDeCarga.NINGUNO },
            )
        }
    }

    porConfirmar?.let { pregunta ->
        val id = pregunta.reunion.id
        TranscribirDialog(
            pregunta = pregunta,
            onTranscribir = { forma -> scope.launch { reuniones.transcribir(id, forma) } },
            onAhoraNo = { reuniones.dejarSinTranscribir(id) },
            onDescartar = {
                if (abierta == id) abierta = NINGUNA
                scope.launch { reuniones.descartar(id) }
            },
        )
    }
}
