package app.reuniones.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra

private val FormaDeBoton = RoundedCornerShape(16.dp)

/** El botón principal: tinta con volumen. Al apretarlo se hunde. Con [peligro] es rojo: borra algo que no vuelve. Con [activo] en falso queda apagado: se ve pálido y no responde. */
@Composable
fun BotonDeTinta(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, alto: Dp = 48.dp, peligro: Boolean = false, activo: Boolean = true) {
    val colores = Pizarra.colores
    BotonConVolumen(
        texto, onClick, modifier, alto,
        fondo = if (peligro) colores.pendientes else colores.tinta,
        contenido = if (peligro) colores.sobrePendientes else colores.fondo,
        enTinta = true,
        activo = activo,
    )
}

/** El botón secundario: de papel, con volumen. */
@Composable
fun BotonSuave(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, alto: Dp = 48.dp) =
    BotonConVolumen(texto, onClick, modifier, alto, Pizarra.colores.riel, Pizarra.colores.tinta, enTinta = false)

@Composable
private fun BotonConVolumen(
    texto: String,
    onClick: () -> Unit,
    modifier: Modifier,
    alto: Dp,
    fondo: Color,
    contenido: Color,
    enTinta: Boolean,
    activo: Boolean = true,
) {
    val fuente = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = activo,
        modifier = modifier.alpha(if (activo) 1f else 0.4f).hundir(fuente).heightIn(min = alto).volumen(FormaDeBoton, fondo, enTinta),
        shape = FormaDeBoton,
        colors = ButtonDefaults.buttonColors(
            containerColor = Color.Transparent,
            contentColor = contenido,
            disabledContainerColor = Color.Transparent,
            disabledContentColor = contenido,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        interactionSource = fuente,
    ) { Text(texto, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** Un botón sin relleno, para cancelar o elegir lo menos importante. */
@Composable
fun BotonPlano(texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = Pizarra.colores.tinta) {
    TextButton(onClick = onClick, modifier = modifier.heightIn(min = 48.dp), shape = FormaDeBoton) {
        Text(texto, style = MaterialTheme.typography.labelLarge, color = color, textAlign = TextAlign.Center)
    }
}
