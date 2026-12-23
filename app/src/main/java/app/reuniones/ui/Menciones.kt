package app.reuniones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.Mencion
import app.reuniones.ui.theme.Pizarra

/** Cómo escuchar una Mención: si su audio suena ahora y qué hacer al tocar su chip. [conAudio] es falso sin Grabación que se pueda oír. */
class EscuchaDeMenciones(val suena: (Mencion) -> Boolean, val onTocar: (Mencion) -> Unit, val conAudio: Boolean = true)

/**
 * Un texto con el chip de su Mención en línea, al final de la última línea. Sin Mención (o sin [escucha]) es solo el texto.
 * El chip mide 24 dp de alto y su área táctil, 48 dp: la última línea queda de ese alto.
 */
@Composable
fun TextoConMencion(
    texto: String,
    mencion: Mencion?,
    tinta: Color,
    escucha: EscuchaDeMenciones?,
    estilo: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    /** Cuánto del texto está tachado, de 0 a 1. */
    tachado: Float = 0f,
    maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip,
) {
    var trazado by remember { mutableStateOf<TextLayoutResult?>(null) }
    val conTachado = modifier.drawWithContent {
        drawContent()
        trazado?.let { tachar(it, texto.length, tachado, tinta) }
    }
    if (mencion == null || escucha == null) {
        Text(texto, conTachado, color, style = estilo, maxLines = maxLines, overflow = overflow, onTextLayout = { trazado = it })
        return
    }
    val hora = formatoDuracion(mencion.inicio)
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    val estiloChip = MaterialTheme.typography.labelMedium
    val ancho = with(densidad) {
        // Ícono de 16 dp, 2 dp de aire y 6 dp de margen a cada lado, como en ChipHora.
        (medidor.measure(hora, estiloChip).size.width.toDp() + 30.dp).coerceAtLeast(48.dp).toSp()
    }
    val marcado = buildAnnotatedString {
        append(texto)
        append(" ")
        appendInlineContent(CHIP, hora)
    }
    val chip = mapOf(
        CHIP to InlineTextContent(Placeholder(ancho, with(densidad) { 48.dp.toSp() }, PlaceholderVerticalAlign.TextCenter)) {
            ChipHora(mencion, tinta, escucha.suena(mencion), escucha.conAudio) { escucha.onTocar(mencion) }
        },
    )
    Text(marcado, conTachado, color, style = estilo, inlineContent = chip, maxLines = maxLines, overflow = overflow, onTextLayout = { trazado = it })
}

/** Raya de fibrón sobre los primeros [largo] caracteres, renglón por renglón, hasta la fracción [avance]. */
private fun DrawScope.tachar(trazado: TextLayoutResult, largo: Int, avance: Float, tinta: Color) {
    if (avance <= 0f || largo == 0) return
    val ultimo = trazado.getLineForOffset(largo).coerceAtMost(trazado.lineCount - 1)
    val tramos = (0..ultimo).map { i ->
        trazado.getLineLeft(i) to if (i == ultimo) trazado.getHorizontalPosition(largo, true) else trazado.getLineRight(i)
    }
    var falta = tramos.sumOf { (desde, hasta) -> (hasta - desde).toDouble() }.toFloat() * avance
    val subir = trazado.layoutInput.style.fontSize.toPx() * 0.3f
    tramos.forEachIndexed { i, (desde, hasta) ->
        if (falta <= 0f) return
        val y = trazado.getLineBaseline(i) - subir
        drawLine(tinta, Offset(desde, y), Offset(desde + minOf(falta, hasta - desde), y), 2.5.dp.toPx(), StrokeCap.Round)
        falta -= hasta - desde
    }
}

private const val CHIP = "mencion"

/**
 * «▶ 14:39»: la hora de la Mención sobre el fondo de la pizarra, con la tinta de la parte. Alto visible 24 dp, área táctil 48 dp.
 * Mientras suena, el fondo es la tinta y el ícono, pausa. Sin audio ([conAudio] falso), el ícono es el de la Transcripción.
 * Lo usan el Resumen y «Tareas abiertas».
 */
@Composable
fun ChipHora(mencion: Mencion, tinta: Color, suena: Boolean, conAudio: Boolean, onClick: () -> Unit) {
    val colores = Pizarra.colores
    val hora = formatoDuracion(mencion.inicio)
    val accion = stringResource(
        when {
            !conAudio -> R.string.mencion_ver_transcripcion
            suena -> R.string.pausar
            else -> R.string.mencion_escuchar
        },
        hora,
    )
    val fuente = remember { MutableInteractionSource() }
    Box(
        Modifier
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .clickable(fuente, null, role = Role.Button, onClickLabel = accion) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(24.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (suena) tinta else colores.fondo)
                .indication(fuente, ripple())
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(
                    when {
                        !conAudio -> R.drawable.ic_description
                        suena -> R.drawable.ic_pause
                        else -> R.drawable.ic_play
                    },
                ),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = if (suena) colores.fondo else tinta,
            )
            Spacer(Modifier.width(2.dp))
            Text(hora, style = MaterialTheme.typography.labelMedium, color = if (suena) colores.fondo else tinta)
        }
    }
}
