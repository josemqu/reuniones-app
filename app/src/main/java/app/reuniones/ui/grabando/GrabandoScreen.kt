package app.reuniones.ui.grabando

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.Role
import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ARRIBA_DE_PAPEL_SUELTO
import app.reuniones.ui.BarraDeVidrio
import app.reuniones.ui.animacionesActivas
import app.reuniones.ui.detrasDelVidrio
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.rememberFondoDeVidrio
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.Canvas
import androidx.compose.material.icons.rounded.CheckCircle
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
    // En pausa, el papel pasa de rojo claro a amarillo: se nota desde la mesa.
    val papel by animateColorAsState(if (pausada) colores.fondoTemas else colores.fondoPendientes, tween(400), label = "papel")
    val vidrio = rememberFondoDeVidrio()
    val desplazamiento = rememberScrollState()
    Scaffold(
        containerColor = colores.fondo,
        contentColor = colores.tinta,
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
        Box(Modifier.fillMaxSize().padding(padding)) {
            // Centrado si entra; con el teléfono acostado o letra grande, se desplaza por detrás de la barra.
            Column(
                Modifier.fillMaxSize().detrasDelVidrio(vidrio).verticalScroll(desplazamiento).padding(top = 8.dp, bottom = 108.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(
                    Modifier.fillMaxWidth()
                        .papelSuelto(papel, semilla = 60, pintado = { 1f })
                        .luzDelSonido(niveles, encendida = !pausada)
                        .padding(start = 20.dp, end = 20.dp, top = ARRIBA_DE_PAPEL_SUELTO + 34.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 30.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (pausada) {
                            Icon(
                                painterResource(R.drawable.ic_pause_circle),
                                contentDescription = null,
                                tint = colores.tinta,
                                modifier = Modifier.size(20.dp),
                            )
                        } else {
                            PuntoGrabando(14.dp)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            estado,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (pausada) colores.tinta else colores.grabando,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(formatoDuracion(tiempo), style = MaterialTheme.typography.displayLarge)
                    Spacer(Modifier.height(18.dp))
                    Medidor(niveles, activo = !pausada)
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val llamada = pausada && porLlamada
                        if (llamada) {
                            Icon(painterResource(R.drawable.ic_call_end), contentDescription = null, tint = colores.tinta, modifier = Modifier.size(18.dp))
                        } else {
                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = colores.tinta, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            when {
                                llamada -> stringResource(R.string.pausada_por_llamada)
                                guardadoHace != null -> stringResource(R.string.guardado_hace, formatoHace(guardadoHace))
                                else -> stringResource(R.string.guardado_cada_pedazo)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tinta,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(Modifier.padding(horizontal = 32.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Lock, contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(R.string.grabando_aviso),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.tinta2,
                    )
                }
            }
            BarraDeVidrio(
                vidrio,
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                alMoverse = { desplazamiento.value },
            ) {
                BotonDeLaBarra(
                    texto = stringResource(if (pausada) R.string.seguir else R.string.pausar),
                    icono = if (pausada) R.drawable.ic_play else R.drawable.ic_pause,
                    relleno = Color.Transparent,
                    tinta = colores.tinta,
                    onClick = if (pausada) onSeguir else onPausar,
                )
                BotonDeLaBarra(
                    texto = stringResource(R.string.terminar),
                    icono = R.drawable.ic_stop,
                    relleno = colores.grabando,
                    tinta = colores.sobreGrabando,
                    onClick = onTerminar,
                )
            }
        }
    }
}

@Composable
private fun RowScope.BotonDeLaBarra(texto: String, icono: Int, relleno: Color, tinta: Color, onClick: () -> Unit) {
    Row(
        Modifier.weight(1f).clip(RoundedCornerShape(28.dp)).background(relleno).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icono), contentDescription = null, tint = tinta)
        Text(texto, style = MaterialTheme.typography.labelLarge, color = tinta)
    }
}

/** Una luz suave detrás del cronómetro, que crece con el sonido y se apaga en pausa. Con «Quitar animaciones» queda quieta. */
@Composable
private fun Modifier.luzDelSonido(niveles: List<Float>, encendida: Boolean): Modifier {
    val color = Pizarra.colores.luz
    val nivel = if (animacionesActivas()) niveles.takeLast(4).average().toFloat().takeIf { !it.isNaN() } ?: 0f else 0.3f
    val fuerza = animateFloatAsState(nivel.coerceIn(0f, 1f), tween(250), label = "fuerza de la luz")
    val brillo = animateFloatAsState(if (encendida) 1f else 0f, tween(500), label = "luz")
    return drawBehind {
        val radio = 150.dp.toPx() * (0.78f + 0.42f * fuerza.value)
        val alfa = color.alpha * (0.35f + 0.5f * fuerza.value) * brillo.value
        val centro = Offset(size.width / 2, size.height / 2)
        drawCircle(Brush.radialGradient(0f to color.copy(alpha = alfa), 0.66f to color.copy(alpha = 0f), center = centro, radius = radio), radio, centro)
    }
}

/** Barras de nivel de sonido, la más nueva a la derecha: rojo de grabación al grabar; en pausa, tinta apagada. */
@Composable
private fun Medidor(niveles: List<Float>, activo: Boolean) {
    val colores = Pizarra.colores
    val color = if (activo) colores.grabando else colores.tinta
    Canvas(
        Modifier.width(300.dp).height(60.dp),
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
                // Lo más viejo se va apagando hacia la izquierda.
                color.copy(alpha = if (activo) 0.35f + 0.65f * i / (BARRAS_DEL_MEDIDOR - 1) else 0.3f),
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
