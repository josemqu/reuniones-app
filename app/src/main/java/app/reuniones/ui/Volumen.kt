package app.reuniones.ui

import android.graphics.Paint
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra

/** Pinta [path] de [color] con una sombra corrida [dy] y difuminada [radio], en px. */
internal fun DrawScope.conSombra(path: Path, color: Color, sombra: Color, dy: Float, radio: Float) {
    val pincel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color.toArgb()
        setShadowLayer(radio, 0f, dy, sombra.toArgb())
    }
    drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), pincel) }
}

/**
 * Relleno con volumen: luz desde arriba a la izquierda, un filo claro y una sombra suave debajo.
 * [enTinta] es para los botones de tinta, que se aclaran menos que los de papel.
 */
@Composable
fun Modifier.volumen(forma: Shape, color: Color, enTinta: Boolean = false, altura: Dp = 2.dp): Modifier {
    val colores = Pizarra.colores
    val claro = if (enTinta) lerp(color, Color.White, 0.28f) else colores.relieve
    return drawWithCache {
        val path = Path().apply { addOutline(forma.createOutline(size, layoutDirection, this@drawWithCache)) }
        // La inclinación sale del alto, no del ancho: en un botón largo la luz también viene de arriba.
        val corrida = size.height * 0.18f
        val relleno = Brush.linearGradient(
            0f to claro, 0.65f to color,
            start = Offset(size.width / 2 - corrida, 0f), end = Offset(size.width / 2 + corrida, size.height),
        )
        val filo = Brush.verticalGradient(0f to colores.luz.copy(alpha = colores.luz.alpha * if (enTinta) 0.35f else 1f), 0.5f to Color.Transparent)
        onDrawBehind {
            conSombra(path, color, colores.sombra.copy(alpha = if (enTinta) 0.32f else 0.22f), altura.toPx(), (altura * 2).toPx())
            drawPath(path, relleno)
            clipPath(path) { drawPath(path, filo, style = Stroke(2.dp.toPx())) }
        }
    }
}

/** Relleno plano con una sombra apenas visible. Es el de los imanes: se apoyan en la pizarra, sin brillo. */
@Composable
fun Modifier.planoConSombra(forma: Shape, color: Color): Modifier {
    val sombra = Pizarra.colores.sombra.copy(alpha = 0.28f)
    return drawWithCache {
        val path = Path().apply { addOutline(forma.createOutline(size, layoutDirection, this@drawWithCache)) }
        onDrawBehind { conSombra(path, color, sombra, 1.dp.toPx(), 2.dp.toPx()) }
    }
}

/** Mientras se aprieta, el botón se hunde un poco. */
@Composable
fun Modifier.hundir(fuente: InteractionSource): Modifier {
    val apretado by fuente.collectIsPressedAsState()
    val escala by animateFloatAsState(if (apretado) 0.95f else 1f, tween(120), label = "hundir")
    return graphicsLayer {
        scaleX = escala
        scaleY = escala
    }
}
