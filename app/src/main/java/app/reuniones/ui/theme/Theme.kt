package app.reuniones.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val ReunionesShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Sigue el modo claro u oscuro del teléfono. */
@Composable
fun ReunionesTheme(
    oscuro: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val assets = LocalContext.current.assets
    val tipografia = remember(assets) { reunionesTypography(assets) }
    CompositionLocalProvider(LocalReunionesColors provides if (oscuro) PizarronVerde else PizarraClara) {
        MaterialTheme(
            colorScheme = if (oscuro) esquemaOscuro() else esquemaClaro(),
            typography = tipografia,
            shapes = ReunionesShapes,
            content = content,
        )
    }
}

object Pizarra {
    val colores: ReunionesColors
        @Composable @ReadOnlyComposable
        get() = LocalReunionesColors.current
}
