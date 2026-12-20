package app.reuniones.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.ui.theme.Pizarra

/** Antes de pedir los permisos, explica para qué sirve cada uno. */
@Composable
fun PermisosDialog(onPermitir: () -> Unit, onCancelar: () -> Unit) {
    val colores = Pizarra.colores
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.permisos_titulo), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                Permiso(R.drawable.ic_mic, R.string.permiso_microfono, R.string.permiso_microfono_para)
                Spacer(Modifier.height(16.dp))
                Permiso(R.drawable.ic_notificaciones, R.string.permiso_notificaciones, R.string.permiso_notificaciones_para)
            }
        },
        confirmButton = {
            TextButton(onClick = onPermitir) { Text(stringResource(R.string.permitir), style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.ahora_no), style = MaterialTheme.typography.labelLarge) }
        },
    )
}

@Composable
private fun Permiso(icono: Int, nombre: Int, para: Int) {
    val colores = Pizarra.colores
    Row(verticalAlignment = Alignment.Top) {
        Icon(painterResource(icono), contentDescription = null, tint = colores.tinta)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(stringResource(nombre), style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(stringResource(para), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
    }
}

/** Pregunta si se descarta una Grabación de menos de 30 segundos. */
@Composable
fun DescartarDialog(onDescartar: () -> Unit, onConservar: () -> Unit) {
    val colores = Pizarra.colores
    AlertDialog(
        onDismissRequest = onConservar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.descartar_titulo), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text(stringResource(R.string.descartar_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
        },
        confirmButton = {
            TextButton(onClick = onDescartar) {
                Text(stringResource(R.string.descartar), style = MaterialTheme.typography.labelLarge, color = colores.pendientes)
            }
        },
        dismissButton = {
            TextButton(onClick = onConservar) { Text(stringResource(R.string.conservar), style = MaterialTheme.typography.labelLarge) }
        },
    )
}

/** Confirma borrar solo el audio de una Reunión. */
@Composable
fun BorrarGrabacionDialog(onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(R.string.borrar_grabacion_titulo, R.string.borrar_grabacion_texto, onBorrar, onCancelar)

/** Confirma borrar la Reunión entera. */
@Composable
fun BorrarReunionDialog(onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(R.string.borrar_reunion_titulo, R.string.borrar_reunion_texto, onBorrar, onCancelar)

@Composable
private fun BorrarDialog(titulo: Int, texto: Int, onBorrar: () -> Unit, onCancelar: () -> Unit) {
    val colores = Pizarra.colores
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(titulo), style = MaterialTheme.typography.headlineSmall) },
        text = { Text(stringResource(texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) },
        confirmButton = {
            TextButton(onClick = onBorrar) {
                Text(stringResource(R.string.borrar), style = MaterialTheme.typography.labelLarge, color = colores.pendientes)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
        },
    )
}
