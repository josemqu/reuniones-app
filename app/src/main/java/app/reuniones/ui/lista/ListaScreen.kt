package app.reuniones.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.FilaDeLista
import app.reuniones.reuniones.GrupoDeFecha
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.AvisoDeSaldo
import app.reuniones.ui.textoDeAvisoDeSaldoBajo
import app.reuniones.ui.textoDeAvisoSinSaldo
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.TareaAbierta
import app.reuniones.reuniones.agruparPorFecha
import app.reuniones.reuniones.buscar
import app.reuniones.ui.Garabato
import app.reuniones.ui.Trazo
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListaScreen(
    filas: List<FilaDeLista>,
    tareasAbiertas: List<TareaAbierta> = emptyList(),
    tiempoGrabado: Duration = Duration.ZERO,
    /** Las líneas de aviso de Saldo arriba de la Lista: una por aviso. */
    avisosDeSaldo: List<AvisoDeSaldo> = emptyList(),
    onAjustes: () -> Unit = {},
    onGrabar: () -> Unit = {},
    onCargarAudio: () -> Unit = {},
    onAbrir: (Reunion) -> Unit = {},
    onAbrirMencion: (Reunion, Mencion) -> Unit = { reunion, _ -> onAbrir(reunion) },
    onReintentar: (Reunion) -> Unit = {},
    onMarcarTarea: (TareaAbierta) -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colores = Pizarra.colores
    var busqueda by rememberSaveable { mutableStateOf("") }
    var verTodasLasTareas by rememberSaveable { mutableStateOf(false) }
    val buscando = busqueda.isNotBlank()
    val encontradas = remember(filas, busqueda) { filas.buscar(busqueda) }
    val grupos = remember(encontradas) { encontradas.agruparPorFecha(Instant.now(), ZoneId.systemDefault()) }
    // Lo que el usuario abrió o plegó a mano. Sin tocar, solo está abierto el grupo más reciente con Reuniones.
    var plegado by rememberSaveable(stateSaver = GruposTocados) { mutableStateOf(emptyMap<String, Boolean>()) }
    val masReciente = grupos.firstOrNull()?.grupo

    Scaffold(
        containerColor = colores.fondo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titulo), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = onAjustes, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.ajustes))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Menos fuerte que Grabar: grabar sigue siendo lo principal.
                FilledTonalButton(
                    onClick = onCargarAudio,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colores.chip, contentColor = colores.tinta),
                ) {
                    Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.cargar_audio), style = MaterialTheme.typography.labelLarge)
                }
                ExtendedFloatingActionButton(
                    onClick = onGrabar,
                    icon = { Box(Modifier.size(16.dp).background(colores.grabando, CircleShape)) },
                    text = { Text(stringResource(R.string.grabar), style = MaterialTheme.typography.labelLarge) },
                    containerColor = colores.tinta,
                    contentColor = colores.fondo,
                    shape = MaterialTheme.shapes.medium,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        avisosDeSaldo.forEach { AvisoDeSaldoEnLista(it, onAjustes) }
        if (filas.isEmpty() && tareasAbiertas.isEmpty()) {
            ListaVacia(Modifier)
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                // Espacio para que Cargar audio y Grabar no tapen la última fila.
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 176.dp),
            ) {
                item(key = "busqueda") {
                    Buscador(busqueda, onCambio = { busqueda = it })
                }
                if (!buscando && tareasAbiertas.isNotEmpty()) {
                    item(key = "tareas") {
                        TareasAbiertasBloque(
                            tareas = tareasAbiertas,
                            verTodas = verTodasLasTareas,
                            onVerTodas = { verTodasLasTareas = !verTodasLasTareas },
                            onMarcar = onMarcarTarea,
                            onAbrir = onAbrir,
                            onAbrirMencion = onAbrirMencion,
                        )
                    }
                }
                if (buscando && encontradas.isEmpty()) {
                    item(key = "sin-resultados") {
                        Text(
                            stringResource(R.string.lista_sin_resultados, busqueda.trim()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colores.tinta2,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        )
                    }
                }
                grupos.forEach { grupo ->
                    // Mientras se busca, todos abiertos: si no, un resultado podría quedar escondido.
                    val abierto = buscando || !(plegado[grupo.grupo.clave] ?: (grupo.grupo != masReciente))
                    item(key = "grupo-${grupo.grupo.clave}") {
                        EtiquetaDeGrupo(
                            grupo.grupo,
                            abierto = abierto,
                            cantidad = grupo.filas.size,
                            onTocar = if (buscando) null else ({ plegado = plegado + (grupo.grupo.clave to abierto) }),
                        )
                    }
                    if (abierto) items(grupo.filas, key = { it.reunion.id }) { fila ->
                        FilaReunion(
                            fila,
                            tiempoGrabado = tiempoGrabado,
                            onClick = { onAbrir(fila.reunion) },
                            onReintentar = { onReintentar(fila.reunion) },
                            onAjustes = onAjustes,
                        )
                        HorizontalDivider(color = colores.divisor)
                    }
                }
            }
        }
        }
    }
}

/** Una línea arriba de la Lista: Saldo bajo o Sin Saldo. Sin botón de cerrar; tocarla abre Ajustes. */
@Composable
private fun AvisoDeSaldoEnLista(aviso: AvisoDeSaldo, onAjustes: () -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onAjustes)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(18.dp))
        Text(
            when (aviso) {
                is AvisoDeSaldo.SaldoBajoElevenLabs -> textoDeAvisoDeSaldoBajo(aviso.saldo.minutosDeAudio)
                AvisoDeSaldo.SinSaldoElevenLabs -> textoDeAvisoSinSaldo("ElevenLabs")
                AvisoDeSaldo.SinSaldoAnthropic -> textoDeAvisoSinSaldo("Anthropic")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colores.pendientes,
        )
    }
}


/** Guarda qué grupos tocó el usuario (plegado o no), para que sobreviva a girar la pantalla. */
private val GruposTocados = Saver<Map<String, Boolean>, ArrayList<String>>(
    save = { tocados -> ArrayList(tocados.map { (clave, plegado) -> "$clave=$plegado" }) },
    restore = { guardado -> guardado.associate { it.substringBefore('=') to it.substringAfter('=').toBoolean() } },
)

/**
 * La etiqueta de un grupo (Hoy, Esta semana, Este mes, Noviembre…). Tocarla abre o pliega el grupo; plegado, dice cuántas
 * Reuniones tiene. Sin [onTocar] (mientras se busca) no se puede plegar y no muestra la flecha.
 */
@Composable
private fun EtiquetaDeGrupo(grupo: GrupoDeFecha, abierto: Boolean, cantidad: Int, onTocar: (() -> Unit)?) {
    val colores = Pizarra.colores
    val giro by animateFloatAsState(if (abierto) 0f else -90f, label = "flecha")
    val estado = stringResource(if (abierto) R.string.grupo_abierto else R.string.grupo_plegado)
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onTocar != null) {
                    Modifier.clickable(role = Role.Button, onClick = onTocar).semantics { stateDescription = estado }
                } else {
                    Modifier
                },
            )
            .heightIn(min = 48.dp)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Trazo(colores.tinta, ancho = 20.dp, alto = 6.dp)
        Text(
            grupo.nombre.uppercase() + if (abierto) "" else " · " + pluralStringResource(R.plurals.grupo_cantidad, cantidad, cantidad),
            style = MaterialTheme.typography.labelMedium,
            color = colores.tinta2,
            modifier = Modifier.weight(1f),
        )
        if (onTocar != null) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colores.tinta2, modifier = Modifier.rotate(giro))
        }
    }
}


@Composable
private fun ListaVacia(modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Column(
        modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Garabato(colores.tinta)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lista_vacia_titulo), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.lista_vacia_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
    }
}
