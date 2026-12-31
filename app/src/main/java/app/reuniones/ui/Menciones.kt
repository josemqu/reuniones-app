package app.reuniones.ui

import kotlin.math.sin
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
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.Mencion
import app.reuniones.ui.theme.Pizarra

/** Cómo escuchar una Mención: si su audio suena ahora y qué hacer al tocar su chip. [conAudio] es falso sin Grabación que se pueda oír. */
class EscuchaDeMenciones(
    val suena: (Mencion) -> Boolean,
    val onTocar: (Mencion) -> Unit,
    val conAudio: Boolean = true,
    /** Lo que dice el chip. Sin esto, la hora de la Grabación. Una Conversación pone la hora del mensaje, o vacío (null) si todavía no se leyó. */
    val etiqueta: ((Mencion) -> String?)? = null,
    /** El ícono del chip cuando no suena: en una Conversación, el de un mensaje de chat o el de reproducir si es un audio. Sin esto, el de reproducir o el de la Transcripción. */
    val icono: ((Mencion) -> Int)? = null,
    /** Lo que lee TalkBack al tocar el chip, con la etiqueta como argumento: «Ver el mensaje de las 14:27». Sin esto, el de la Grabación. */
    val accion: ((Mencion) -> Int)? = null,
) {
    /** Lo que dice el chip de [mencion]. Vacío (null) si todavía no se sabe: va el texto solo, porque un chip sin texto cierra la app. */
    fun textoDelChip(mencion: Mencion): String? =
        (if (etiqueta == null) formatoDuracion(mencion.inicio) else etiqueta.invoke(mencion))?.takeIf { it.isNotEmpty() }
}

/**
 * Un texto con el chip de su Mención en línea, al final de la última línea. Sin Mención (o sin [escucha]) es solo el texto.
 * El chip mide 24 dp de alto, casi como un renglón: no separa ni junta las líneas. Su área táctil llega a 48 dp sin ocupar lugar.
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
    val hora = if (mencion == null) null else escucha?.textoDelChip(mencion)
    if (mencion == null || escucha == null || hora == null) {
        Text(texto, conTachado, color, style = estilo, maxLines = maxLines, overflow = overflow, onTextLayout = { trazado = it })
        return
    }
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
        CHIP to InlineTextContent(Placeholder(ancho, with(densidad) { 24.dp.toSp() }, PlaceholderVerticalAlign.TextCenter)) {
            ChipHora(mencion, tinta, escucha.suena(mencion), escucha.conAudio, etiqueta = hora, icono = escucha.icono?.invoke(mencion), accion = escucha.accion?.invoke(mencion)) { escucha.onTocar(mencion) }
        },
    )
    Text(marcado, conTachado, color, style = estilo, inlineContent = chip, maxLines = maxLines, overflow = overflow, onTextLayout = { trazado = it })
}

/**
 * Raya de fibrón sobre los primeros [largo] caracteres, renglón por renglón, hasta la fracción [avance].
 * Hecha a mano: se pasa un poco del texto, ondula apenas y cada renglón sale distinto.
 */
private fun DrawScope.tachar(trazado: TextLayoutResult, largo: Int, avance: Float, tinta: Color) {
    if (avance <= 0f || largo == 0) return
    val ultimo = trazado.getLineForOffset(largo).coerceAtMost(trazado.lineCount - 1)
    val sobra = 2.dp.toPx()
    val tramos = (0..ultimo).map { i ->
        val hasta = if (i == ultimo) trazado.getHorizontalPosition(largo, true) else trazado.getLineRight(i)
        trazado.getLineLeft(i) - sobra to hasta + sobra
    }
    var falta = tramos.sumOf { (desde, hasta) -> (hasta - desde).toDouble() }.toFloat() * avance
    val subir = trazado.layoutInput.style.fontSize.toPx() * 0.3f
    tramos.forEachIndexed { i, (desde, hasta) ->
        if (falta <= 0f) return
        val y = trazado.getLineBaseline(i) - subir
        val ancho = hasta - desde
        val pulso = largo + i * 3
        val inclina = if (pulso % 2 == 0) 1.dp.toPx() else -0.8f.dp.toPx()
        trazoDeFibron(minOf(falta, ancho), ancho, 4.dp.toPx(), tinta, 2.8.dp.toPx(), pulso) { x ->
            Offset(desde + x, y + inclina * (0.5f - x / ancho) + 0.8.dp.toPx() * sin(x / 34.dp.toPx() + pulso))
        }
        falta -= ancho
    }
}

private const val CHIP = "mencion"

/**
 * «▶ 14:39»: la hora de la Mención sobre el fondo de la pizarra, con la tinta de la parte. Se ve de 24 dp de alto; su área táctil es de 48 dp.
 * Mientras suena, el fondo es la tinta y el ícono, pausa. Sin audio ([conAudio] falso), el ícono es el de la Transcripción.
 * Lo usan el Resumen y «Tareas abiertas».
 */
@Composable
fun ChipHora(
    mencion: Mencion,
    tinta: Color,
    suena: Boolean,
    conAudio: Boolean,
    /** Lo que dice el chip. Sin esto, la hora de la Grabación. */
    etiqueta: String? = null,
    /** El ícono mientras no suena. Sin esto, reproducir, o el de la Transcripción si no hay audio. */
    icono: Int? = null,
    /** El texto de TalkBack, con la etiqueta como argumento. Sin esto, el de la Grabación. */
    accion: Int? = null,
    onClick: () -> Unit,
) {
    val colores = Pizarra.colores
    val hora = etiqueta ?: formatoDuracion(mencion.inicio)
    val accionLeida = stringResource(
        when {
            accion != null && !suena -> accion
            !conAudio -> R.string.mencion_ver_transcripcion
            suena -> R.string.pausar
            else -> R.string.mencion_escuchar
        },
        hora,
    )
    val fuente = remember { MutableInteractionSource() }
    Box(
        Modifier
            // Sobresale 12 dp arriba y abajo del lugar de 24 dp que le da el texto.
            .requiredHeight(48.dp)
            .widthIn(min = 48.dp)
            .clickable(fuente, null, role = Role.Button, onClickLabel = accionLeida) { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .height(24.dp)
                .hundir(fuente)
                .volumen(RoundedCornerShape(8.dp), if (suena) tinta else colores.fondo, enTinta = suena, altura = 1.dp)
                .clip(RoundedCornerShape(8.dp))
                .indication(fuente, ripple())
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(
                    when {
                        suena -> R.drawable.ic_pause
                        icono != null -> icono
                        !conAudio -> R.drawable.ic_description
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
