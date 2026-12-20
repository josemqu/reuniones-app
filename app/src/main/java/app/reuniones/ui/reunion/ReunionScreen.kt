package app.reuniones.ui.reunion

import android.media.MediaPlayer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.Reunion
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import kotlinx.coroutines.delay

/** Una Reunión terminada. Por ahora: sus datos y el reproductor de la Grabación. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReunionScreen(reunion: Reunion, onVolver: () -> Unit) {
    val colores = Pizarra.colores
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        reunion.titulo ?: stringResource(R.string.reunion_sin_titulo),
                        style = MaterialTheme.typography.titleLarge,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        bottomBar = { reunion.rutaGrabacion?.let { Reproductor(it) } },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp, vertical = 8.dp)) {
            Text(
                stringResource(
                    R.string.reunion_meta,
                    formatoDia(reunion.inicio),
                    formatoHora(reunion.inicio),
                    formatoDuracion(reunion.duracion),
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
            )
            Spacer(Modifier.height(24.dp))
            Text(
                stringResource(R.string.reunion_sin_procesar),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.tinta2,
            )
        }
    }
}

/** Reproductor fijo abajo: Reproducir o Pausar, barra de avance y "12:40 / 47:12". */
@Composable
private fun Reproductor(ruta: String) {
    val colores = Pizarra.colores
    val reproductor = remember(ruta) {
        runCatching { MediaPlayer().apply { setDataSource(ruta); prepare() } }.getOrNull()
    }
    var sonando by remember { mutableStateOf(false) }
    var posicion by remember { mutableIntStateOf(0) }
    val total = reproductor?.duration?.coerceAtLeast(0) ?: 0

    DisposableEffect(reproductor) {
        reproductor?.setOnCompletionListener { sonando = false; posicion = total }
        onDispose { reproductor?.release() }
    }
    LaunchedEffect(sonando) {
        while (sonando && reproductor != null) {
            posicion = reproductor.currentPosition
            delay(250)
        }
    }

    Column(Modifier.fillMaxWidth().background(colores.riel).navigationBarsPadding()) {
        HorizontalDivider(color = colores.divisor)
        if (reproductor == null) {
            Text(
                stringResource(R.string.reproductor_error),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 8.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = {
                if (sonando) {
                    reproductor.pause()
                } else {
                    if (posicion >= total) reproductor.seekTo(0)
                    reproductor.start()
                }
                sonando = !sonando
            }) {
                Icon(
                    painterResource(if (sonando) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (sonando) R.string.pausar else R.string.reproducir),
                    tint = colores.tinta,
                )
            }
            Slider(
                value = if (total > 0) posicion.toFloat() / total else 0f,
                onValueChange = { fraccion ->
                    posicion = (fraccion * total).toInt()
                    reproductor.seekTo(posicion)
                },
                colors = SliderDefaults.colors(
                    thumbColor = colores.tinta,
                    activeTrackColor = colores.tinta,
                    inactiveTrackColor = colores.divisor,
                ),
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(
                    R.string.reproductor_tiempo,
                    formatoDuracion(Duration.ofMillis(posicion.toLong())),
                    formatoDuracion(Duration.ofMillis(total.toLong())),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
            )
        }
    }
}
