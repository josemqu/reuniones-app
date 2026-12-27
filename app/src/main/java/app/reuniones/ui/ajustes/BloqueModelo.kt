package app.reuniones.ui.ajustes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.ui.formatoMegabytes
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.launch

/**
 * El Modelo de la Transcripción en el teléfono: si falta, botón para bajarlo; bajando, el avance;
 * listo, cuánto ocupa y «Borrar el Modelo». Antes de borrar avisa qué Reuniones lo esperan o lo usan.
 */
@Composable
internal fun BloqueModelo(
    estado: EstadoDelModelo,
    onBajar: () -> Unit,
    reunionesQueLoUsan: suspend () -> Int,
    onBorrar: suspend () -> Unit,
) {
    val colores = Pizarra.colores
    val alcance = rememberCoroutineScope()
    // Las Reuniones que perderían el Modelo, mientras se espera que el usuario confirme. Null: no se pidió borrar.
    var porBorrar by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (estado) {
            is EstadoDelModelo.Falta -> {
                estado.motivo?.let { Nota(stringResource(R.string.modelo_descarga_fallo, it), TipoDeNota.MAL) }
                BotonPrincipal(stringResource(R.string.modelo_bajar, formatoMegabytes(estado.pesoEnBytes)), onBajar)
                Ayuda(stringResource(R.string.modelo_bajar_texto))
            }
            is EstadoDelModelo.Descargando -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(if (estado.esperandoWifi) R.string.modelo_esperando_wifi else R.string.modelo_bajando),
                        style = MaterialTheme.typography.titleMedium,
                        color = colores.tinta,
                    )
                    Text(
                        stringResource(R.string.modelo_avance, (estado.fraccion * 100).toInt()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.tinta2,
                    )
                }
                Barra(estado.fraccion)
                Ayuda(stringResource(R.string.modelo_bajando_texto))
            }
            is EstadoDelModelo.Listo -> {
                Nota(stringResource(R.string.modelo_listo, formatoMegabytes(estado.pesoEnBytes)), TipoDeNota.BIEN)
                BotonDeTexto(stringResource(R.string.modelo_borrar), { alcance.launch { porBorrar = reunionesQueLoUsan() } })
            }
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
                    alcance.launch { onBorrar() }
                }) { Text(stringResource(R.string.modelo_borrar), style = MaterialTheme.typography.labelLarge) }
            },
            dismissButton = {
                TextButton(onClick = { porBorrar = null }) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
            },
        )
    }
}
