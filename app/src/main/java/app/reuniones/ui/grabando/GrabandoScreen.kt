package app.reuniones.ui.grabando

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.theme.Pizarra
import app.reuniones.ui.theme.ReunionesTheme
import java.time.Duration

/**
 * La Grabación en curso: cronómetro grande y botones Pausar (o Seguir) y Terminar.
 * [porLlamada]: la pausa fue por una llamada y sigue sola al cortar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabandoScreen(
    tiempo: Duration,
    pausada: Boolean,
    porLlamada: Boolean,
    onPausar: () -> Unit,
    onSeguir: () -> Unit,
    onTerminar: () -> Unit,
    onVolver: () -> Unit,
) {
    val colores = Pizarra.colores
    val estado = stringResource(if (pausada) R.string.pausada else R.string.grabando)
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = { Text(estado, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (pausada) {
                        Icon(
                            painterResource(R.drawable.ic_pause_circle),
                            contentDescription = null,
                            tint = colores.tinta2,
                            modifier = Modifier.size(20.dp),
                        )
                    } else {
                        Box(Modifier.size(14.dp).background(colores.grabando, CircleShape))
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        estado,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (pausada) colores.tinta2 else colores.grabando,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(formatoDuracion(tiempo), style = MaterialTheme.typography.displayLarge)
                if (pausada && porLlamada) {
                    Spacer(Modifier.height(16.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_call_end),
                            contentDescription = null,
                            tint = colores.tinta2,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            stringResource(R.string.pausada_por_llamada),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tinta2,
                        )
                    }
                }
                Spacer(Modifier.height(32.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.grabando_aviso),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.tinta2,
                    )
                }
            }
            OutlinedButton(
                onClick = if (pausada) onSeguir else onPausar,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, colores.divisor),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colores.tinta),
            ) {
                Icon(painterResource(if (pausada) R.drawable.ic_play else R.drawable.ic_pause), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (pausada) R.string.seguir else R.string.pausar),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onTerminar,
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = MaterialTheme.shapes.medium,
                colors = ButtonDefaults.buttonColors(containerColor = colores.grabando, contentColor = Color.White),
                elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
            ) {
                Icon(painterResource(R.drawable.ic_stop), contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.terminar), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Preview(name = "Claro", widthDp = 390, heightDp = 844)
@Composable
private fun GrabandoClaro() {
    ReunionesTheme(oscuro = false) { GrabandoScreen(Duration.ofSeconds(2832), false, false, {}, {}, {}, {}) }
}

@Preview(name = "Pausada por llamada", widthDp = 390, heightDp = 844)
@Composable
private fun PausadaClaro() {
    ReunionesTheme(oscuro = false) { GrabandoScreen(Duration.ofSeconds(2832), true, true, {}, {}, {}, {}) }
}

@Preview(name = "Oscuro", widthDp = 390, heightDp = 844)
@Composable
private fun GrabandoOscuro() {
    ReunionesTheme(oscuro = true) { GrabandoScreen(Duration.ofSeconds(2832), false, false, {}, {}, {}, {}) }
}
