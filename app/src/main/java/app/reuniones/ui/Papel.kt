package app.reuniones.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra
import kotlin.math.sin
import kotlin.random.Random

// Papel rasgado a mano: el borde del header y los papeles apilados del Resumen.

/** Cuánto lugar ocupa el borde rasgado del header por encima de la lista. El contenido empieza más abajo. */
val ALTO_BORDE_RASGADO = 24.dp

/** Cuánto sube el borde de un papel por encima de su lugar: tapa el final del papel anterior. */
private val SUBE_BORDE = 18.dp

/**
 * Los puntos de un borde rasgado de [ancho] px, a unos 9 dp de la línea de base. La misma [semilla] da siempre el mismo borde.
 * [fibra] corre el borde unos 3 dp: es la capa clara que asoma donde el papel se abrió.
 */
private fun Density.puntosRasgados(ancho: Float, semilla: Int, fibra: Boolean): List<Offset> {
    val azar = Random(semilla * 31 + 7)
    val fases = List(3) { azar.nextFloat() * 6.28f }
    return buildList {
        var x = 0f
        while (true) {
            val d = x / density
            val onda = 0.9f * sin(d / 47f + fases[0]) + 0.5f * sin(d / 17f + fases[1]) + 0.35f * sin(d / 6.3f + fases[2])
            val pelusa = azar.nextFloat() * 2.2f - 1.1f
            val corrida = azar.nextFloat() * 2.4f - 0.6f
            val y = 9f + 3.2f * onda + pelusa + if (fibra) 3.4f + corrida else 0f
            add(Offset(x, y * density))
            if (x >= ancho) break
            x = minOf(ancho, x + (3f + azar.nextFloat() * 5f) * density)
        }
    }
}

/** Una hoja cuyo borde rasgado cuelga en [base] y que sigue hasta [fondo], para arriba o para abajo. [signo] es 1 si cuelga y -1 si sube. */
private fun hoja(puntos: List<Offset>, base: Float, signo: Int, fondo: Float) = Path().apply {
    moveTo(puntos.first().x, fondo)
    puntos.forEach { lineTo(it.x, base + signo * it.y) }
    lineTo(puntos.last().x, fondo)
    close()
}

private fun linea(puntos: List<Offset>, base: Float, signo: Int) = Path().apply {
    puntos.forEachIndexed { i, p -> if (i == 0) moveTo(p.x, base + signo * p.y) else lineTo(p.x, base + signo * p.y) }
}

/**
 * El final del header como una hoja cortada a mano. Va encima de la lista, pegado arriba.
 * [desplazado] va de 0 (lista arriba de todo) a 1: la sombra crece porque el contenido pasa por debajo.
 */
@Composable
fun BordeDelHeader(desplazado: () -> Float, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Box(
        modifier.fillMaxWidth().height(ALTO_BORDE_RASGADO).drawWithCache {
            val arriba = -20.dp.toPx()
            val puntos = puntosRasgados(size.width, 1, fibra = false)
            val papel = hoja(puntos, 0f, 1, arriba)
            val fibra = hoja(puntosRasgados(size.width, 1, fibra = true), 0f, 1, arriba)
            val filo = linea(puntos, 0f, 1)
            onDrawBehind {
                val s = desplazado()
                clipRect(top = 0f, bottom = size.height + 24.dp.toPx()) {
                    conSombra(fibra, colores.fibra, colores.sombra.copy(alpha = 0.16f + 0.22f * s), (1 + 4 * s).dp.toPx(), (2 + 6 * s).dp.toPx())
                    drawPath(papel, colores.fondo)
                    drawPath(filo, colores.filo, style = Stroke(0.8.dp.toPx()))
                }
            }
        },
    )
}

/** Lugar que un [papelSuelto] necesita arriba y abajo para sus bordes, fuera del contenido. */
val ARRIBA_DE_PAPEL_SUELTO = 18.dp
val ABAJO_DE_PAPEL_SUELTO = ALTO_BORDE_RASGADO

/**
 * Un papel solo, rasgado arriba y abajo, con su sombra. El color se pinta de izquierda a derecha según [pintado].
 * Con [rasgadoArriba] en false sale de abajo del header, que ya tiene su propio borde.
 */
@Composable
internal fun Modifier.papelSuelto(color: Color, semilla: Int, rasgadoArriba: Boolean = true, pintado: () -> Float): Modifier {
    val colores = Pizarra.colores
    return drawWithCache {
        fun contorno(fibra: Boolean) = Path().apply {
            val techo = ARRIBA_DE_PAPEL_SUELTO.toPx()
            val piso = size.height - ABAJO_DE_PAPEL_SUELTO.toPx()
            if (rasgadoArriba) {
                puntosRasgados(size.width, semilla, fibra).forEachIndexed { i, p -> if (i == 0) moveTo(p.x, techo - p.y) else lineTo(p.x, techo - p.y) }
            } else {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
            }
            puntosRasgados(size.width, semilla + 1, fibra).asReversed().forEach { lineTo(it.x, piso + it.y) }
            close()
        }
        val papel = contorno(fibra = false)
        val fibra = contorno(fibra = true)
        onDrawBehind {
            clipRect(top = -8.dp.toPx(), right = size.width * pintado(), bottom = size.height + 8.dp.toPx()) {
                conSombra(fibra, colores.fibra, colores.sombra.copy(alpha = 0.24f), 2.dp.toPx(), 5.dp.toPx())
                drawPath(papel, color)
            }
        }
    }
}

/** Una hoja que sube desde el borde de abajo de la pantalla: rasgada arriba. Necesita [ARRIBA_DE_PAPEL_SUELTO] para su borde. */
@Composable
internal fun Modifier.papelDesdeAbajo(color: Color, semilla: Int): Modifier {
    val colores = Pizarra.colores
    return drawWithCache {
        val base = ARRIBA_DE_PAPEL_SUELTO.toPx()
        val papel = hoja(puntosRasgados(size.width, semilla, fibra = false), base, -1, size.height)
        val fibra = hoja(puntosRasgados(size.width, semilla, fibra = true), base, -1, size.height)
        onDrawBehind {
            conSombra(fibra, colores.fibra, colores.sombra.copy(alpha = 0.27f), -2.dp.toPx(), 5.dp.toPx())
            drawPath(papel, color)
        }
    }
}

/** Un papel de la pila: su título queda a la vista mientras los de abajo lo tapan. */
class Papel(val color: Color, val titulo: @Composable () -> Unit, val cuerpo: @Composable () -> Unit)

/** Dónde está la lista que contiene la pila. La llena la lista con `onPlaced`. */
class VistaDeLaLista {
    var coordenadas: LayoutCoordinates? = null
}

/**
 * Papeles rasgados, uno sobre otro. Al desplazar, cada papel frena arriba con su título a la vista y el siguiente se
 * desliza por encima. Uno más alto que la pantalla corre bajo su propio título hasta el final antes de frenar.
 * El color se pinta de izquierda a derecha la primera vez. [primeroRasgado]: hay algo arriba del primer papel.
 */
@Composable
fun PapelesApilados(vista: VistaDeLaLista, papeles: List<Papel>, modifier: Modifier = Modifier, primeroRasgado: Boolean = false) {
    Layout(
        modifier = modifier,
        content = {
            papeles.forEachIndexed { i, papel ->
                val pintado = avanceDeFranja(i)
                // Un papel tapa de verdad: el toque no pasa a lo que quedó debajo.
                Box(Modifier.fillMaxWidth().pointerInput(Unit) {}.cabezaDePapel(papel.color, i, i > 0 || primeroRasgado, pintado)) { papel.titulo() }
                Box(Modifier.fillMaxWidth().pointerInput(Unit) {}.cuerpoDePapel(papel.color, i, ultimo = i == papeles.lastIndex, pintado)) { papel.cuerpo() }
            }
        },
    ) { medibles, limites ->
        val puestos = medibles.map { it.measure(limites.copy(minHeight = 0)) }
        val titulos = papeles.indices.map { puestos[it * 2].height }
        val cuerpos = papeles.indices.map { puestos[it * 2 + 1].height }
        val minimoLibre = 240.dp.roundToPx()
        layout(limites.maxWidth, titulos.sum() + cuerpos.sum()) {
            val lista = vista.coordenadas?.takeIf { it.isAttached }
            // Leer las coordenadas acá hace que la pila se acomode de nuevo cada vez que la lista se mueve.
            val propias = coordinates?.takeIf { it.isAttached }
            val arriba = if (lista != null && propias != null) -lista.localPositionOf(propias, Offset.Zero).y.toInt() else 0
            val alto = lista?.size?.height ?: 0
            // Con poco lugar (teléfono acostado, letra muy grande) los títulos fijos taparían la lectura: no se apila.
            val lugares = lugaresDePapeles(titulos, cuerpos, arriba, alto, apilar = alto - titulos.sum() >= minimoLibre, borde = ALTO_BORDE_RASGADO.roundToPx())
            lugares.forEachIndexed { i, lugar ->
                puestos[i * 2 + 1].placeWithLayer(0, lugar.cuerpo, zIndex = i * 2f) {
                    clip = true
                    shape = SinLoDeArriba(lugar.tapado)
                }
                puestos[i * 2].place(0, lugar.titulo, zIndex = i * 2f + 1f)
            }
        }
    }
}

/** Deja ver un papel desde [tapado] px: lo de arriba ya pasó por debajo de su título. */
private data class SinLoDeArriba(val tapado: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density) =
        Outline.Rectangle(Rect(0f, tapado.toFloat().coerceAtMost(size.height), size.width, size.height))
}

/** El título de un papel: borde rasgado que sube sobre el papel anterior, con su sombra. */
@Composable
private fun Modifier.cabezaDePapel(color: Color, orden: Int, rasgado: Boolean, pintado: () -> Float): Modifier {
    val colores = Pizarra.colores
    return drawWithCache {
        val papel = if (rasgado) hoja(puntosRasgados(size.width, orden + 2, fibra = false), 6.dp.toPx(), -1, size.height + 1f) else null
        val fibra = if (rasgado) hoja(puntosRasgados(size.width, orden + 2, fibra = true), 6.dp.toPx(), -1, size.height + 1f) else null
        val difuso = 8.dp.toPx()
        val velo = Brush.verticalGradient(listOf(color, color.copy(alpha = 0f)), startY = size.height, endY = size.height + difuso)
        onDrawBehind {
            clipRect(top = -(SUBE_BORDE + 16.dp).toPx(), right = size.width * pintado(), bottom = size.height) {
                if (papel != null && fibra != null) {
                    conSombra(fibra, colores.fibra, colores.sombra.copy(alpha = 0.27f), -3.dp.toPx(), 5.dp.toPx())
                    drawPath(papel, color)
                } else {
                    drawRect(color)
                }
            }
            // El texto que corre bajo el título se desvanece en vez de cortarse en seco.
            drawRect(velo, Offset(0f, size.height), Size(size.width * pintado(), difuso))
        }
    }
}

/** El cuerpo de un papel. El [ultimo] termina rasgado, sobre la pizarra. */
@Composable
private fun Modifier.cuerpoDePapel(color: Color, orden: Int, ultimo: Boolean, pintado: () -> Float): Modifier {
    val colores = Pizarra.colores
    return drawWithCache {
        val base = size.height - ALTO_BORDE_RASGADO.toPx()
        val papel = if (ultimo) hoja(puntosRasgados(size.width, orden + 20, fibra = false), base, 1, 0f) else null
        val fibra = if (ultimo) hoja(puntosRasgados(size.width, orden + 20, fibra = true), base, 1, 0f) else null
        onDrawBehind {
            clipRect(right = size.width * pintado()) {
                if (papel != null && fibra != null) {
                    conSombra(fibra, colores.fibra, colores.sombra.copy(alpha = 0.2f), 2.dp.toPx(), 4.dp.toPx())
                    drawPath(papel, color)
                } else {
                    drawRect(color)
                }
            }
        }
    }
}
