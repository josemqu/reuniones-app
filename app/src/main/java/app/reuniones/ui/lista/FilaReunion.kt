package app.reuniones.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.reuniones.CuentasDelResumen
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeLista
import app.reuniones.reuniones.fechaCortaSiNoEsHoy
import app.reuniones.reuniones.HablanteDeFila
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.procesando
import app.reuniones.ui.sePuedeReintentar
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@Composable
internal fun FilaReunion(
    fila: FilaDeLista,
    tiempoGrabado: Duration,
    onClick: () -> Unit,
    onReintentar: () -> Unit,
    onAjustes: () -> Unit,
) {
    val colores = Pizarra.colores
    val reunion = fila.reunion
    val grabando = reunion.estado == EstadoReunion.GRABANDO
    val pausada = reunion.estado == EstadoReunion.PAUSADA
    // De hoy: la hora. De otro día: la fecha corta.
    val hora = remember(reunion.inicio) {
        fechaCortaSiNoEsHoy(reunion.inicio, Instant.now(), ZoneId.systemDefault()) ?: formatoHora(reunion.inicio)
    }
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(
            Modifier.fillMaxWidth().heightIn(min = if (reunion.estado == EstadoReunion.CON_ERROR) 0.dp else 72.dp)
                .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = if (reunion.estado == EstadoReunion.CON_ERROR) 0.dp else 12.dp),
        ) {
            // Arriba, en una línea: el título toma lo que queda y los datos de tiempo van a la derecha.
            Row {
                Text(
                    reunion.titulo ?: stringResource(R.string.reunion_sin_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    when {
                        grabando -> stringResource(R.string.lista_meta_grabando, hora)
                        pausada -> stringResource(R.string.lista_meta_pausada, hora)
                        reunion.cargada -> stringResource(R.string.lista_meta_cargada, hora, formatoDuracion(reunion.duracion))
                        else -> stringResource(R.string.lista_meta_grabada, hora, formatoDuracion(reunion.duracion))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                    maxLines = 1,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            // El chip de estado ocupa la línea de las cuentas: mientras se graba o se procesa todavía no hay Resumen.
            // Con error no hay chip: la línea roja del error, con su ícono, ya lo dice.
            if (grabando) {
                ChipGrabando(tiempoGrabado, Modifier.padding(top = 6.dp))
            } else if (reunion.estado != EstadoReunion.CON_ERROR) {
                ChipEstado(reunion.estado, Modifier.padding(top = 6.dp))
            }
            fila.cuentas?.let { Cuentas(it) }
            if (fila.sinVoz) {
                Text(stringResource(R.string.lista_sin_voz), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
            }
            if (fila.hablantes.isNotEmpty()) Hablantes(fila.hablantes, fila.costoDolares)
        }
        if (reunion.estado == EstadoReunion.CON_ERROR) {
            val error = reunion.error
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (error != null) {
                    Icon(painterResource(R.drawable.ic_error), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        detalleError(error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.pendientes,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                // Una sola acción: la que arregla el error.
                if (error?.esDeClave() == true) {
                    TextButton(onClick = onAjustes, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ir_a_ajustes), color = colores.tareas)
                    }
                } else if (error?.sePuedeReintentar() != false) {
                    TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, tint = colores.tareas)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.reintentar), color = colores.tareas)
                    }
                }
            }
        }
        if (reunion.estado.procesando()) {
            val quieta = reunion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO
            val modificador = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp).height(4.dp)
            if (quieta) {
                // Esperando internet no avanza: la barra no se mueve.
                LinearProgressIndicator(progress = { 0.3f }, modifier = modificador, color = colores.tinta2, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
            } else {
                LinearProgressIndicator(modifier = modificador, color = colores.tinta, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ChipGrabando(tiempo: Duration, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Row(
        modifier.height(28.dp).background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(colores.grabando, CircleShape))
        Text(formatoDuracion(tiempo), style = MaterialTheme.typography.labelMedium, color = colores.grabando)
    }
}

/** Una barrita de 14×5 dp por cada parte del Resumen que tiene ítems, con su cuenta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cuentas(cuentas: CuentasDelResumen) {
    val colores = Pizarra.colores
    val partes = listOf(
        Triple(cuentas.temas, colores.temas, R.plurals.cuenta_temas),
        Triple(cuentas.decisiones, colores.decisiones, R.plurals.cuenta_decisiones),
        Triple(cuentas.tareas, colores.tareas, R.plurals.cuenta_tareas),
        Triple(cuentas.pendientes, colores.pendientes, R.plurals.cuenta_pendientes),
    ).filter { it.first > 0 }
    // Una sola línea: si no entra, la última cuenta se corta con puntos suspensivos.
    val estilo = MaterialTheme.typography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp)
    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        partes.forEachIndexed { i, (cantidad, color, plural) ->
            val ultima = i == partes.lastIndex
            Row(
                if (ultima) Modifier.weight(1f, fill = false) else Modifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(Modifier.size(14.dp, 5.dp).background(color, RoundedCornerShape(3.dp)))
                Text(
                    pluralStringResource(plural, cantidad, cantidad),
                    style = estilo,
                    color = colores.tinta2,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Imanes superpuestos de los Hablantes, cuántos son y, a la derecha de la misma línea, el Costo. */
@Composable
private fun Hablantes(hablantes: List<HablanteDeFila>, costoDolares: Double?) {
    val colores = Pizarra.colores
    Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        // Cada imán de 20 dp se mete 4 dp bajo el anterior; el borde del color del fondo los separa.
        Row(horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
            hablantes.take(4).forEach { hablante ->
                ImanDeNumero(
                    hablante.numero,
                    hablante.nombre.firstOrNull()?.uppercase().orEmpty(),
                    tamano = 20.dp,
                    borde = colores.fondo,
                )
            }
        }
        Text(
            pluralStringResource(R.plurals.cuenta_hablantes, hablantes.size, hablantes.size),
            style = MaterialTheme.typography.labelSmall,
            color = colores.tinta2,
            maxLines = 1,
            modifier = Modifier.padding(start = 10.dp),
        )
        if (costoDolares != null) {
            Spacer(Modifier.weight(1f))
            Text(
                formatoDolares(costoDolares),
                style = MaterialTheme.typography.labelSmall,
                color = colores.tinta2,
                maxLines = 1,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}
