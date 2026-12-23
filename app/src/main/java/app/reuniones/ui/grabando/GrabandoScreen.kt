package app.reuniones.ui.grabando

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.CheckCircle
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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.ui.PuntoGrabando
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.theme.Pizarra
import app.reuniones.ui.theme.ReunionesTheme
import java.time.Duration

/** Cuántas barras muestra el medidor de nivel. */
const val BARRAS_DEL_MEDIDOR = 50

/**
 * La Grabación en curso: cronómetro grande, medidor de nivel, «Guardado hace N s» y los botones
 * Pausar (o Seguir) y Terminar lado a lado.
 * [niveles]: los últimos niveles de sonido (0 a 1), el más nuevo al final.
 * [guardadoHace]: hace cuánto se guardó el último Pedazo; vacío si todavía no se guardó ninguno.
 * [porLlamada]: la pausa fue por una llamada y sigue sola al cortar.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GrabandoScreen(
    tiempo: Duration,
    pausada: Boolean,
    porLlamada: Boolean,
    niveles: List<Float>,
    guardadoHace: Duration?,
    onPausar: () -> Unit,
    onSeguir: () -> Unit,
    onTerminar: () -> Unit,
    onVolver: () -> Unit,
) {
    val colores = Pizarra.colores
    val estado = stringResource(if (pausada) R.string.pausada else R.string.grabando)
    // En pausa, la pizarra entera pasa a amarillo: se nota desde la mesa.
    val fondo by animateColorAsState(if (pausada) colores.fondoTemas else colores.fondo, tween(400), label = "fondo")
    Scaffold(
        containerColor = fondo,
        contentColor = colores.tinta,
        topBar = {
            TopAppBar(
                title = { Text(estado, style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = fondo),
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
                        PuntoGrabando(14.dp)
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
                Spacer(Modifier.height(18.dp))
                Medidor(niveles, activo = !pausada)
                Spacer(Modifier.height(18.dp))
                if (pausada && porLlamada) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            painterResource(R.drawable.ic_call_end),
                            contentDescription = null,
                            tint = colores.tinta2,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.pausada_por_llamada),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tinta2,
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (guardadoHace != null) stringResource(R.string.guardado_hace, formatoHace(guardadoHace))
                            else stringResource(R.string.guardado_cada_pedazo),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tinta2,
                        )
                    }
                }
                Spacer(Modifier.height(28.dp))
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(
                    onClick = if (pausada) onSeguir else onPausar,
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(2.dp, colores.tinta),
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = colores.tinta),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(painterResource(if (pausada) R.drawable.ic_play else R.drawable.ic_pause), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(if (pausada) R.string.seguir else R.string.pausar),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Button(
                    onClick = onTerminar,
                    modifier = Modifier.weight(1f).height(56.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(containerColor = colores.grabando, contentColor = colores.sobreGrabando),
                    elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_stop), contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.terminar), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Barras de nivel de sonido, la más nueva a la derecha: rojo de grabación al grabar; en pausa, tinta apagada. */
@Composable
private fun Medidor(niveles: List<Float>, activo: Boolean) {
    val colores = Pizarra.colores
    val color = if (activo) colores.grabando else colores.tinta
    Canvas(
        Modifier.width(300.dp).height(48.dp).alpha(if (activo) 1f else 0.25f),
    ) {
        val ancho = 3.dp.toPx()
        val paso = 6.dp.toPx()
        val minimo = 6.dp.toPx()
        val recientes = niveles.takeLast(BARRAS_DEL_MEDIDOR)
        val vacias = BARRAS_DEL_MEDIDOR - recientes.size
        for (i in 0 until BARRAS_DEL_MEDIDOR) {
            val nivel = if (i < vacias) 0f else recientes[i - vacias]
            val alto = maxOf(minimo, nivel.coerceIn(0f, 1f) * size.height)
            drawRoundRect(
                color,
                topLeft = Offset(i * paso, (size.height - alto) / 2),
                size = Size(ancho, alto),
                cornerRadius = CornerRadius(ancho / 2),
            )
        }
    }
}

/** «8 s» hasta el minuto; después «2 min». */
internal fun formatoHace(tiempo: Duration): String =
    if (tiempo.seconds < 60) "${tiempo.seconds} s" else "${tiempo.toMinutes()} min"

@Preview(name = "Claro", widthDp = 390, heightDp = 844)
@Composable
private fun GrabandoClaro() {
    ReunionesTheme(oscuro = false) { GrabandoScreen(Duration.ofSeconds(2832), false, false, NIVELES_DE_EJEMPLO, Duration.ofSeconds(8), {}, {}, {}, {}) }
}

@Preview(name = "Pausada por llamada", widthDp = 390, heightDp = 844)
@Composable
private fun PausadaClaro() {
    ReunionesTheme(oscuro = false) { GrabandoScreen(Duration.ofSeconds(2832), true, true, NIVELES_DE_EJEMPLO, null, {}, {}, {}, {}) }
}

@Preview(name = "Oscuro", widthDp = 390, heightDp = 844)
@Composable
private fun GrabandoOscuro() {
    ReunionesTheme(oscuro = true) { GrabandoScreen(Duration.ofSeconds(2832), false, false, NIVELES_DE_EJEMPLO, Duration.ofSeconds(8), {}, {}, {}, {}) }
}
private val NIVELES_DE_EJEMPLO = List(BARRAS_DEL_MEDIDOR) { i -> ((i * 37) % 11) / 11f }
