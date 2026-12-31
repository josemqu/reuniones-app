package app.reuniones.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra

/**
 * Las pestañas de una Reunión o de una Conversación: áreas de 52 dp, sin divisor. El trazo de 64×7 dp marca la activa
 * y acompaña al dedo mientras se desliza la página. [posicion] va de 0 a 1 entre las dos pestañas.
 * [titulos]: el texto de cada una, de strings.xml.
 */
@Composable
internal fun Pestanas(titulos: List<Int>, seleccionada: Int, posicion: () -> Float, onElegir: (Int) -> Unit) {
    val colores = Pizarra.colores
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            titulos.forEachIndexed { i, titulo ->
                val activa = i == seleccionada
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected = activa, role = Role.Tab, onClick = { onElegir(i) })
                        .padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(titulo),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (activa) colores.tinta else colores.tinta2,
                    )
                }
            }
        }
        // Mide lo mismo que una pestaña: correrlo su propio ancho lo lleva a la siguiente.
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(1f / titulos.size)
                .graphicsLayer { translationX = size.width * posicion() }
                .padding(bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Trazo(colores.tinta, ancho = 64.dp, alto = 7.dp)
        }
    }
}
