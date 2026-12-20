package app.reuniones.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.Alignment
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.Proveedor
import app.reuniones.reuniones.Reunion
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.Garabato
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.sePuedeReintentar
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import app.reuniones.ui.procesando
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import app.reuniones.ui.theme.Pizarra
import app.reuniones.ui.theme.ReunionesTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListaScreen(
    reuniones: List<Reunion>,
    clavesFaltantes: List<Proveedor> = emptyList(),
    onAjustes: () -> Unit = {},
    onGrabar: () -> Unit = {},
    onCargarAudio: () -> Unit = {},
    onAbrir: (Reunion) -> Unit = {},
    onReintentar: (Reunion) -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colores = Pizarra.colores

    Scaffold(
        containerColor = colores.fondo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            Column {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titulo), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = onAjustes) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.ajustes))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
            AvisoClaves(clavesFaltantes, onAjustes)
            }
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
        if (reuniones.isEmpty()) {
            ListaVacia(Modifier.padding(padding))
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(reuniones, key = { it.id }) { reunion ->
                    FilaReunion(
                        reunion,
                        onClick = { onAbrir(reunion) },
                        onReintentar = { onReintentar(reunion) },
                        onAjustes = onAjustes,
                    )
                    HorizontalDivider(color = colores.divisor)
                }
            }
        }
    }
}

@Composable
private fun FilaReunion(reunion: Reunion, onClick: () -> Unit, onReintentar: () -> Unit, onAjustes: () -> Unit) {
    val colores = Pizarra.colores
    val grabando = reunion.estado == EstadoReunion.GRABANDO
    val pausada = reunion.estado == EstadoReunion.PAUSADA
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 72.dp)
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    reunion.titulo ?: stringResource(R.string.reunion_sin_titulo),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    if (grabando) {
                        stringResource(R.string.lista_meta_grabando, formatoHora(reunion.inicio))
                    } else if (pausada) {
                        stringResource(R.string.lista_meta_pausada, formatoHora(reunion.inicio))
                    } else {
                        stringResource(R.string.lista_meta, formatoDia(reunion.inicio), formatoDuracion(reunion.duracion))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
                reunion.error?.let { error ->
                    Text(
                        detalleError(error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.pendientes,
                    )
                }
            }
            if (grabando) {
                Box(Modifier.size(10.dp).background(colores.grabando, CircleShape))
            }
            ChipEstado(reunion.estado, Modifier.padding(start = 12.dp))
        }
        if (reunion.estado == EstadoReunion.CON_ERROR) {
            Row(Modifier.padding(start = 8.dp, bottom = 4.dp)) {
                if (reunion.error?.esDeClave() == true) {
                    TextButton(onClick = onAjustes, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ir_a_ajustes), color = colores.tareas)
                    }
                }
                if (reunion.error?.sePuedeReintentar() != false) TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, tint = colores.tareas)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.reintentar), color = colores.tareas)
                }
            }
        }
        if (reunion.estado.procesando()) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp).height(4.dp),
                color = colores.tinta,
                trackColor = colores.divisor,
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun AvisoClaves(faltantes: List<Proveedor>, onAjustes: () -> Unit) {
    if (faltantes.isEmpty()) return
    val colores = Pizarra.colores
    val texto = if (faltantes.size == 1) {
        val nombre = if (faltantes.first() == Proveedor.ELEVENLABS) "ElevenLabs" else "Anthropic"
        stringResource(R.string.aviso_clave_falta_una, nombre)
    } else {
        stringResource(R.string.aviso_claves_faltan)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(texto, style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onAjustes, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.ir_a_ajustes))
        }
    }
    HorizontalDivider(color = colores.divisor)
}

@Composable
private fun ListaVacia(modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Column(
        modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Garabato(colores.tinta)
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.lista_vacia_titulo), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(14.dp))
        Text(
            stringResource(R.string.lista_vacia_texto),
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta2,
        )
    }
}

@Preview(name = "Claro", widthDp = 390, heightDp = 844)
@Composable
private fun ListaVaciaClaro() {
    ReunionesTheme(oscuro = false) { ListaScreen(emptyList()) }
}

@Preview(name = "Oscuro", widthDp = 390, heightDp = 844)
@Composable
private fun ListaVaciaOscuro() {
    ReunionesTheme(oscuro = true) { ListaScreen(emptyList()) }
}