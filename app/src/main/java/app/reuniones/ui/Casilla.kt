package app.reuniones.ui

import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.padding
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.runtime.State
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra
import kotlin.math.PI
import kotlin.math.sin

// Cuadrados y tildes de una sola pasada, en 24×24. Casi iguales: la lista no parece impresa.
private val CUADRADOS = listOf(
    "M4.2 4.6C8.5 4 15 3.9 19.6 4.3 20.1 9 20.2 15 19.7 19.7 15 20.1 9 20.2 4.4 19.8 3.9 15 3.8 9 4.4 3.6",
    "M3.9 4.2C9 4.4 15 4.3 19.9 3.9 19.7 9 19.8 15 20.1 19.9 15 19.7 9 19.9 4.1 20.1 4.3 15 4.2 9 3.8 3.5",
    "M4.5 4.1C9 3.8 15 4.2 20 4.4 20.2 9 19.8 15 19.6 20 15 20.2 9 19.8 4 19.6 4.1 15 4.4 9 4.2 3.4",
    "M4 4.4C9 3.9 15 4 19.7 4.1 20 9 20.1 15 19.9 19.6 15 19.9 9 20.1 4.3 20 4 15 4 9 4.5 3.7",
)
private val TILDES = listOf(
    "M7.2 12.2C8.6 13.6 9.8 15 11 16.9 13.2 12 16.4 7.4 21.6 2.8",
    "M6.8 11.6C8.4 13 9.9 14.9 10.8 17.2 13.4 11.6 17 7 21.2 3.4",
    "M7 12.6C8.8 13.8 10 15.2 11.3 17 13 12.4 16 8 21.8 3.6",
)

/** Cuánto tarda en dibujarse el tilde. La raya que tacha el texto empieza cuando está por terminar. */
private const val MS_TILDE = 260

/**
 * Casilla dibujada con fibrón: 20 dp visibles y 48 dp para tocar. Al marcarla, el tilde se dibuja de izquierda a derecha.
 * Cada [orden] seguido usa otro cuadrado y otro tilde. Con [onCambio] nulo no se toca sola: la marca quien la contiene.
 */
@Composable
fun Casilla(marcada: Boolean, tinta: Color, modifier: Modifier = Modifier, orden: Int = 0, onCambio: ((Boolean) -> Unit)?) {
    val avance by animateFloatAsState(if (marcada) 1f else 0f, tween(if (marcada) MS_TILDE else 140), label = "tilde")
    val cuadrado = remember(orden) { medir(CUADRADOS[orden.mod(CUADRADOS.size)]) }
    val interior = remember(orden) { PathParser().parsePathString(CUADRADOS[orden.mod(CUADRADOS.size)]).toPath() }
    val colores = Pizarra.colores
    val tilde = remember(orden) { medir(TILDES[orden.mod(TILDES.size)]) }
    val fuente = remember { MutableInteractionSource() }
    val alTocar = if (onCambio == null) {
        Modifier
    } else {
        Modifier.size(48.dp).toggleable(marcada, fuente, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox, onValueChange = onCambio)
    }
    Box(modifier.then(alTocar), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(20.dp)) {
            // El interior va en la escala del trazo (24×24), con una sombra que lo despega del papel.
            scale(size.width / 24f, pivot = Offset.Zero) {
                conSombra(interior, colores.casilla, colores.sombra.copy(alpha = 0.25f), 1.2f, 1.6f)
            }
            fibron(cuadrado, 1f, tinta, 2.2.dp, orden)
            fibron(tilde, avance, tinta, 3.dp, orden)
        }
    }
}

/**
 * La casilla al principio de una fila: su centro cae en la misma vertical que los puntitos de [Vineta] y el texto
 * empieza donde el de ellos. El área para tocar sigue siendo de 48 dp: se sale del hueco y va por encima de lo de al lado.
 */
@Composable
fun CasillaDeFila(marcada: Boolean, tinta: Color, modifier: Modifier = Modifier, orden: Int = 0, onCambio: (Boolean) -> Unit) {
    Box(Modifier.zIndex(1f).padding(end = 8.dp).size(width = 12.dp, height = 48.dp), contentAlignment = Alignment.Center) {
        Casilla(marcada, tinta, modifier.requiredSize(48.dp), orden, onCambio)
    }
}

/** Cuánto está tachado un texto: al marcarlo espera al tilde y la raya corre de izquierda a derecha; al desmarcarlo se borra rápido. */
@Composable
fun avanceDelTachado(hecha: Boolean): State<Float> = animateFloatAsState(
    if (hecha) 1f else 0f,
    if (hecha) tween(450, delayMillis = MS_TILDE - 60, easing = FastOutSlowInEasing) else tween(180),
    label = "tachado",
)

private fun medir(trazo: String) = PathMeasure().apply { setPath(PathParser().parsePathString(trazo).toPath(), false) }

/** Dibuja hasta [avance] un trazo de 24×24 con el grosor desparejo de un fibrón. */
private fun DrawScope.fibron(trazo: PathMeasure, avance: Float, tinta: Color, ancho: Dp, orden: Int) {
    val escala = size.width / 24f
    trazoDeFibron(trazo.length * avance, trazo.length, 0.8f, tinta, ancho.toPx(), orden) { trazo.getPosition(it) * escala }
}

/** Recorre un trazo de a [paso]: más fino en las puntas y con un pulso leve en el medio. [orden] cambia el pulso. */
internal fun DrawScope.trazoDeFibron(
    hasta: Float,
    largo: Float,
    paso: Float,
    tinta: Color,
    ancho: Float,
    orden: Int,
    punto: (Float) -> Offset,
) {
    if (hasta <= 0f || largo <= 0f) return
    var desde = 0f
    var anterior = punto(0f)
    while (desde < hasta) {
        val s = minOf(desde + paso, hasta)
        val t = s / largo
        val grosor = ancho * (0.8f + 0.18f * sin(t * PI.toFloat()) + 0.06f * sin(t * 13f + orden * 2f))
        val actual = punto(s)
        drawLine(tinta, anterior, actual, grosor, StrokeCap.Round)
        anterior = actual
        desde = s
    }
}
