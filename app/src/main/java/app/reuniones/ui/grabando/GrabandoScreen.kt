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
import androidx.compose.material3.Button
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

/** La Grabación en curso: cronómetro grande y botón Terminar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabandoScreen(tiempo: Duration, onTerminar: () -> Unit, onVolver: () -> Unit) {
    val colores = Pizarra.colores
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.grabando), style = MaterialTheme.typography.titleLarge) },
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
                    Box(Modifier.size(14.dp).background(colores.grabando, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.grabando),
                        style = MaterialTheme.typography.labelLarge,
                        color = colores.grabando,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(formatoDuracion(tiempo), style = MaterialTheme.typography.displayLarge)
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
    ReunionesTheme(oscuro = false) { GrabandoScreen(Duration.ofSeconds(2832), {}, {}) }
}

@Preview(name = "Oscuro", widthDp = 390, heightDp = 844)
@Composable
private fun GrabandoOscuro() {
    ReunionesTheme(oscuro = true) { GrabandoScreen(Duration.ofSeconds(2832), {}, {}) }
}
