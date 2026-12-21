package app.reuniones.ui.ajustes

import android.content.ClipboardManager
import android.content.pm.ApplicationInfo
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.Tema
import app.reuniones.ui.reunion.CostosPorServicio
import androidx.compose.ui.res.pluralStringResource
import app.reuniones.ui.Trazo

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.reuniones.claves.ProbadorDeClaves
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.reuniones.datos.AlmacenDeLecturaDeSaldoPreferencias
import app.reuniones.grabacion.RelojDelSistema
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.reuniones.EstadoDeSaldo
import app.reuniones.saldo.LectorDeSaldoElevenLabs
import androidx.compose.runtime.LaunchedEffect
import app.reuniones.claves.PruebaDeClave
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.Ajustes
import app.reuniones.claves.Proveedor
import app.reuniones.ui.theme.Pizarra

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AjustesScreen(
    ajustes: Ajustes,
    estadisticas: EstadisticasGlobales,
    tema: Tema,
    onTema: (Tema) -> Unit,
    onVolver: () -> Unit,
    onCambio: () -> Unit,
    /** Anthropic rechazó el último Resumen por falta de crédito. */
    anthropicSinSaldo: Boolean = false,
    probador: ProbadorDeClaves = remember { ProbadorDeClaves() },
    contexto: Context = LocalContext.current,
    consultaDeSaldo: ConsultaDeSaldo = remember {
        ConsultaDeSaldo(
            lector = LectorDeSaldoElevenLabs(clave = { ajustes.clave(Proveedor.ELEVENLABS) }),
            almacen = AlmacenDeLecturaDeSaldoPreferencias(contexto),
            reloj = RelojDelSistema,
        )
    },
) {
    // El Saldo se pide al abrir Ajustes y cada vez que cambia una clave. Sin clave de ElevenLabs no hay bloque.
    var cambios by remember { mutableStateOf(0) }
    var saldo by remember { mutableStateOf<EstadoDeSaldo?>(null) }
    LaunchedEffect(cambios) {
        saldo = if (ajustes.clave(Proveedor.ELEVENLABS) == null) null else {
            saldo = EstadoDeSaldo.Cargando
            consultaDeSaldo.consultar()
        }
    }
    val alCambiar = { onCambio() }
    // Otra clave de ElevenLabs es otra cuenta: la lectura guardada ya no sirve.
    val alCambiarElevenLabs = { consultaDeSaldo.descartar(); cambios++; onCambio() }
    val colores = Pizarra.colores
    val snackbar = remember { SnackbarHostState() }
    BackHandler(onBack = onVolver)
    Scaffold(
        containerColor = colores.fondo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ajustes), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Seccion(stringResource(R.string.ajustes_apariencia))
            SelectorDeTema(tema, onTema)
            Spacer(Modifier.height(32.dp))
            Seccion(stringResource(R.string.ajustes_claves))
            Text(
                stringResource(R.string.ajustes_claves_texto),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.tinta2,
            )
            Spacer(Modifier.height(16.dp))
            CampoClave(
                titulo = stringResource(R.string.clave_elevenlabs),
                proveedor = Proveedor.ELEVENLABS,
                ajustes = ajustes,
                probador = probador,
                snackbar = snackbar,
                onCambio = alCambiarElevenLabs,
                debajo = {
                    saldo?.let {
                        BloqueSaldo(it, onAbrirClaves = {
                            contexto.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://elevenlabs.io/app/settings/api-keys")))
                        })
                    }
                },
            )
            Spacer(Modifier.height(20.dp))
            CampoClave(
                titulo = stringResource(R.string.clave_anthropic),
                proveedor = Proveedor.ANTHROPIC,
                ajustes = ajustes,
                probador = probador,
                snackbar = snackbar,
                onCambio = alCambiar,
                sinSaldo = anthropicSinSaldo,
                debajo = {
                    if (ajustes.clave(Proveedor.ANTHROPIC) != null) BloqueSaldoAnthropic(anthropicSinSaldo)
                },
            )
            Spacer(Modifier.height(32.dp))
            SeccionEstadisticasGlobales(estadisticas)
            Spacer(Modifier.height(32.dp))
            Seccion(stringResource(R.string.ajustes_acerca))
            Text(stringResource(R.string.ajustes_version), style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(versionDeLaApp(), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun versionDeLaApp(): String {
    val contexto = LocalContext.current
    return remember {
        val info = contexto.packageManager.getPackageInfo(contexto.packageName, 0)
        val debug = contexto.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        info.versionName.orEmpty() + if (debug) " (debug)" else ""
    }
}

/**
 * Lo que se gastó en ElevenLabs y en Claude sumando todas las Reuniones, con las mismas filas
 * que las estadísticas de una Reunión. Las Reuniones sin datos de Costo no suman: una nota lo dice.
 */
@Composable
private fun SeccionEstadisticasGlobales(estadisticas: EstadisticasGlobales) {
    val colores = Pizarra.colores
    Seccion(stringResource(R.string.estadisticas_titulo))
    Text(
        stringResource(R.string.ajustes_estadisticas_texto),
        style = MaterialTheme.typography.bodyLarge,
        color = colores.tinta2,
    )
    Spacer(Modifier.height(4.dp))
    CostosPorServicio(estadisticas.elevenLabs, estadisticas.claude, estadisticas.totalDolares)
    if (estadisticas.reunionesSinDatos > 0) {
        Text(
            pluralStringResource(R.plurals.ajustes_estadisticas_sin_datos, estadisticas.reunionesSinDatos, estadisticas.reunionesSinDatos),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.tinta2,
        )
        Spacer(Modifier.height(8.dp))
    }
    Text(
        stringResource(R.string.estadisticas_nota, Precios.REVISADOS),
        style = MaterialTheme.typography.bodyMedium,
        color = colores.tinta2,
    )
}

/** Título de sección con su trazo, como en el diseño. */
@Composable
private fun Seccion(titulo: String) {
    val colores = Pizarra.colores
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
        Trazo(colores.tinta)
        Spacer(Modifier.width(12.dp))
        Text(
            titulo.uppercase(),
            style = MaterialTheme.typography.titleSmall,
            color = colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Tres botones en fila: Sistema, Claro, Oscuro. El activo va relleno de tinta. El cambio es al instante. */
@Composable
private fun SelectorDeTema(tema: Tema, onTema: (Tema) -> Unit) {
    val colores = Pizarra.colores
    val opciones = listOf(
        Triple(Tema.SISTEMA, R.drawable.ic_brightness_auto, R.string.tema_sistema),
        Triple(Tema.CLARO, R.drawable.ic_light_mode, R.string.tema_claro),
        Triple(Tema.OSCURO, R.drawable.ic_dark_mode, R.string.tema_oscuro),
    )
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opciones.forEach { (valor, icono, nombre) ->
            val activo = tema == valor
            val fondo = if (activo) colores.tinta else colores.riel
            val contenido = if (activo) colores.fondo else colores.tinta
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .clip(MaterialTheme.shapes.small)
                    .background(fondo)
                    .selectable(selected = activo, role = Role.RadioButton, onClick = { onTema(valor) })
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(icono), contentDescription = null, tint = contenido, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(nombre), style = MaterialTheme.typography.labelMedium, color = contenido)
            }
        }
    }
}

/** Lo que se muestra debajo del campo de una clave. */
private sealed interface Aviso {
    data object NoSeGuardo : Aviso
    data object PortapapelesVacio : Aviso
    data object Probando : Aviso
    data class Prueba(val resultado: PruebaDeClave) : Aviso
}

@Composable
private fun CampoClave(
    titulo: String,
    proveedor: Proveedor,
    ajustes: Ajustes,
    probador: ProbadorDeClaves,
    snackbar: SnackbarHostState,
    onCambio: () -> Unit,
    sinSaldo: Boolean = false,
    debajo: @Composable () -> Unit = {},
) {
    val colores = Pizarra.colores
    val scope = rememberCoroutineScope()
    val contexto = LocalContext.current
    var guardada by remember { mutableStateOf(ajustes.vista(proveedor)) }
    var aviso by remember { mutableStateOf<Aviso?>(null) }
    val textoGuardada = stringResource(R.string.clave_guardada_aviso)

    fun probar() {
        val clave = ajustes.clave(proveedor) ?: return
        aviso = Aviso.Probando
        scope.launch { aviso = Aviso.Prueba(probador.probar(proveedor, clave)) }
    }

    fun pegar() {
        val portapapeles = contexto.getSystemService(ClipboardManager::class.java)
        val pegado = portapapeles?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (pegado.isNullOrBlank()) {
            aviso = Aviso.PortapapelesVacio
        } else if (ajustes.guardar(proveedor, pegado)) {
            guardada = ajustes.vista(proveedor)
            onCambio()
            scope.launch { snackbar.showSnackbar(textoGuardada) }
            // Recién guardada: se prueba sola, así se sabe enseguida si sirve.
            probar()
        } else {
            aviso = Aviso.NoSeGuardo
        }
    }

    val conError = sinSaldo || guardada == null || aviso == Aviso.NoSeGuardo || aviso == Aviso.PortapapelesVacio ||
        (aviso as? Aviso.Prueba)?.resultado == PruebaDeClave.NO_ES_VALIDA
    Text(titulo, style = MaterialTheme.typography.titleMedium, color = colores.tinta)
    Spacer(Modifier.height(8.dp))
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clip(MaterialTheme.shapes.small)
            .background(colores.riel)
            .border(
                width = if (conError) 2.dp else 1.dp,
                color = if (conError) colores.pendientes else colores.divisor,
                shape = MaterialTheme.shapes.small,
            )
            .padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_key), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(
            guardada ?: stringResource(R.string.clave_campo_vacio),
            style = MaterialTheme.typography.bodyLarge,
            color = if (guardada != null) colores.tinta else colores.tinta2,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = { pegar() }, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(
                stringResource(if (guardada != null) R.string.clave_cambiar_boton else R.string.clave_pegar_boton),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta,
            )
        }
    }
    when (val a = aviso) {
        Aviso.Probando -> Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite },
        ) {
            CircularProgressIndicator(Modifier.size(18.dp), color = colores.tinta, strokeWidth = 2.dp)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.clave_probando), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        Aviso.NoSeGuardo -> Linea(ok = false, texto = stringResource(R.string.clave_no_se_guardo), color = colores.pendientes)
        Aviso.PortapapelesVacio -> Linea(ok = false, texto = stringResource(R.string.clave_portapapeles_vacio), color = colores.pendientes)
        is Aviso.Prueba -> {
            val funciona = a.resultado == PruebaDeClave.FUNCIONA
            Linea(
                ok = funciona,
                texto = stringResource(
                    when (a.resultado) {
                        PruebaDeClave.FUNCIONA -> R.string.clave_funciona
                        PruebaDeClave.NO_ES_VALIDA -> R.string.clave_no_es_valida
                        PruebaDeClave.SIN_CREDITOS -> R.string.clave_sin_creditos
                        PruebaDeClave.SIN_PERMISO -> R.string.clave_sin_permiso
                        PruebaDeClave.RECHAZADA -> R.string.clave_rechazada
                        PruebaDeClave.SIN_CONEXION -> R.string.clave_sin_conexion
                        PruebaDeClave.NO_RESPONDIO -> R.string.clave_no_respondio
                    },
                ),
                color = if (funciona) colores.tinta else colores.pendientes,
            )
        }
        null -> if (guardada != null) {
            Linea(ok = true, texto = stringResource(R.string.clave_guardada_estado), color = colores.tinta2)
        } else {
            Linea(ok = false, texto = stringResource(if (proveedor == Proveedor.ELEVENLABS) R.string.clave_falta_transcripcion else R.string.clave_falta_resumen), color = colores.pendientes)
        }
    }
    if (sinSaldo) Linea(ok = false, texto = stringResource(R.string.saldo_anthropic_sin_saldo), color = colores.pendientes)
    debajo()
}

/** Una línea de estado con ícono: tilde si está bien, advertencia (en rojo) si pide atención. */
@Composable
private fun Linea(ok: Boolean, texto: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 8.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}