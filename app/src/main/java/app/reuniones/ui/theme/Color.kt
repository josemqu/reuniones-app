package app.reuniones.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Mundo "Pizarra de oficina". Ver DESIGN.md. Sin Dynamic Color: la pizarra es la identidad.

/** Colores propios que Material 3 no tiene: tintas de las partes del Resumen e imanes de Hablantes. */
@Immutable
data class ReunionesColors(
    val fondo: Color,
    val riel: Color,
    val tinta: Color,
    val tinta2: Color,
    val divisor: Color,
    val chip: Color,
    val temas: Color,
    val decisiones: Color,
    val tareas: Color,
    val pendientes: Color,
    val grabando: Color,
    val imanes: List<Color>,
    val inicialIman: Color,
    /** Texto e ícono sobre el relleno rojo de Grabando (botón Terminar). */
    val sobreGrabando: Color,
    /** Texto e ícono sobre el relleno de Pendientes (paso con fallo). */
    val sobrePendientes: Color,
)

val PizarraClara = ReunionesColors(
    fondo = Color(0xFFF6F7F4),
    riel = Color(0xFFECEEE9),
    tinta = Color(0xFF1E2226),
    tinta2 = Color(0xFF565D64),
    divisor = Color(0xFFE1E4DE),
    chip = Color(0xFFECEEE9),
    temas = Color(0xFF1E2226),
    decisiones = Color(0xFF1E7A4C),
    tareas = Color(0xFF1F4FB8),
    pendientes = Color(0xFFC8312B),
    grabando = Color(0xFFD3352B),
    imanes = listOf(Color(0xFF8A6508), Color(0xFF6B4FA3), Color(0xFF1A6F8C), Color(0xFFA8336E)),
    inicialIman = Color(0xFFFFFFFF),
    sobreGrabando = Color(0xFFFFFFFF),
    sobrePendientes = Color(0xFFFFFFFF),
)

val PizarronVerde = ReunionesColors(
    fondo = Color(0xFF1C2622),
    riel = Color(0xFF27332E),
    tinta = Color(0xFFE9ECE6),
    tinta2 = Color(0xFFA6B0AA),
    divisor = Color(0xFF33413B),
    chip = Color(0xFF2C3934),
    temas = Color(0xFFE9ECE6),
    decisiones = Color(0xFF7CCB98),
    tareas = Color(0xFF93B2F2),
    pendientes = Color(0xFFF2897C),
    grabando = Color(0xFFF2675B),
    imanes = listOf(Color(0xFFE2B84A), Color(0xFFB39AE6), Color(0xFF6CC3E0), Color(0xFFE07AAE)),
    inicialIman = Color(0xFF1C2622),
    sobreGrabando = Color(0xFF1C2622),
    sobrePendientes = Color(0xFF1C2622),
)

internal val LocalReunionesColors = staticCompositionLocalOf { PizarraClara }

internal fun esquemaClaro() = lightColorScheme(
    primary = PizarraClara.tinta,
    onPrimary = PizarraClara.fondo,
    primaryContainer = PizarraClara.riel,
    onPrimaryContainer = PizarraClara.tinta,
    secondary = PizarraClara.tareas,
    onSecondary = Color.White,
    background = PizarraClara.fondo,
    onBackground = PizarraClara.tinta,
    surface = PizarraClara.fondo,
    onSurface = PizarraClara.tinta,
    surfaceVariant = PizarraClara.riel,
    onSurfaceVariant = PizarraClara.tinta2,
    surfaceContainer = PizarraClara.riel,
    surfaceContainerHigh = PizarraClara.riel,
    surfaceContainerLow = Color(0xFFFFFFFF),
    outline = PizarraClara.tinta2,
    outlineVariant = PizarraClara.divisor,
    error = PizarraClara.pendientes,
    onError = PizarraClara.sobrePendientes,
    errorContainer = Color(0xFFFBE9E7),
    onErrorContainer = PizarraClara.pendientes,
    inverseSurface = PizarraClara.tinta,
    inverseOnSurface = PizarraClara.fondo,
    scrim = Color(0xFF0A0F0C),
)

internal fun esquemaOscuro() = darkColorScheme(
    primary = PizarronVerde.tinta,
    onPrimary = PizarronVerde.fondo,
    primaryContainer = PizarronVerde.riel,
    onPrimaryContainer = PizarronVerde.tinta,
    secondary = PizarronVerde.tareas,
    onSecondary = PizarronVerde.fondo,
    background = PizarronVerde.fondo,
    onBackground = PizarronVerde.tinta,
    surface = PizarronVerde.fondo,
    onSurface = PizarronVerde.tinta,
    surfaceVariant = PizarronVerde.riel,
    onSurfaceVariant = PizarronVerde.tinta2,
    surfaceContainer = PizarronVerde.riel,
    surfaceContainerHigh = PizarronVerde.riel,
    surfaceContainerLow = Color(0xFF222D29),
    outline = PizarronVerde.tinta2,
    outlineVariant = PizarronVerde.divisor,
    error = PizarronVerde.pendientes,
    onError = PizarronVerde.sobrePendientes,
    errorContainer = Color(0xFF3A2925),
    onErrorContainer = PizarronVerde.pendientes,
    inverseSurface = PizarronVerde.tinta,
    inverseOnSurface = PizarronVerde.fondo,
    scrim = Color(0xFF0A0F0C),
)
