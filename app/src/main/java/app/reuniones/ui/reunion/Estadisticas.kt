package app.reuniones.ui.reunion

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.CostoClaude
import app.reuniones.reuniones.CostoElevenLabs
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.TiempoHablante
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.formatoEntero
import app.reuniones.ui.formatoMinutos
import app.reuniones.ui.theme.Pizarra

/**
 * La sección plegable de estadísticas, al final de la pantalla de la Reunión. Empieza plegada
 * para no tapar el Resumen. Cada servicio es una fila con su uso y sus dólares estimados.
 */
@Composable
fun SeccionEstadisticas(estadisticas: Estadisticas) {
    val colores = Pizarra.colores
    var abierta by rememberSaveable { mutableStateOf(false) }
    val giro by animateFloatAsState(if (abierta) 180f else 0f, label = "flecha")
    val estado = stringResource(if (abierta) R.string.estadisticas_abiertas else R.string.estadisticas_plegadas)
    Column {
        Spacer(Modifier.height(32.dp))
        HorizontalDivider(color = colores.divisor)
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button) { abierta = !abierta }
                .semantics { stateDescription = estado },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(R.string.estadisticas_titulo).uppercase(),
                style = MaterialTheme.typography.titleSmall,
                color = colores.tinta2,
                modifier = Modifier.weight(1f),
            )
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colores.tinta2, modifier = Modifier.rotate(giro))
        }
        AnimatedVisibility(visible = abierta) {
            Column {
                CostosPorServicio(estadisticas.elevenLabs, estadisticas.claude, estadisticas.totalDolares, estadisticas.minutosEnElTelefono)
                // Una Transcripción en el teléfono no tiene Hablantes: no hay tiempo por Hablante.
                if (estadisticas.conHablantes) FilaHablantes(estadisticas.hablantes)
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.estadisticas_nota, Precios.REVISADOS),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

/**
 * Una fila por servicio (uso y dólares estimados) y el total. La usan la Reunión y las estadísticas
 * de todas las Reuniones en Ajustes. Un servicio vacío (null) dice "Sin datos".
 */
@Composable
internal fun CostosPorServicio(elevenLabs: CostoElevenLabs?, claude: CostoClaude?, totalDolares: Double?, minutosEnElTelefono: Double? = null) {
    Column {
        // Transcribir en el teléfono no gasta en ningún servicio: la fila dice los minutos de audio y US$ 0.
        if (minutosEnElTelefono != null) FilaCosto(
            servicio = stringResource(R.string.estadisticas_transcripcion),
            uso = stringResource(R.string.estadisticas_minutos_en_el_telefono, formatoMinutos(minutosEnElTelefono)),
            dolares = null,
            dolaresTexto = stringResource(R.string.estadisticas_gratis),
        ) else FilaCosto(
            servicio = stringResource(R.string.estadisticas_elevenlabs),
            uso = elevenLabs?.let { stringResource(R.string.estadisticas_minutos, formatoMinutos(it.minutos)) },
            dolares = elevenLabs?.dolares,
        )
        FilaCosto(
            servicio = stringResource(R.string.estadisticas_claude),
            uso = claude?.let {
                stringResource(R.string.estadisticas_tokens, formatoEntero(it.tokensEntrada), formatoEntero(it.tokensSalida))
            },
            dolares = claude?.dolares,
        )
        FilaTotal(totalDolares)
    }
}

/** El total en dólares estimados. Sin datos, "Sin datos". */
@Composable
private fun FilaTotal(dolares: Double?) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            stringResource(R.string.estadisticas_total),
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (dolares != null) stringResource(R.string.estadisticas_dolares, formatoDolares(dolares)) else stringResource(R.string.estadisticas_sin_datos),
            style = MaterialTheme.typography.bodyLarge,
            color = if (dolares != null) colores.tinta else colores.tinta2,
        )
    }
}

/** Cuánto habló cada Hablante, con el nombre que le puso el usuario. Sin datos, "Sin datos". */
@Composable
private fun FilaHablantes(hablantes: List<TiempoHablante>) {
    val colores = Pizarra.colores
    Column {
        Text(
            stringResource(R.string.estadisticas_hablantes),
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (hablantes.isEmpty()) {
            Text(stringResource(R.string.estadisticas_sin_datos), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        hablantes.forEach {
            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Text(it.nombre, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2, modifier = Modifier.weight(1f))
                Text(stringResource(R.string.estadisticas_porcentaje, formatoMinutos(it.porcentaje)), style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
            }
        }
        HorizontalDivider(color = colores.divisor, modifier = Modifier.padding(top = 12.dp))
    }
}

/** Un servicio: su nombre y su uso a la izquierda, los dólares estimados a la derecha. Sin [uso], "Sin datos". */
@Composable
private fun FilaCosto(servicio: String, uso: String?, dolares: Double?, dolaresTexto: String? = null) {
    val colores = Pizarra.colores
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(servicio, style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
                Text(
                    uso ?: stringResource(R.string.estadisticas_sin_datos),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
            }
            Spacer(Modifier.width(12.dp))
            if (dolares != null || dolaresTexto != null) {
                Text(
                    dolaresTexto ?: stringResource(R.string.estadisticas_dolares, formatoDolares(checkNotNull(dolares))),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colores.tinta,
                )
            }
        }
        HorizontalDivider(color = colores.divisor)
    }
}
