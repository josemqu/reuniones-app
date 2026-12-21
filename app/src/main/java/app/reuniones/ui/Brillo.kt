package app.reuniones.ui

import android.provider.Settings
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import app.reuniones.ui.theme.Pizarra

/**
 * Brillo que cruza un texto de izquierda a derecha: la app está trabajando.
 * El texto se dibuja en tinta2 y la franja lo enciende con la tinta plena: más contraste, no menos.
 * Solo pinta sobre las letras, no sobre el fondo.
 * Sin animaciones del sistema, no hace nada.
 */
@Composable
fun Modifier.brillo(activo: Boolean = true): Modifier {
    if (!activo) return this
    val context = LocalContext.current
    val sinAnimaciones = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    if (sinAnimaciones) return this
    val luz = Pizarra.colores.tinta
    val avance by rememberInfiniteTransition(label = "brillo").animateFloat(
        initialValue = -0.5f,
        targetValue = 1.5f,
        animationSpec = infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart),
        label = "avance",
    )
    return this
        .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val ancho = size.width * 0.6f
            val centro = size.width * avance
            drawRect(
                Brush.linearGradient(
                    listOf(Color.Transparent, luz, Color.Transparent),
                    start = Offset(centro - ancho / 2, 0f),
                    end = Offset(centro + ancho / 2, 0f),
                ),
                blendMode = BlendMode.SrcAtop,
            )
        }
}
