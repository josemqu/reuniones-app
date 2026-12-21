package app.reuniones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.reuniones.reuniones.inicialHablante
import app.reuniones.reuniones.personaDe
import app.reuniones.ui.theme.Pizarra

/** El color del imán de un Hablante. Es el mismo en el Resumen, la Transcripción y la hoja de nombre. */
@Composable
fun colorDeHablante(hablante: Int): Color {
    val imanes = Pizarra.colores.imanes
    return imanes[(hablante - 1).mod(imanes.size)]
}

/**
 * Imán redondo de un Hablante: su color y la inicial de su nombre ("H" si todavía no tiene).
 * Los Hablantes con el mismo nombre son la misma persona y llevan el mismo color.
 */
@Composable
fun Iman(hablante: Int, nombres: Map<Int, String>, modifier: Modifier = Modifier, tamano: Dp = 26.dp) {
    Box(modifier.size(tamano).background(colorDeHablante(personaDe(hablante, nombres)), CircleShape), contentAlignment = Alignment.Center) {
        Text(inicialHablante(hablante, nombres), style = MaterialTheme.typography.labelMedium, color = Pizarra.colores.inicialIman)
    }
}
