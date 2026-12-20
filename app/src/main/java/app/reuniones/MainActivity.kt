package app.reuniones

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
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
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.Reuniones
import app.reuniones.ui.DescartarDialog
import app.reuniones.ui.ajustes.AjustesScreen
import app.reuniones.ui.PermisosDialog
import app.reuniones.ui.grabando.BARRAS_DEL_MEDIDOR
import app.reuniones.ui.grabando.GrabandoScreen
import app.reuniones.ui.lista.ListaScreen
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Si la app se cerró de golpe en medio de una Grabación, la Reunión sigue con lo grabado.
        lifecycleScope.launch { reuniones.recuperarInterrumpidas() }
        setContent {
            var tema by remember { mutableStateOf(preferenciaDeTema.actual()) }
            ReunionesTheme(oscuro = tema.esOscuro(isSystemInDarkTheme())) {
                AppReuniones(
                    reuniones = reuniones,
                    ajustes = ajustes,
                    tema = tema,
                    onTema = { elegido -> preferenciaDeTema.elegir(elegido); tema = elegido },
                    tieneMicrofono = { tienePermiso(Manifest.permission.RECORD_AUDIO) },
                    iniciar = { ServicioGrabacion.iniciar(this) },
                    terminar = { ServicioGrabacion.terminar(this) },
                    pausar = { ServicioGrabacion.pausar(this) },
                    reanudar = { ServicioGrabacion.reanudar(this) },
                )
            }
        }
    }

    private fun tienePermiso(permiso: String) =
        ContextCompat.checkSelfPermission(this, permiso) == PackageManager.PERMISSION_GRANTED
}

/** Permisos que pide la app la primera vez que se graba. */
private val PERMISOS = buildList {
    add(Manifest.permission.RECORD_AUDIO)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private const val NINGUNA = -1L

/** Navegación simple: Lista, Grabando, una Reunión abierta o Ajustes. */
@Composable
private fun AppReuniones(
    reuniones: Reuniones,
    ajustes: Ajustes,
    tema: Tema,
    onTema: (Tema) -> Unit,
    tieneMicrofono: () -> Boolean,
    iniciar: () -> Unit,
    terminar: () -> Unit,
    pausar: () -> Unit,
    reanudar: () -> Unit,
) {
    val filas by remember { reuniones.filas() }.collectAsState(initial = emptyList())
    val tareasAbiertas by remember { reuniones.tareasAbiertas() }.collectAsState(initial = emptyList())
    val enCurso by reuniones.enCurso.collectAsState()
    val porConfirmar by reuniones.porConfirmarDescarte.collectAsState()
    val pausadaPorLlamada by reuniones.pausadaPorLlamada.collectAsState()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var verGrabando by rememberSaveable { mutableStateOf(false) }
    var abierta by rememberSaveable { mutableLongStateOf(NINGUNA) }
    var explicarPermisos by rememberSaveable { mutableStateOf(false) }
    var enAjustes by rememberSaveable { mutableStateOf(false) }
    // El tiempo del chip rojo de la Lista, mientras haya una Grabación en curso.
    var tiempoLista by remember { mutableStateOf(Duration.ZERO) }
    LaunchedEffect(enCurso?.id) {
        while (enCurso != null) {
            tiempoLista = reuniones.tiempoGrabado()
            delay(1000)
        }
    }

    val sinMicrofono = stringResource(R.string.permiso_microfono_negado)
    val pedirPermisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { dados ->
        if (dados[Manifest.permission.RECORD_AUDIO] == true) {
            iniciar()
            verGrabando = true
        } else {
            scope.launch { snackbar.showSnackbar(sinMicrofono) }
        }
    }

    val context = LocalContext.current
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
        if (tieneMicrofono()) {
            iniciar()
            verGrabando = true
        } else {
            explicarPermisos = true
        }
    }

    when {
        enAjustes -> {
            AjustesScreen(
                ajustes = ajustes,
                tema = tema,
                onTema = onTema,
                onVolver = { enAjustes = false },
                onCambio = {},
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
            val estadisticas by remember(abierta) { reuniones.estadisticas(abierta) }.collectAsState(initial = Estadisticas())
            BackHandler { abierta = NINGUNA }
            reunion?.let {
                ReunionScreen(
                    reunion = it,
                    transcripcion = transcripcion,
                    resumen = resumen,
                    nombres = nombres,
                    estadisticas = estadisticas,
                    onCambiarTitulo = { titulo -> scope.launch { reuniones.cambiarTitulo(it.id, titulo) } },
                    onNombrarHablante = { hablante, nombre -> scope.launch { reuniones.nombrarHablante(it.id, hablante, nombre) } },
                    onVolver = { abierta = NINGUNA },
                    onAjustes = { enAjustes = true },
                    onReintentar = { scope.launch { reuniones.reintentar(it.id) } },
                    onBorrarGrabacion = { scope.launch { reuniones.borrarGrabacion(it.id) } },
                    onBorrarReunion = {
                        abierta = NINGUNA
                        scope.launch { reuniones.borrar(it.id) }
                    },
                )
            }
        }
        else -> ListaScreen(
            filas = filas,
            tareasAbiertas = tareasAbiertas,
            tiempoGrabado = tiempoLista,
            onMarcarTarea = { abierta -> scope.launch { reuniones.marcarTarea(abierta.reunion.id, abierta.indice, hecha = true) } },
            onAjustes = { enAjustes = true },
            onGrabar = { if (enCurso != null) verGrabando = true else grabar() },
            onCargarAudio = { elegirAudio.launch(arrayOf("audio/*")) },
            onAbrir = { reunion ->
                if (enCurso?.id == reunion.id) {
                    verGrabando = true
                } else if (reunion.estado != EstadoReunion.GRABANDO && reunion.estado != EstadoReunion.PAUSADA) {
                    abierta = reunion.id
                }
            },
            onReintentar = { reunion -> scope.launch { reuniones.reintentar(reunion.id) } },
            snackbar = snackbar,
        )
    }

    if (explicarPermisos) {
        PermisosDialog(
            onPermitir = {
                explicarPermisos = false
                pedirPermisos.launch(PERMISOS)
            },
            onCancelar = { explicarPermisos = false },
        )
    }

    porConfirmar?.let { corta ->
        DescartarDialog(
            onDescartar = {
                if (abierta == corta.id) abierta = NINGUNA
                scope.launch { reuniones.descartar(corta.id) }
            },
            onConservar = { reuniones.conservar(corta.id) },
        )
    }
}