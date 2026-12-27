package app.reuniones.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import android.graphics.Typeface as AndroidTypeface
import androidx.compose.ui.text.font.Typeface as ComposeTypeface

// Roboto Flex variable, empaquetada en assets/fonts (licencia OFL en licencias/).
// Cada estilo arma su propia cara con peso (wght) y ancho (wdth) fijos.
// Se arma desde assets con Typeface.Builder porque así Android respeta el eje de ancho.
private const val ARCHIVO = "fonts/roboto_flex.ttf"

private fun cara(assets: AssetManager, peso: Int, ancho: Int): FontFamily {
    val typeface = AndroidTypeface.Builder(assets, ARCHIVO)
        .setFontVariationSettings("'wght' $peso, 'wdth' $ancho")
        .build()
    return FontFamily(ComposeTypeface(typeface))
}

// Números tabulares en todo: horas y duraciones quedan alineadas en columna.
private const val TNUM = "tnum"

private fun AssetManager.estilo(peso: Int, ancho: Int, tamano: Int, alto: Float, tracking: Float = 0f) = TextStyle(
    fontFamily = cara(this, peso, ancho),
    fontWeight = FontWeight(peso),
    fontSynthesis = FontSynthesis.None,
    fontSize = tamano.sp,
    lineHeight = (tamano * alto).sp,
    letterSpacing = tracking.em,
    fontFeatureSettings = TNUM,
)

/** El número del día en la hoja de calendario de la Lista. */
fun estiloDiaDeCalendario(assets: AssetManager) = assets.estilo(800, 80, 38, 1f, -0.02f)

/** Títulos angostos (wdth 80) y pesados; cuerpo y etiquetas a ancho normal; cronómetro muy angosto. */
fun reunionesTypography(assets: AssetManager) = with(assets) {
    Typography(
        displayLarge = estilo(300, 75, 88, 1f, -0.02f), // cronómetro
        headlineLarge = estilo(800, 80, 26, 1.15f, -0.015f),
        headlineMedium = estilo(800, 82, 24, 1.2f),
        headlineSmall = estilo(800, 82, 22, 1.2f),
        titleLarge = estilo(750, 82, 21, 1.25f, -0.01f),
        titleMedium = estilo(620, 100, 16, 1.35f),
        titleSmall = estilo(800, 80, 14, 1.3f, 0.07f), // título de parte del Resumen, en mayúsculas
        bodyLarge = estilo(400, 100, 16, 1.45f),
        bodyMedium = estilo(400, 100, 14, 1.45f),
        bodySmall = estilo(400, 100, 13, 1.4f),
        labelLarge = estilo(650, 100, 16, 1.25f),
        labelMedium = estilo(650, 100, 14, 1.25f),
        labelSmall = estilo(600, 100, 13, 1.25f),
    )
}
