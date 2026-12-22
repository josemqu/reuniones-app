package app.reuniones.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.Reuniones
import app.reuniones.ui.formatoMegabytes
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.launch

/**
 * El modelo de la Transcripción en el teléfono: sin modelo, botón para bajarlo; bajando, el avance;
 * listo, cuánto ocupa y «Borrar modelo». Antes de borrar avisa qué Reuniones lo esperan o lo usan.
 */
@Composable
fun BloqueModelo(reuniones: Reuniones) {
    val colores = Pizarra.colores
    val estado by remember { reuniones.estadoDelModelo() }.collectAsState(initial = null)
    val alcance = rememberCoroutineScope()
    // Las Reuniones que perderían el modelo, mientras se espera que el usuario confirme. Null: no se pidió borrar.
    var porBorrar by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.modelo_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
        when (val actual = estado) {
            is EstadoDelModelo.Falta -> {
                Text(
                    stringResource(R.string.modelo_falta, formatoMegabytes(actual.pesoEnBytes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
                actual.motivo?.let {
                    Text(stringResource(R.string.modelo_descarga_fallo, it), style = MaterialTheme.typography.bodyMedium, color = colores.tinta)
                }
                Button(
                    onClick = { reuniones.descargarModelo() },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
                ) { Text(stringResource(R.string.modelo_descargar)) }
            }
            is EstadoDelModelo.Descargando -> {
                Text(
                    if (actual.esperandoWifi) stringResource(R.string.modelo_esperando_wifi) else stringResource(R.string.modelo_descargando),
                    style = MaterialTheme.typography.titleMedium,
                    color = colores.tinta,
                )
                LinearProgressIndicator(
                    progress = { actual.fraccion },
                    modifier = Modifier.fillMaxWidth(),
                    color = colores.tinta,
                    trackColor = colores.divisor,
                )
                Text(
                    stringResource(R.string.modelo_avance, (actual.fraccion * 100).toInt()),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
            }
            is EstadoDelModelo.Listo -> {
                Text(
                    stringResource(R.string.modelo_listo, formatoMegabytes(actual.pesoEnBytes)),
                    style = MaterialTheme.typography.titleMedium,
                    color = colores.tinta,
                )
                OutlinedButton(
                    onClick = { alcance.launch { porBorrar = reuniones.reunionesQueUsanElModelo().size } },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.modelo_borrar), color = colores.tinta) }
            }
            null -> Spacer(Modifier.height(48.dp))
        }
    }
    porBorrar?.let { cantidad ->
        AlertDialog(
            onDismissRequest = { porBorrar = null },
            containerColor = colores.fondo,
            shape = MaterialTheme.shapes.extraLarge,
            title = { Text(stringResource(R.string.modelo_borrar_titulo), style = MaterialTheme.typography.headlineSmall) },
            text = {
                val texto = stringResource(R.string.modelo_borrar_texto) +
                    if (cantidad > 0) " " + pluralStringResource(R.plurals.modelo_borrar_reuniones, cantidad, cantidad) else ""
                Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
            },
            confirmButton = {
                TextButton(onClick = {
                    porBorrar = null
                    alcance.launch { reuniones.borrarModelo() }
                }) { Text(stringResource(R.string.modelo_borrar), style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { porBorrar = null }) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
            },
        )
    }
}
