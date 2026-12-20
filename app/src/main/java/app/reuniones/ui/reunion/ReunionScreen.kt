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
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.reuniones.ui.BorrarGrabacionDialog
import app.reuniones.ui.BorrarReunionDialog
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
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.Segmento
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.procesando
import app.reuniones.ui.servicio
import app.reuniones.ui.tituloError
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import kotlinx.coroutines.delay

/**
 * Una Reunión terminada: sus datos, cómo va el procesamiento (o el error con Reintentar),
 * la Transcripción separada por Hablante y el reproductor de la Grabación.
 * [transcripcion] es null mientras no se transcribió.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReunionScreen(
    reunion: Reunion,
    transcripcion: List<Segmento>?,
    onVolver: () -> Unit,
    onAjustes: () -> Unit = {},
    onReintentar: () -> Unit = {},
    onBorrarGrabacion: () -> Unit = {},
    onBorrarReunion: () -> Unit = {},
) {
    val colores = Pizarra.colores
    var menuAbierto by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf<Borrado?>(null) }
    // Sin Transcripción todavía hace falta el audio, así que no se ofrece borrarlo.
    val puedeBorrarGrabacion = reunion.rutaGrabacion != null && transcripcion != null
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
                actions = {
                    Box {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.mas_opciones))
                        }
                        DropdownMenu(
                            expanded = menuAbierto,
                            onDismissRequest = { menuAbierto = false },
                            containerColor = colores.fondo,
                        ) {
                            if (puedeBorrarGrabacion) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.borrar_grabacion)) },
                                    onClick = {
                                        menuAbierto = false
                                        confirmar = Borrado.GRABACION
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.borrar_reunion)) },
                                onClick = {
                                    menuAbierto = false
                                    confirmar = Borrado.REUNION
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        bottomBar = { reunion.rutaGrabacion?.let { Reproductor(it) } },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(
                            R.string.reunion_meta,
                            formatoDia(reunion.inicio),
                            formatoHora(reunion.inicio),
                            formatoDuracion(reunion.duracion),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.tinta2,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    ChipEstado(reunion.estado, Modifier.padding(start = 12.dp))
                }
                Spacer(Modifier.height(24.dp))
            }
            val error = reunion.error
            when {
                reunion.estado == EstadoReunion.CON_ERROR && error != null -> item {
                    ConError(reunion, error, onAjustes, onReintentar)
                }
                reunion.estado.procesando() -> item { Procesando(reunion) }
                transcripcion == null -> item { TextoSuelto(stringResource(R.string.reunion_sin_procesar)) }
                transcripcion.isEmpty() -> item { TextoSuelto(stringResource(R.string.transcripcion_vacia)) }
                else -> {
                    item {
                        Text(
                            stringResource(R.string.transcripcion_titulo).uppercase(),
                            style = MaterialTheme.typography.titleSmall,
                            color = colores.tinta2,
                        )
                        Spacer(Modifier.height(8.dp))
                    }
                    items(transcripcion) { FilaSegmento(it) }
                }
            }
        }
    }

    when (confirmar) {
        Borrado.GRABACION -> BorrarGrabacionDialog(
            onBorrar = {
                confirmar = null
                onBorrarGrabacion()
            },
            onCancelar = { confirmar = null },
        )
        Borrado.REUNION -> BorrarReunionDialog(
            onBorrar = {
                confirmar = null
                onBorrarReunion()
            },
            onCancelar = { confirmar = null },
        )
        null -> Unit
    }
}

/** Qué pidió borrar el usuario, mientras se espera que lo confirme. */
private enum class Borrado { GRABACION, REUNION }

@Composable
private fun TextoSuelto(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta2)
}

/** Pasos con marcador de 32 dp: la Grabación ya guardada y el paso en curso. */
@Composable
private fun Procesando(reunion: Reunion) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Paso(
            hecho = true,
            titulo = stringResource(R.string.paso_grabacion_guardada),
            texto = stringResource(R.string.paso_grabacion_guardada_texto, formatoDuracion(reunion.duracion)),
        )
        if (reunion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO) {
            Paso(
                hecho = false,
                titulo = stringResource(R.string.paso_esperando_internet),
                texto = stringResource(R.string.paso_esperando_internet_texto),
            )
        } else {
            Paso(
                hecho = reunion.estado != EstadoReunion.TRANSCRIBIENDO,
                titulo = stringResource(R.string.paso_transcribiendo),
                texto = stringResource(R.string.paso_transcribiendo_texto),
            )
        }
        TextoSuelto(stringResource(R.string.procesando_aviso))
    }
}

/** El paso que falló y la caja de error con Ir a Ajustes (si es la clave) y Reintentar. */
@Composable
private fun ConError(reunion: Reunion, error: ErrorProcesamiento, onAjustes: () -> Unit, onReintentar: () -> Unit) {
    val colores = Pizarra.colores
    val deClave = error.esDeClave()
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Paso(
            hecho = true,
            titulo = stringResource(R.string.paso_grabacion_guardada),
            texto = stringResource(R.string.paso_grabacion_guardada_texto, formatoDuracion(reunion.duracion)),
        )
        Paso(hecho = false, titulo = tituloError(error), texto = detalleError(error), fallo = true)
        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            Text(
                if (deClave) stringResource(R.string.error_revisar_clave, error.paso.servicio()) else detalleError(error),
                style = MaterialTheme.typography.titleMedium,
                color = colores.pendientes,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(if (deClave) R.string.error_revisar_clave_texto else R.string.error_reintentar_texto),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta,
            )
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (deClave) {
                    OutlinedButton(onClick = onAjustes, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ir_a_ajustes), color = colores.tinta)
                    }
                }
                Button(
                    onClick = onReintentar,
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
                ) {
                    Icon(painterResource(R.drawable.ic_refresh), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.reintentar))
                }
            }
        }
    }
}

/** Marcador de paso: círculo de 32 dp con borde de 2 dp; con check si está hecho. */
@Composable
private fun Paso(hecho: Boolean, titulo: String, texto: String, fallo: Boolean = false) {
    val colores = Pizarra.colores
    val tinta = if (fallo) colores.pendientes else colores.tinta
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(32.dp).border(2.dp, tinta, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            when {
                hecho -> Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = tinta, modifier = Modifier.size(18.dp))
                fallo -> Icon(painterResource(R.drawable.ic_error), contentDescription = null, tint = tinta, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = tinta)
            Text(texto, style = MaterialTheme.typography.bodyMedium, color = if (fallo) tinta else colores.tinta2)
        }
    }
}

/** Un segmento: imán de 26 dp con el número del Hablante, su nombre, la hora y el texto. */
@Composable
private fun FilaSegmento(segmento: Segmento) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Box(
            Modifier.size(26.dp).background(colores.imanes[(segmento.hablante - 1).mod(colores.imanes.size)], CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                segmento.hablante.toString(),
                style = MaterialTheme.typography.labelMedium,
                color = colores.inicialIman,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.hablante, segmento.hablante),
                    style = MaterialTheme.typography.labelLarge,
                    color = colores.tinta,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatoDuracion(segmento.inicio),
                    style = MaterialTheme.typography.labelMedium,
                    color = colores.tinta2,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(segmento.texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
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
