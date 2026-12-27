package app.reuniones.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Firma del mundo "Pizarra": un trazo de fibrón ahusado, dibujado a mano.
private const val TRAZO = "M1.2 4.6C5 2.4 11 1.9 17 2.3c4 .3 7.6.6 9.8 1.5.9.4.7 2.2-.3 2.4" +
    "-3.2.6-8.6-.1-13.6.3-4.6.4-8.8 1.4-11 .8-1.1-.3-1.3-2-.7-2.7z"
// El fibrón apoyado una vez, en una caja de 12×12: seis puntos casi iguales, para que la lista no parezca impresa.
private val PUNTOS = listOf(
    "M8.38 6.11C8.34 6.74 8.07 7.43 7.64 7.9C7.22 8.38 6.48 8.94 5.86 8.97C5.23 9 4.3 8.56 3.88 8.09C3.46 7.61 3.31 6.75 3.33 6.11C3.35 5.48 3.58 4.73 4 4.26C4.42 3.79 5.22 3.31 5.86 3.29C6.5 3.27 7.42 3.66 7.84 4.13C8.26 4.6 8.41 5.49 8.38 6.11z",
    "M8.91 5.78C8.9 6.42 8.47 7.21 8 7.68C7.53 8.14 6.75 8.56 6.1 8.57C5.45 8.59 4.54 8.24 4.1 7.78C3.65 7.31 3.42 6.43 3.44 5.78C3.45 5.12 3.74 4.33 4.19 3.87C4.63 3.4 5.45 2.99 6.1 2.98C6.75 2.97 7.61 3.33 8.08 3.8C8.55 4.26 8.93 5.13 8.91 5.78z",
    "M9.01 5.94C9 6.63 8.73 7.53 8.26 7.99C7.79 8.46 6.87 8.73 6.2 8.72C5.53 8.7 4.71 8.36 4.24 7.9C3.78 7.43 3.41 6.59 3.4 5.94C3.4 5.28 3.76 4.42 4.23 3.96C4.69 3.5 5.52 3.19 6.2 3.17C6.89 3.14 7.85 3.36 8.32 3.82C8.79 4.28 9.02 5.24 9.01 5.94z",
    "M8.62 5.89C8.6 6.55 8.18 7.35 7.71 7.82C7.24 8.28 6.43 8.67 5.78 8.68C5.13 8.69 4.27 8.35 3.78 7.88C3.3 7.42 2.82 6.53 2.84 5.89C2.87 5.25 3.45 4.51 3.94 4.05C4.43 3.58 5.14 3.14 5.78 3.11C6.42 3.08 7.33 3.4 7.8 3.86C8.28 4.32 8.63 5.23 8.62 5.89z",
    "M8.79 5.95C8.78 6.63 8.33 7.52 7.84 7.96C7.35 8.41 6.49 8.62 5.83 8.61C5.17 8.61 4.38 8.36 3.87 7.91C3.37 7.47 2.82 6.62 2.81 5.95C2.79 5.28 3.27 4.33 3.77 3.89C4.28 3.46 5.14 3.35 5.83 3.35C6.52 3.34 7.41 3.44 7.91 3.88C8.4 4.31 8.8 5.27 8.79 5.95z",
    "M8.84 6.01C8.88 6.67 8.64 7.63 8.17 8.12C7.71 8.6 6.73 8.98 6.07 8.94C5.41 8.89 4.69 8.35 4.22 7.86C3.74 7.37 3.27 6.65 3.24 6.01C3.21 5.36 3.57 4.46 4.05 3.99C4.52 3.52 5.42 3.15 6.07 3.18C6.71 3.21 7.45 3.69 7.91 4.17C8.37 4.64 8.79 5.35 8.84 6.01z",
)
private const val GARABATO = "M6 26c18-14 34 4 52-6s30-12 56-4"

private val Enfatizada = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

/** Fracción visible del trazo: se dibuja de izquierda a derecha la primera vez. Sin animaciones, aparece de golpe. */
@Composable
private fun avanceDelTrazo(): Float {
    val context = LocalContext.current
    val sinAnimaciones = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    val avance = remember { Animatable(if (sinAnimaciones) 1f else 0f) }
    LaunchedEffect(Unit) { avance.animateTo(1f, tween(durationMillis = 250, easing = Enfatizada)) }
    return avance.value
}

/** Trazo de 28×8 dp que abre cada parte del Resumen. */
@Composable
fun Trazo(color: Color, modifier: Modifier = Modifier, ancho: Dp = 28.dp, alto: Dp = 8.dp) {
    val path = remember { PathParser().parsePathString(TRAZO).toPath() }
    val avance = avanceDelTrazo()
    Canvas(modifier.size(ancho, alto)) {
        clipRect(right = size.width * avance) {
            scale(size.width / 28f, size.height / 8f, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path, color)
            }
        }
    }
}

/** Viñeta de un punto del Resumen: un puntito de fibrón de unos 5,6 dp en una caja de 12 dp. Cada [orden] seguido usa otra variante. */
@Composable
fun Vineta(color: Color, orden: Int, modifier: Modifier = Modifier) {
    val path = remember(orden) { PathParser().parsePathString(PUNTOS[orden.mod(PUNTOS.size)]).toPath() }
    Canvas(modifier.size(12.dp)) {
        scale(size.width / 12f, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, color) }
    }
}

/** Garabato del estado vacío. */
@Composable
fun Garabato(color: Color, modifier: Modifier = Modifier) {
    val path = remember { PathParser().parsePathString(GARABATO).toPath() }
    val avance = avanceDelTrazo()
    Canvas(modifier.size(120.dp, 40.dp)) {
        val escala = size.width / 120f
        clipRect(right = size.width * avance) {
            scale(escala, escala, pivot = androidx.compose.ui.geometry.Offset.Zero) {
                drawPath(path, color, style = Stroke(width = 9f, cap = StrokeCap.Round))
            }
        }
    }
}
