package app.reuniones.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra

/** Llegada rápida y frenada larga, sin rebote. */
internal val Llegada = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)

/**
 * Fondo de color que se pinta de izquierda a derecha la primera vez que aparece; [orden] escalona varias franjas.
 * El contenido se lee desde el principio: solo se mueve el color. Con «Quitar animaciones» aparece de golpe.
 */
@Composable
fun Modifier.franja(color: Color, orden: Int = 0, animar: Boolean = true): Modifier {
    val avance = avanceDeFranja(orden, animar)
    return drawBehind { drawRect(color, size = Size(size.width * avance(), size.height)) }
}

/** Cuánto del ancho de una franja o de un papel ya está pintado, de 0 a 1. */
@Composable
internal fun avanceDeFranja(orden: Int, animar: Boolean = true): () -> Float {
    val activas = animacionesActivas()
    var pintada by rememberSaveable { mutableStateOf(!animar || !activas) }
    val avance = remember { Animatable(if (pintada) 1f else 0f) }
    LaunchedEffect(Unit) {
        avance.animateTo(1f, tween(durationMillis = 550, delayMillis = orden * 90, easing = Llegada))
        pintada = true
    }
    return { avance.value }
}

/** Ensancha el contenido [margen] a cada lado, para que llegue a los bordes de la pantalla aunque la lista tenga margen. */
fun Modifier.sangrar(margen: Dp): Modifier = layout { medible, limites ->
    val extra = margen.roundToPx()
    val ancho = limites.maxWidth + extra * 2
    val puesto = medible.measure(limites.copy(minWidth = ancho, maxWidth = ancho))
    layout(limites.maxWidth, puesto.height) { puesto.place(-extra, 0) }
}

/** El punto rojo de Grabando. Late mientras se graba. */
@Composable
fun PuntoGrabando(tamano: Dp, modifier: Modifier = Modifier) {
    val escala = if (animacionesActivas()) {
        rememberInfiniteTransition(label = "punto").animateFloat(
            initialValue = 1f,
            targetValue = 0.6f,
            animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
            label = "latido",
        )
    } else {
        null
    }
    Box(
        modifier.size(tamano)
            .graphicsLayer {
                val e = escala?.value ?: 1f
                scaleX = e
                scaleY = e
            }
            .background(Pizarra.colores.grabando, CircleShape),
    )
}
