package app.reuniones.ui

import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.delay

/** Falso si el sistema tiene «Quitar animaciones» (la escala de duración de animaciones en 0). */
@Composable
fun animacionesActivas(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f }
}

/**
 * Subtítulo del paso que corre: rota entre [mensajes] cada 2,5 s con fundido y un deslizamiento corto hacia arriba,
 * y un brillo cruza el texto de izquierda a derecha. Con «Quitar animaciones» muestra el primer mensaje, fijo y sin brillo.
 * No es una región viva: el lector de pantalla no lee cada cambio.
 */
@Composable
fun EstadoRotativo(mensajes: List<String>, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    val animar = animacionesActivas()
    val estilo = MaterialTheme.typography.bodyMedium
    if (!animar) {
        Text(mensajes.first(), style = estilo, color = colores.tinta2, modifier = modifier)
        return
    }
    var indice by remember(mensajes) { mutableIntStateOf(0) }
    LaunchedEffect(mensajes) {
        var pasaron = 0L
        while (true) {
            delay(MILIS_POR_MENSAJE)
            pasaron += MILIS_POR_MENSAJE
            indice = indiceDeMensaje(pasaron, mensajes.size)
        }
    }
    val brillo = with(LocalDensity.current) { 120.dp.toPx() }
    val recorrido = with(LocalDensity.current) { 360.dp.toPx() }
    val x by rememberInfiniteTransition(label = "brillo").animateFloat(
        initialValue = -brillo,
        targetValue = recorrido,
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart),
        label = "brillo x",
    )
    val pincel = Brush.linearGradient(
        colors = listOf(colores.tinta2, colores.tinta, colores.tinta2),
        start = Offset(x, 0f),
        end = Offset(x + brillo, 0f),
    )
    val salto = with(LocalDensity.current) { 6.dp.roundToPx() }
    AnimatedContent(
        targetState = mensajes[indice.coerceIn(0, mensajes.lastIndex)],
        transitionSpec = {
            (fadeIn(tween(300)) + slideInVertically(tween(300)) { salto }) togetherWith
                (fadeOut(tween(200)) + slideOutVertically(tween(200)) { -salto })
        },
        modifier = modifier,
        label = "mensaje de estado",
    ) { mensaje ->
        Text(mensaje, style = estilo.copy(brush = pincel))
    }
}
