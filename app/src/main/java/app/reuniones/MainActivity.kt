package app.reuniones

import android.Manifest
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
import androidx.compose.runtime.Composable
import app.reuniones.reuniones.Tema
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
import androidx.lifecycle.lifecycleScope
import app.reuniones.claves.Ajustes
import app.reuniones.grabacion.AudioDeUri
import app.reuniones.grabacion.ServicioGrabacion
import app.reuniones.reuniones.EstadoPermiso
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.Reuniones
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val reuniones: Reuniones by lazy { (application as ReunionesApp).reuniones }
    private val ajustes by lazy { Ajustes((application as ReunionesApp).claves) }
    private val preferenciaDeTema by lazy { (application as ReunionesApp).tema }
    private val reproduccion: Reproduccion by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Si la app se cerró de golpe en medio de una Grabación, la Reunión sigue con lo grabado.
        lifecycleScope.launch { reuniones.recuperarInterrumpidas() }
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
                AppReuniones(
                    reuniones = reuniones,
                    reproduccion = reproduccion,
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

private const val NINGUNA = -1L

/** Velos de la barra de navegación de 3 botones, los mismos que usa enableEdgeToEdge por defecto. */
private val VELO_CLARO = android.graphics.Color.argb(0xe6, 0xFF, 0xFF, 0xFF)
private val VELO_OSCURO = android.graphics.Color.argb(0x80, 0x1b, 0x1b, 0x1b)

/** Navegación simple: Lista, Grabando, una Reunión abierta o Ajustes. */
@Composable
private fun AppReuniones(
    reuniones: Reuniones,
    reproduccion: Reproduccion,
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
    val filas by remember { reuniones.filas() }.collectAsState(initial = emptyList())
    val tareasAbiertas by remember { reuniones.tareasAbiertas() }.collectAsState(initial = emptyList())
    val avisosDeSaldo by remember { reuniones.avisosDeSaldo() }.collectAsState(initial = emptyList())
    val enCurso by reuniones.enCurso.collectAsState()
    val porConfirmar by reuniones.porConfirmarTranscripcion.collectAsState()
    val pausadaPorLlamada by reuniones.pausadaPorLlamada.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var verGrabando by rememberSaveable { mutableStateOf(false) }
    var abierta by rememberSaveable { mutableLongStateOf(NINGUNA) }
    // La Mención tocada en «Tareas abiertas»: la Reunión abierta la atiende y la suelta.
    // Se guarda en milisegundos, como el resto del estado de la pantalla, y se suelta al salir de la Reunión.
    var mencionAlAbrirMs by rememberSaveable { mutableLongStateOf(NINGUNA) }
    var verPermisos by rememberSaveable { mutableStateOf(false) }
    var enAjustes by rememberSaveable { mutableStateOf(false) }
    // El audio de una Reunión sigue al ir a Ajustes y volver; al salir de la Reunión, se corta.
    LaunchedEffect(abierta) {
        if (abierta == NINGUNA) {
            reproduccion.soltar()
            mencionAlAbrirMs = NINGUNA
        }
    }
    // La fila Claves de «Antes de grabar»: se vuelve a leer cada vez que se guarda una clave en Ajustes.
    var clavesListas by remember { mutableStateOf(ajustes.faltantes().isEmpty()) }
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

    when {
        enAjustes -> {
            val estadisticasGlobales by remember { reuniones.estadisticasGlobales() }.collectAsState(initial = EstadisticasGlobales())
            AjustesScreen(
                ajustes = ajustes,
                anthropicSinSaldo = reuniones.anthropicSinSaldo(),
                estadisticas = estadisticasGlobales,
                tema = tema,
                onTema = onTema,
                onVolver = {
                    enAjustes = false
                    // Con una Grabación en curso, Volver lleva a Grabando: Ajustes no la deja sin camino.
                    if (enCurso != null) verGrabando = true
                    // Una Reunión que falló por falta de clave solo ofrece «Ir a Ajustes»: al volver con las claves, sigue sola.
                    val id = abierta
                    if (id != NINGUNA && ajustes.faltantes().isEmpty()) {
                        scope.launch { reuniones.reintentarSiFaltabaLaClave(id) }
                    }
                },
                onCambio = { clavesListas = ajustes.faltantes().isEmpty() },
            )
        }
        verGrabando && enCurso != null -> {
            var tiempo by remember { mutableStateOf(Duration.ZERO) }
            var guardadoHace by remember { mutableStateOf<Duration?>(null) }
            var niveles by remember { mutableStateOf(emptyList<Float>()) }
            LaunchedEffect(Unit) {
                while (true) {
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
        abierta != NINGUNA -> {
            val reunion by remember(abierta) { reuniones.reunion(abierta) }.collectAsState(initial = null)
            val transcripcion by remember(abierta) { reuniones.transcripcion(abierta) }.collectAsState(initial = null)
            val resumen by remember(abierta) { reuniones.resumen(abierta) }.collectAsState(initial = null)
            val nombres by remember(abierta) { reuniones.nombresHablantes(abierta) }.collectAsState(initial = emptyMap())
            val nombresParaElegir by remember(abierta) { reuniones.nombresParaElegir(abierta) }.collectAsState(initial = emptyList())
            val estadisticas by remember(abierta) { reuniones.estadisticas(abierta) }.collectAsState(initial = Estadisticas())
            val avance by remember(abierta) { reuniones.avance(abierta) }.collectAsState(initial = null)
            val descargaDelModelo by remember(abierta) { reuniones.descargaQueEspera(abierta) }.collectAsState(initial = null)
            // Se vuelve a calcular cuando cambia lo que decide si se puede rehacer o qué se pierde.
            val avisoDeRehacer by produceState<AvisoDeRehacer?>(null, abierta, reunion?.estado, resumen, transcripcion) {
                value = reuniones.avisoDeRehacer(abierta)
            }
            val avisoDeLaNube by produceState<AvisoDeTranscribirEnLaNube?>(null, abierta, reunion?.estado, reunion?.forma, resumen) {
                value = reuniones.avisoDeTranscribirEnLaNube(abierta)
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
        mostrarPermisos && enCurso == null -> {
            BackHandler(enabled = filas.isNotEmpty()) { verPermisos = false }
            AntesDeGrabarScreen(
                estado = permisos,
                onMicrofono = { pedir(it, Manifest.permission.RECORD_AUDIO, pedirMicrofono::launch) },
                onNotificaciones = { pedir(it, Manifest.permission.POST_NOTIFICATIONS, pedirNotificaciones::launch) },
                clavesListas = clavesListas,
                onAjustes = { enAjustes = true },
                onGrabar = grabar,
                onVolver = if (filas.isNotEmpty()) ({ verPermisos = false }) else null,
            )
        }
        else -> ListaScreen(
            filas = filas,
            tareasAbiertas = tareasAbiertas,
            tiempoGrabado = tiempoLista,
            avisosDeSaldo = avisosDeSaldo,
            onMarcarTarea = { tarea -> scope.launch { reuniones.marcarTarea(tarea.reunion.id, tarea.indice, tarea.tarea, hecha = true) } },
            onAjustes = { enAjustes = true },
            onGrabar = { if (enCurso != null) verGrabando = true else grabar() },
            onCargarAudio = { elegirAudio.launch(arrayOf("audio/*")) },
            onAbrir = { reunion ->
                if (enCurso?.id == reunion.id) {
                    verGrabando = true
                } else if (reunion.estado != EstadoReunion.GRABANDO && reunion.estado != EstadoReunion.PAUSADA) {
                    mencionAlAbrirMs = NINGUNA
                    abierta = reunion.id
                }
            },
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