package app.reuniones.ui.lista

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import app.reuniones.ui.volumen
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.reuniones.CuentasDelResumen
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeReunion
import app.reuniones.reuniones.HablanteDeFila
import app.reuniones.reuniones.HojaDeCalendario
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.hojaDeCalendario
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.PuntoGrabando
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.procesando
import app.reuniones.ui.sePuedeReintentar
import app.reuniones.ui.theme.Pizarra
import app.reuniones.ui.theme.estiloDiaDeCalendario
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Una fila de la Lista: la hoja de calendario y, a su lado, tres líneas (título, datos y estado o cuentas).
 * La hoja y el texto van centrados en el alto, así el aire de arriba y el de abajo son siempre iguales.
 */
@Composable
internal fun FilaReunion(
    fila: FilaDeReunion,
    tiempoGrabado: Duration,
    onClick: () -> Unit,
    onReintentar: () -> Unit,
    onAjustes: () -> Unit,
) {
    val colores = Pizarra.colores
    val reunion = fila.reunion
    val fondo = when (reunion.estado) {
        EstadoReunion.GRABANDO -> colores.fondoPendientes
        EstadoReunion.PAUSADA -> colores.fondoTemas
        else -> colores.fondo
    }
    Row(
        Modifier.fillMaxWidth().background(fondo).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Hoja(reunion)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                reunion.titulo ?: stringResource(R.string.reunion_sin_titulo),
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Datos(reunion, fila.hablantes, fondo)
            TerceraLinea(fila, tiempoGrabado)
        }
        if (reunion.estado == EstadoReunion.CON_ERROR) AccionDelError(reunion, onReintentar, onAjustes)
    }
}

/** La hoja de una Reunión. La banda tiene color propio en el mes actual y es roja grabando. */
@Composable
private fun Hoja(reunion: Reunion) {
    val colores = Pizarra.colores
    val hoja = hojaDeCalendario(reunion.inicio, Instant.now(), ZoneId.systemDefault())
    val grabando = reunion.estado == EstadoReunion.GRABANDO
    val enCurso = grabando || reunion.estado == EstadoReunion.PAUSADA
    val banda = when {
        grabando -> colores.grabando
        hoja.esDelMesActual -> colores.mesActual
        else -> colores.tinta
    }
    HojaDeUnaFila(
        hoja,
        leida = formatoDia(reunion.inicio),
        banda = banda,
        fondo = if (enCurso) colores.fondo else colores.chip,
        tintaDeLaBanda = if (grabando) colores.sobreGrabando else colores.fondo,
    )
}

/**
 * Hoja de calendario de 72 dp: el mes en la banda y el día en grande. TalkBack lee [leida].
 * [abajo] es lo que la [forma] ocupa por debajo de la hoja, como la cola de un globo.
 */
@Composable
internal fun HojaDeUnaFila(
    hoja: HojaDeCalendario,
    leida: String,
    banda: Color,
    fondo: Color,
    tintaDeLaBanda: Color,
    forma: Shape = RoundedCornerShape(12.dp),
    abajo: Dp = 0.dp,
) {
    val colores = Pizarra.colores
    val assets = LocalContext.current.assets
    val estiloDia = remember(assets) { estiloDiaDeCalendario(assets) }
    // El cuadrado no crece con el tamaño de letra del teléfono: su texto tampoco. La fecha se lee entera con TalkBack.
    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 1f)) {
        Column(
            Modifier.size(72.dp).volumen(forma, fondo).clip(forma)
                .clearAndSetSemantics { contentDescription = leida },
        ) {
            Box(
                Modifier.fillMaxWidth().height(20.dp).background(Brush.verticalGradient(0f to lerp(banda, Color.White, 0.2f), 0.7f to banda)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    hoja.mes,
                    style = MaterialTheme.typography.labelMedium.copy(fontSize = 12.sp, lineHeight = 14.sp),
                    color = tintaDeLaBanda,
                    maxLines = 1,
                )
            }
            Box(Modifier.fillMaxSize().padding(bottom = abajo), contentAlignment = Alignment.Center) {
                // Varios días ("27–28") no entran con la letra grande de un día solo.
                val estilo = if (hoja.dia.length > 2) estiloDia.copy(fontSize = 22.sp, lineHeight = 26.sp) else estiloDia
                Text(hoja.dia, style = estilo, color = colores.tinta, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Segunda línea: de dónde salió el audio, hora y duración; a la derecha, los imanes de los Hablantes. */
@Composable
private fun Datos(reunion: Reunion, hablantes: List<HablanteDeFila>, fondo: Color) {
    val colores = Pizarra.colores
    val hora = formatoHora(reunion.inicio)
    val enCurso = reunion.estado == EstadoReunion.GRABANDO || reunion.estado == EstadoReunion.PAUSADA
    Row(Modifier.fillMaxWidth().padding(top = 2.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
        if (!enCurso) {
            Icon(
                painterResource(if (reunion.cargada) R.drawable.ic_upload_file else R.drawable.ic_mic),
                contentDescription = stringResource(if (reunion.cargada) R.string.lista_cargada else R.string.lista_grabada),
                tint = colores.tinta2,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            when (reunion.estado) {
                EstadoReunion.GRABANDO -> stringResource(R.string.lista_meta_grabando, hora)
                EstadoReunion.PAUSADA -> stringResource(R.string.lista_meta_pausada, hora)
                else -> stringResource(R.string.lista_meta, hora, formatoDuracion(reunion.duracion))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colores.tinta2,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (hablantes.isNotEmpty()) Imanes(hablantes, fondo, R.plurals.cuenta_hablantes)
    }
}

/** Tercera línea, de 24 dp: el estado mientras no hay Resumen; después, sus cuentas. */
@Composable
private fun TerceraLinea(fila: FilaDeReunion, tiempoGrabado: Duration) {
    val colores = Pizarra.colores
    val estado = fila.reunion.estado
    val error = fila.reunion.error
    val cuentas = fila.cuentas
    val modifier = Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 24.dp)
    when {
        estado == EstadoReunion.GRABANDO -> Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PuntoGrabando(12.dp)
            Text(formatoDuracion(tiempoGrabado), style = MaterialTheme.typography.labelMedium, color = colores.grabando)
        }
        estado == EstadoReunion.CON_ERROR -> if (error != null) DetalleDelError(error, modifier)
        estado == EstadoReunion.SIN_TRANSCRIBIR || estado.procesando() -> Row(
            modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ChipEstado(estado, Modifier.height(24.dp))
            if (estado.procesando()) Avance(quieto = estado == EstadoReunion.ESPERANDO_PROCESAMIENTO, Modifier.weight(1f))
        }
        cuentas != null -> Cuentas(cuentas, modifier)
        fila.sinVoz -> Text(
            stringResource(R.string.lista_sin_voz),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.tinta2,
            modifier = modifier,
        )
    }
}

@Composable
private fun DetalleDelError(error: ErrorProcesamiento, modifier: Modifier) {
    val colores = Pizarra.colores
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(painterResource(R.drawable.ic_error), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(16.dp))
        Text(
            detalleError(error),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.pendientes,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** Una sola acción: la que arregla el error. El ícono, no su área táctil, queda alineado con el borde de 20 dp. */
@Composable
private fun AccionDelError(reunion: Reunion, onReintentar: () -> Unit, onAjustes: () -> Unit) {
    val colores = Pizarra.colores
    val error = reunion.error
    val modifier = Modifier.offset(x = 12.dp).size(48.dp)
    if (error?.esDeClave() == true) {
        IconButton(onClick = onAjustes, modifier = modifier) {
            Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.ir_a_ajustes), tint = colores.tareas)
        }
    } else if (error?.sePuedeReintentar() != false) {
        IconButton(onClick = onReintentar, modifier = modifier) {
            Icon(painterResource(R.drawable.ic_refresh), contentDescription = stringResource(R.string.reintentar), tint = colores.tareas)
        }
    }
}

/** Barra de 4 dp al lado del chip. Esperando internet no avanza: queda [quieto]. Con [fraccion], de 0 a 1, muestra cuánto va. */
@Composable
internal fun Avance(quieto: Boolean, modifier: Modifier, fraccion: Float? = null) {
    val colores = Pizarra.colores
    if (fraccion != null) {
        LinearProgressIndicator(progress = { fraccion }, modifier = modifier.height(4.dp), color = colores.tinta, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
    } else if (quieto) {
        LinearProgressIndicator(progress = { 0.3f }, modifier = modifier.height(4.dp), color = colores.tinta2, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
    } else {
        LinearProgressIndicator(modifier = modifier.height(4.dp), color = colores.tinta, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
    }
}

/** Una tira partida en los colores del Resumen: cada tramo crece con la cantidad de ítems de su parte y lleva su número. */
@Composable
internal fun Cuentas(cuentas: CuentasDelResumen, modifier: Modifier) {
    val colores = Pizarra.colores
    val partes = listOf(
        ParteContada(cuentas.temas, colores.temas, colores.fondoTemas, R.plurals.cuenta_temas),
        ParteContada(cuentas.decisiones, colores.decisiones, colores.fondoDecisiones, R.plurals.cuenta_decisiones),
        ParteContada(cuentas.tareas, colores.tareas, colores.fondoTareas, R.plurals.cuenta_tareas),
        ParteContada(cuentas.pendientes, colores.pendientes, colores.fondoPendientes, R.plurals.cuenta_pendientes),
    ).filter { it.cantidad > 0 }
    if (partes.isEmpty()) return
    // Un piso igual para todas: con 1 ítem contra 20, el número todavía entra.
    val piso = partes.sumOf { it.cantidad } * 0.15f
    // Luz en la mitad de arriba, detrás de los números.
    val luz = Brush.verticalGradient(0f to colores.luz.copy(alpha = colores.luz.alpha * 0.6f), 0.45f to Color.Transparent)
    Row(modifier.clip(RoundedCornerShape(8.dp))) {
        partes.forEach { parte ->
            val leida = pluralStringResource(parte.plural, parte.cantidad, parte.cantidad)
            Box(
                Modifier.weight(parte.cantidad + piso).heightIn(min = 24.dp).background(parte.fondo).background(luz).padding(horizontal = 10.dp)
                    .clearAndSetSemantics { contentDescription = leida },
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(parte.cantidad.toString(), style = MaterialTheme.typography.labelSmall, color = parte.tinta, maxLines = 1)
            }
        }
    }
}

private class ParteContada(val cantidad: Int, val tinta: Color, val fondo: Color, val plural: Int)

/** Imanes superpuestos de los Hablantes o de los Autores, hasta 4. TalkBack lee cuántos son, con el plural [cuenta]. */
@Composable
internal fun Imanes(hablantes: List<HablanteDeFila>, fondo: Color, cuenta: Int) {
    val leida = pluralStringResource(cuenta, hablantes.size, hablantes.size)
    // Cada imán de 24 dp se mete 6 dp bajo el anterior; el borde del color del fondo los separa.
    Row(
        Modifier.padding(start = 8.dp).clearAndSetSemantics { contentDescription = leida },
        horizontalArrangement = Arrangement.spacedBy((-6).dp),
    ) {
        hablantes.take(4).forEach { hablante ->
            ImanDeNumero(hablante.numero, hablante.nombre.firstOrNull()?.uppercase().orEmpty(), tamano = 24.dp, borde = fondo)
        }
    }
}