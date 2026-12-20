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
