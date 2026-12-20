package app.reuniones.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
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

/** Cambia el título de la Reunión. Vacío, la Reunión queda sin título. */
@Composable
fun TituloDialog(actual: String, onGuardar: (String) -> Unit, onCancelar: () -> Unit) =
    TextoDialog(
        titulo = stringResource(R.string.cambiar_titulo),
        explicacion = null,
        etiqueta = stringResource(R.string.titulo_etiqueta),
        actual = actual,
        aviso = null,
        onGuardar = onGuardar,
        onCancelar = onCancelar,
    )

/**
 * Le pone nombre a un Hablante, en una hoja inferior con el teclado abierto. [ejemplo] es lo primero
 * que dijo, para reconocerlo, y [frases] cuántas veces habló en total.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NombreHablanteHoja(
    hablante: Int,
    nombres: Map<Int, String>,
    ejemplo: String,
    frases: Int,
    onGuardar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    val colores = Pizarra.colores
    val numero = stringResource(R.string.hablante, hablante)
    var valor by remember { mutableStateOf(nombres[hablante].orEmpty()) }
    val foco = remember { FocusRequester() }
    ModalBottomSheet(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        LaunchedEffect(Unit) { foco.requestFocus() }
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.ponerle_nombre), style = MaterialTheme.typography.headlineSmall, color = colores.tinta)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Iman(hablante, nombres)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (frases > 1) {
                        pluralStringResource(R.plurals.hablante_dice_y_mas, frases - 1, numero, ejemplo, frases - 1)
                    } else {
                        stringResource(R.string.hablante_dice, numero, ejemplo)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
            }
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = valor,
                onValueChange = { valor = it },
                label = { Text(stringResource(R.string.nombre_etiqueta)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth().focusRequester(foco),
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.nombre_se_ve_en), style = MaterialTheme.typography.bodySmall, color = colores.tinta2)
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge, color = colores.tinta)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onGuardar(valor) },
                    colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.guardar), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

@Composable
private fun TextoDialog(
    titulo: String,
    explicacion: String?,
    etiqueta: String,
    actual: String,
    aviso: String?,
    onGuardar: (String) -> Unit,
    onCancelar: () -> Unit,
) {
    val colores = Pizarra.colores
    var valor by remember { mutableStateOf(TextFieldValue(actual, TextRange(0, actual.length))) }
    val foco = remember { FocusRequester() }
    LaunchedEffect(Unit) { foco.requestFocus() }
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(titulo, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                if (explicacion != null) {
                    Text(explicacion, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
                    Spacer(Modifier.height(16.dp))
                }
                OutlinedTextField(
                    value = valor,
                    onValueChange = { valor = it },
                    label = { Text(etiqueta) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().focusRequester(foco),
                )
                if (aviso != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(aviso, style = MaterialTheme.typography.bodySmall, color = colores.tinta2)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onGuardar(valor.text) }) {
                Text(stringResource(R.string.guardar), style = MaterialTheme.typography.labelLarge)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
        },
    )
}
