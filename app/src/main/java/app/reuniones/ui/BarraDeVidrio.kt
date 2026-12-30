package app.reuniones.ui

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import app.reuniones.R
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toIntSize
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.delay

/** El desenfoque necesita Android 12. Antes, la barra es casi opaca. */
private val HAY_DESENFOQUE = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

/** Lo que pasa por detrás de una [BarraDeVidrio]: el contenido se marca con [detrasDelVidrio]. */
class FondoDeVidrio internal constructor(internal val capa: GraphicsLayer) {
    internal var origen by mutableStateOf(Offset.Zero)
}

@Composable
fun rememberFondoDeVidrio(): FondoDeVidrio {
    val capa = rememberGraphicsLayer()
    return remember(capa) { FondoDeVidrio(capa) }
}

/** Dibuja el contenido y lo guarda para que la barra lo muestre desenfocado. */
fun Modifier.detrasDelVidrio(fondo: FondoDeVidrio): Modifier =
    if (!HAY_DESENFOQUE) {
        this
    } else {
        onGloballyPositioned { fondo.origen = it.positionInRoot() }.drawWithContent {
            fondo.capa.record { this@drawWithContent.drawContent() }
            drawLayer(fondo.capa)
        }
    }

/**
 * Barra flotante de vidrio esmerilado: toma el color de lo que pasa por detrás.
 * [alMoverse] lee lo que mueve el contenido (el desplazamiento de la lista), para que el vidrio se vuelva a dibujar con él.
 */
@Composable
fun BarraDeVidrio(fondo: FondoDeVidrio, modifier: Modifier = Modifier, alMoverse: () -> Unit = {}, contenido: @Composable RowScope.() -> Unit) {
    val colores = Pizarra.colores
    val forma = remember { RoundedCornerShape(32.dp) }
    val desenfocada = rememberGraphicsLayer()
    var lugar by remember { mutableStateOf(Offset.Zero) }
    Row(
        modifier
            .onGloballyPositioned { lugar = it.positionInRoot() }
            .drawBehind {
                alMoverse()
                val path = Path().apply { addOutline(forma.createOutline(size, layoutDirection, this@drawBehind)) }
                conSombra(path, colores.fondo, colores.sombra.copy(alpha = 0.22f), 6.dp.toPx(), 16.dp.toPx())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    desenfocada.renderEffect = esmerilado(18.dp.toPx())
                    desenfocada.record(size = size.toIntSize()) {
                        drawRect(colores.fondo)
                        translate(fondo.origen.x - lugar.x, fondo.origen.y - lugar.y) { drawLayer(fondo.capa) }
                    }
                    clipPath(path) {
                        drawLayer(desenfocada)
                        drawRect(colores.fondo.copy(alpha = 0.58f))
                    }
                } else {
                    drawPath(path, colores.fondo.copy(alpha = 0.96f))
                }
                clipPath(path) {
                    drawPath(path, Brush.verticalGradient(listOf(colores.luz, colores.luz.copy(alpha = colores.luz.alpha * 0.4f))), style = Stroke(2.dp.toPx()))
                }
            }
            .padding(8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = contenido,
    )
}

/** Desenfoque con los colores un poco más vivos, para que no quede gris. */
@RequiresApi(Build.VERSION_CODES.S)
private fun esmerilado(radio: Float) = RenderEffect.createColorFilterEffect(
    android.graphics.ColorMatrixColorFilter(ColorMatrix().apply { setToSaturation(1.7f) }.values),
    RenderEffect.createBlurEffect(radio, radio, Shader.TileMode.CLAMP),
).asComposeRenderEffect()

/** Un reflejo que cruza el botón al aparecer y después cada tanto. Entre un cruce y otro no se redibuja nada. */
@Composable
fun Modifier.reflejo(color: Color): Modifier {
    if (!animacionesActivas()) return this
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(ENTRE_REFLEJOS_MS)
            avance.snapTo(0f)
            avance.animateTo(1f, tween(1100))
        }
    }
    return drawWithContent {
        drawContent()
        val t = avance.value
        if (t > 0f && t < 1f) {
            val ancho = size.width * 0.34f
            val x = -ancho * 1.5f + (size.width + ancho * 3f) * t
            clipRect {
                drawRect(
                    Brush.linearGradient(listOf(Color.Transparent, color, Color.Transparent), Offset(x, 0f), Offset(x + ancho, size.height * 0.35f)),
                    size = Size(size.width, size.height),
                )
            }
        }
    }
}

private const val ENTRE_REFLEJOS_MS = 5000L

/** «Grabar», para una [BarraDeVidrio]. El punto rojo es plano: sin brillo ni volumen. */
@Composable
fun BotonGrabar(onClick: () -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier.clip(RoundedCornerShape(26.dp)).background(colores.tinta).reflejo(colores.fondo.copy(alpha = 0.3f))
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 52.dp).padding(start = 18.dp, end = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(16.dp).background(colores.grabando, CircleShape))
        Text(stringResource(R.string.grabar), style = MaterialTheme.typography.labelLarge, color = colores.fondo, maxLines = 1)
    }
}
