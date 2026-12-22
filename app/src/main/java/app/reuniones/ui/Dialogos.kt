package app.reuniones.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import app.reuniones.reuniones.claveDeNombre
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
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.foundation.selection.selectable
import app.reuniones.reuniones.FormaDeTranscripcion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.first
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
import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.reuniones.PreguntaDeTranscripcion
import app.reuniones.ui.theme.Pizarra

/**
 * Pregunta si se transcribe una Reunión recién grabada o cargada. Cerrarlo sin elegir es «Ahora no».
 * Una Grabación de menos de 30 segundos también se puede descartar.
 */
@Composable
fun TranscribirDialog(
    pregunta: PreguntaDeTranscripcion,
    onTranscribir: (FormaDeTranscripcion) -> Unit,
    onAhoraNo: () -> Unit,
    onDescartar: () -> Unit,
) {
    val colores = Pizarra.colores
    var elegida by remember(pregunta.reunion.id) { mutableStateOf(pregunta.marcada) }
    val faltaElModelo = elegida == FormaDeTranscripcion.EN_EL_TELEFONO && !pregunta.modeloListo
    AlertDialog(
        onDismissRequest = onAhoraNo,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.transcribir_titulo), style = MaterialTheme.typography.headlineSmall) },
        text = {
            Column {
                Text(
                    stringResource(R.string.transcribir_texto, formatoDuracion(pregunta.reunion.duracion)),
                    style = MaterialTheme.typography.bodyLarge,
                    color = colores.tinta2,
                )
                Spacer(Modifier.height(12.dp))
                FilaDeForma(
                    titulo = stringResource(R.string.forma_telefono),
                    detalle = if (pregunta.modeloListo) {
                        stringResource(R.string.forma_telefono_detalle, formatoDuracion(pregunta.tiempoEnElTelefono))
                    } else {
                        stringResource(R.string.forma_telefono_sin_modelo, formatoMegabytes(pregunta.pesoDelModelo)) + "\n" +
                            stringResource(R.string.forma_telefono_detalle, formatoDuracion(pregunta.tiempoEnElTelefono))
                    },
                    elegida = elegida == FormaDeTranscripcion.EN_EL_TELEFONO,
                    onElegir = { elegida = FormaDeTranscripcion.EN_EL_TELEFONO },
                )
                FilaDeForma(
                    titulo = stringResource(R.string.forma_nube),
                    detalle = stringResource(R.string.forma_nube_detalle, formatoDolares(pregunta.dolares), formatoDuracion(pregunta.tiempoEnLaNube)),
                    elegida = elegida == FormaDeTranscripcion.EN_LA_NUBE,
                    onElegir = { elegida = FormaDeTranscripcion.EN_LA_NUBE },
                )
                if (pregunta.sePuedeDescartar) {
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.transcribir_texto_corta), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onTranscribir(elegida) }) {
                Text(
                    stringResource(if (faltaElModelo) R.string.descargar_y_transcribir else R.string.transcribir),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            Row {
                if (pregunta.sePuedeDescartar) {
                    TextButton(onClick = onDescartar) {
                        Text(stringResource(R.string.descartar), style = MaterialTheme.typography.labelLarge, color = colores.pendientes)
                    }
                }
                TextButton(onClick = onAhoraNo) { Text(stringResource(R.string.ahora_no), style = MaterialTheme.typography.labelLarge) }
            }
        },
    )
}

/** Una fila con botón de radio: una forma de transcribir, con lo que cuesta, lo que tarda y si sale con Hablantes. */
@Composable
private fun FilaDeForma(titulo: String, detalle: String, elegida: Boolean, onElegir: () -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = elegida, role = Role.RadioButton, onClick = onElegir)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RadioButton(
            selected = elegida,
            onClick = null,
            colors = RadioButtonDefaults.colors(selectedColor = colores.tinta, unselectedColor = colores.tinta2),
        )
        Column {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(detalle, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
    }
}

/** Confirma borrar solo el audio de una Reunión. */
@Composable
fun BorrarGrabacionDialog(onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(R.string.borrar_grabacion_titulo, R.string.borrar_grabacion_texto, onBorrar, onCancelar)

/** Avisa qué hace rehacer el Resumen, qué se pierde y cuánto cuesta, antes de pedirlo. */
@Composable
fun RehacerResumenDialog(aviso: AvisoDeRehacer, onRehacer: () -> Unit, onCancelar: () -> Unit) {
    val colores = Pizarra.colores
    val perdes = when (aviso.tareasHechas) {
        0 -> null
        1 -> stringResource(R.string.rehacer_resumen_perdes_una)
        else -> stringResource(R.string.rehacer_resumen_perdes, aviso.tareasHechas)
    }
    val texto = listOfNotNull(
        stringResource(R.string.rehacer_resumen_texto),
        perdes,
        aviso.dolares?.let { stringResource(R.string.rehacer_resumen_costo, formatoDolares(it)) },
    ).joinToString(" ")
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.rehacer_resumen_titulo), style = MaterialTheme.typography.headlineSmall) },
        text = { Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) },
        confirmButton = {
            TextButton(onClick = onRehacer) { Text(stringResource(R.string.rehacer_resumen_boton), style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
        },
    )
}

/** Avisa que transcribir en la nube reemplaza la Transcripción y el Resumen, y cuánto cuesta, antes de pedirlo. */
@Composable
fun TranscribirEnLaNubeDialog(aviso: AvisoDeTranscribirEnLaNube, onTranscribir: () -> Unit, onCancelar: () -> Unit) {
    val colores = Pizarra.colores
    val perdes = when (aviso.tareasHechas) {
        0 -> null
        1 -> stringResource(R.string.rehacer_resumen_perdes_una)
        else -> stringResource(R.string.rehacer_resumen_perdes, aviso.tareasHechas)
    }
    val texto = listOfNotNull(
        stringResource(R.string.transcribir_en_la_nube_texto),
        perdes,
        stringResource(R.string.rehacer_resumen_costo, formatoDolares(aviso.dolares)),
    ).joinToString(" ")
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(stringResource(R.string.transcribir_en_la_nube_titulo), style = MaterialTheme.typography.headlineSmall) },
        text = { Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) },
        confirmButton = {
            TextButton(onClick = onTranscribir) { Text(stringResource(R.string.transcribir_en_la_nube_boton), style = MaterialTheme.typography.labelLarge) }
        },
        dismissButton = {
            TextButton(onClick = onCancelar) { Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge) }
        },
    )
}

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
 * Le pone nombre a un Hablante, o se lo cambia, en una hoja inferior con el teclado abierto. Si ya tenía
 * nombre, viene escrito y seleccionado. Vacío vuelve a "Hablante N". [ejemplo] es lo primero que dijo,
 * para reconocerlo, y [frases] cuántas veces habló en total.
 *
 * [opciones] son nombres ya usados: tocar uno le pone ese nombre solo a este Hablante (así se une a esa persona).
 * [voces] es cuántos Hablantes tiene la persona: si son más de uno, una casilla (marcada al empezar) cambia
 * el nombre escrito en todos. [onGuardar] recibe el nombre y si cambia en todas sus voces.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NombreHablanteHoja(
    hablante: Int,
    nombres: Map<Int, String>,
    ejemplo: String,
    frases: Int,
    opciones: List<String> = emptyList(),
    voces: Int = 1,
    onGuardar: (nombre: String, todasSusVoces: Boolean) -> Unit,
    onCancelar: () -> Unit,
) {
    val colores = Pizarra.colores
    val numero = stringResource(R.string.hablante, hablante)
    val actual = nombres[hablante].orEmpty()
    var valor by remember { mutableStateOf(TextFieldValue(actual, TextRange(0, actual.length))) }
    val foco = remember { FocusRequester() }
    var todasSusVoces by remember { mutableStateOf(true) }
    val conVarias = voces > 1 && actual.isNotEmpty()
    // Los nombres que no son el suyo. Si escribe algo distinto de su nombre, solo los que lo contienen.
    val escrito = claveDeNombre(valor.text)
    val mostradas = opciones.filter { claveDeNombre(it) != claveDeNombre(actual) }
        .filter { escrito.isEmpty() || escrito == claveDeNombre(actual) || claveDeNombre(it).contains(escrito) }
    ModalBottomSheet(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        EnfocarYAbrirElTeclado(foco)
        Column(Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 12.dp)) {
            Text(
                stringResource(if (actual.isEmpty()) R.string.ponerle_nombre else R.string.cambiar_nombre),
                style = MaterialTheme.typography.headlineSmall, color = colores.tinta)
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
            if (mostradas.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.nombres_usados), style = MaterialTheme.typography.labelMedium, color = colores.tinta2)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(mostradas, key = { it }) { nombre ->
                        ChipParaElegir(nombre, elegido = null, onClick = { onGuardar(nombre, false) })
                    }
                }
            }
            if (conVarias) {
                Spacer(Modifier.height(4.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(value = todasSusVoces, role = Role.Checkbox, onValueChange = { todasSusVoces = it }),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = todasSusVoces,
                        onCheckedChange = null,
                        colors = CheckboxDefaults.colors(checkedColor = colores.tinta, checkmarkColor = colores.fondo, uncheckedColor = colores.tinta2),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        pluralStringResource(R.plurals.cambiar_en_sus_voces, voces, voces),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.tinta,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onCancelar, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.cancelar), style = MaterialTheme.typography.labelLarge, color = colores.tinta)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = { onGuardar(valor.text, conVarias && todasSusVoces) },
                    colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(stringResource(R.string.guardar), style = MaterialTheme.typography.labelLarge) }
            }
        }
    }
}

/**
 * Pone el cursor en el campo y abre el teclado. Va adentro del contenido de la ventana: espera a que esa ventana
 * tenga el foco, porque si se pide antes Android marca el campo pero no abre el teclado.
 */
@Composable
private fun EnfocarYAbrirElTeclado(foco: FocusRequester) {
    val ventana = LocalWindowInfo.current
    val teclado = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        snapshotFlow { ventana.isWindowFocused }.first { it }
        foco.requestFocus()
        teclado?.show()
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
    AlertDialog(
        onDismissRequest = onCancelar,
        containerColor = colores.fondo,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(titulo, style = MaterialTheme.typography.headlineSmall) },
        text = {
            EnfocarYAbrirElTeclado(foco)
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