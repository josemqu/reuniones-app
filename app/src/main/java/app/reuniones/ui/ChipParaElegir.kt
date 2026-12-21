package app.reuniones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.draw.clip
import androidx.compose.material3.ripple
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra

/**
 * Un chip de 32 dp, radio 8, con fondo chip; elegido, con fondo tinta. El área táctil es de 48 dp.
 * Con [elegido] en null es un botón (no queda elegido). [adelante] va antes del texto, por ejemplo un imán.
 */
@Composable
fun ChipParaElegir(
    texto: String,
    elegido: Boolean?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    adelante: (@Composable () -> Unit)? = null,
) {
    val colores = Pizarra.colores
    val marcado = elegido == true
    // El área táctil es de 48 dp, pero la onda del toque queda dentro del chip, no en el recuadro de 48.
    val fuente = remember { MutableInteractionSource() }
    val forma = RoundedCornerShape(8.dp)
    val toque = if (elegido == null) {
        Modifier.clickable(fuente, null, role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected = elegido, interactionSource = fuente, indication = null, role = Role.RadioButton, onClick = onClick)
    }
    Box(modifier.heightIn(min = 48.dp).then(toque), contentAlignment = Alignment.Center) {
        Row(
            Modifier
                .height(32.dp)
                .clip(forma)
                .background(if (marcado) colores.tinta else colores.chip)
                .indication(fuente, ripple())
                .padding(start = if (adelante != null) 6.dp else 12.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (adelante != null) {
                adelante()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                texto,
                style = MaterialTheme.typography.labelLarge,
                color = if (marcado) colores.fondo else colores.tinta,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
