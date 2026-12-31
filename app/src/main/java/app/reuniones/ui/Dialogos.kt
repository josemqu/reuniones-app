package app.reuniones.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.setValue
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.selection.selectable
import app.reuniones.reuniones.FormaDeTranscripcion
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.platform.LocalContext
import app.reuniones.conversaciones.AvisoDeBorrarAudios
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
    HojaRasgada(onCerrar = onAhoraNo) { bajarY ->
        Text(
            stringResource(R.string.transcribir_titulo),
            style = MaterialTheme.typography.headlineSmall,
            color = colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.transcribir_texto, formatoDuracion(pregunta.reunion.duracion)),
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta2,
        )
        Spacer(Modifier.height(14.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OpcionConRadio(
                titulo = stringResource(R.string.forma_telefono),
                detalle = if (pregunta.modeloListo) {
                    stringResource(R.string.forma_telefono_detalle, formatoDuracion(pregunta.tiempoEnElTelefono))
                } else {
                    stringResource(R.string.forma_telefono_sin_modelo, formatoMegabytes(pregunta.pesoDelModelo)) + "\n" +
                        stringResource(R.string.forma_telefono_detalle, formatoDuracion(pregunta.tiempoEnElTelefono))
                },
                icono = R.drawable.ic_smartphone,
                elegida = elegida == FormaDeTranscripcion.EN_EL_TELEFONO,
                onClick = { elegida = FormaDeTranscripcion.EN_EL_TELEFONO },
            )
            OpcionConRadio(
                titulo = stringResource(R.string.forma_nube),
                detalle = stringResource(R.string.forma_nube_detalle, formatoDolaresAproximados(pregunta.dolares).replaceFirstChar(Char::uppercase), formatoDuracion(pregunta.tiempoEnLaNube)),
                icono = R.drawable.ic_cloud,
                elegida = elegida == FormaDeTranscripcion.EN_LA_NUBE,
                onClick = { elegida = FormaDeTranscripcion.EN_LA_NUBE },
            )
        }
        if (pregunta.sePuedeDescartar) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.transcribir_texto_corta), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        Spacer(Modifier.height(18.dp))
        FilaDeBotones {
            if (pregunta.sePuedeDescartar) BotonPlano(stringResource(R.string.descartar), { bajarY(onDescartar) }, color = colores.pendientes)
            BotonPlano(stringResource(R.string.ahora_no), { bajarY(onAhoraNo) })
            BotonDeTinta(
                stringResource(if (faltaElModelo) R.string.descargar_y_transcribir else R.string.transcribir),
                { bajarY { onTranscribir(elegida) } },
            )
        }
    }
}

/** Una opción con botón de radio, texto e ícono. La elegida lleva borde de tinta y una sombra suave. */
@Composable
internal fun OpcionConRadio(titulo: String, detalle: String, icono: Int?, elegida: Boolean, onClick: () -> Unit) {
    val colores = Pizarra.colores
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .then(if (elegida) Modifier.planoConSombra(forma, colores.fondo) else Modifier.background(colores.fondo, forma))
            .clip(forma)
            .border(if (elegida) 2.dp else 1.dp, if (elegida) colores.tinta else colores.divisor, forma)
            .selectable(selected = elegida, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).border(if (elegida) 6.dp else 2.dp, if (elegida) colores.tinta else colores.tinta2, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(detalle, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        if (icono != null) Icon(painterResource(icono), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(24.dp))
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
        aviso.dolares?.let { stringResource(R.string.rehacer_resumen_costo, formatoDolaresAproximados(it)) },
    ).joinToString(" ")
    DialogoDePapel(
        titulo = stringResource(R.string.rehacer_resumen_titulo),
        onCancelar = onCancelar,
        botones = {
            BotonPlano(stringResource(R.string.cancelar), onCancelar)
            BotonDeTinta(stringResource(R.string.rehacer_resumen_boton), onRehacer)
        },
    ) { Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) }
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
        stringResource(R.string.rehacer_resumen_costo, formatoDolaresAproximados(aviso.dolares)),
    ).joinToString(" ")
    DialogoDePapel(
        titulo = stringResource(R.string.transcribir_en_la_nube_titulo),
        onCancelar = onCancelar,
        botones = {
            BotonPlano(stringResource(R.string.cancelar), onCancelar)
            BotonDeTinta(stringResource(R.string.transcribir_en_la_nube_boton), onTranscribir)
        },
    ) { Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) }
}

/** Confirma borrar la Reunión entera. */
@Composable
fun BorrarReunionDialog(onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(R.string.borrar_reunion_titulo, R.string.borrar_reunion_texto, onBorrar, onCancelar)

/** Confirma borrar la Conversación entera. */
@Composable
fun BorrarConversacionDialog(onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(R.string.borrar_conversacion_titulo, R.string.borrar_conversacion_texto, onBorrar, onCancelar)

/** Confirma borrar solo los audios de la Conversación: avisa cuántos son y, si hay, cuántos ya no se van a poder reintentar. */
@Composable
fun BorrarAudiosDialog(aviso: AvisoDeBorrarAudios, onBorrar: () -> Unit, onCancelar: () -> Unit) {
    val recursos = LocalContext.current.resources
    val texto = buildString {
        append(recursos.getQuantityString(R.plurals.borrar_audios_texto, aviso.audios, aviso.audios))
        if (aviso.sinTranscribir > 0) {
            append("\n\n")
            append(recursos.getQuantityString(R.plurals.borrar_audios_sin_transcribir, aviso.sinTranscribir, aviso.sinTranscribir))
        }
    }
    BorrarDialog(stringResource(R.string.borrar_audios_titulo), texto, onBorrar, onCancelar)
}

@Composable
private fun BorrarDialog(titulo: Int, texto: Int, onBorrar: () -> Unit, onCancelar: () -> Unit) =
    BorrarDialog(stringResource(titulo), stringResource(texto), onBorrar, onCancelar)

@Composable
private fun BorrarDialog(titulo: String, texto: String, onBorrar: () -> Unit, onCancelar: () -> Unit) {
    val colores = Pizarra.colores
    DialogoDePapel(
        titulo = titulo,
        onCancelar = onCancelar,
        botones = {
            BotonPlano(stringResource(R.string.cancelar), onCancelar)
            BotonDeTinta(stringResource(R.string.borrar), onBorrar, peligro = true)
        },
    ) { Text(texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta2) }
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
 *
 * Sirve también para un Autor de una Conversación: [nombreDelNumero] reemplaza a "Hablante N", [iman] al imán y
 * [seVeEn] a la línea que dice dónde se ve el nombre.
 */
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
    nombreDelNumero: String? = null,
    iman: (@Composable () -> Unit)? = null,
    seVeEn: String? = null,
) {
    val colores = Pizarra.colores
    val numero = nombreDelNumero ?: stringResource(R.string.hablante, hablante)
    val actual = nombres[hablante].orEmpty()
    var valor by remember { mutableStateOf(TextFieldValue(actual, TextRange(0, actual.length))) }
    val foco = remember { FocusRequester() }
    var todasSusVoces by remember { mutableStateOf(true) }
    val conVarias = voces > 1 && actual.isNotEmpty()
    // Los nombres que no son el suyo. Si escribe algo distinto de su nombre, solo los que lo contienen.
    val escrito = claveDeNombre(valor.text)
    val mostradas = opciones.filter { claveDeNombre(it) != claveDeNombre(actual) }
        .filter { escrito.isEmpty() || escrito == claveDeNombre(actual) || claveDeNombre(it).contains(escrito) }
    HojaRasgada(onCerrar = onCancelar) { bajarY ->
        EnfocarYAbrirElTeclado(foco)
        Text(
            stringResource(if (actual.isEmpty()) R.string.ponerle_nombre else R.string.cambiar_nombre),
            style = MaterialTheme.typography.headlineSmall, color = colores.tinta)
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (iman != null) iman() else Iman(hablante, nombres)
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
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth().focusRequester(foco),
        )
        Spacer(Modifier.height(8.dp))
        Text(seVeEn ?: stringResource(R.string.nombre_se_ve_en), style = MaterialTheme.typography.bodySmall, color = colores.tinta2)
        if (mostradas.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.nombres_usados), style = MaterialTheme.typography.labelMedium, color = colores.tinta2)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(mostradas, key = { it }) { nombre ->
                    ChipParaElegir(nombre, elegido = null, onClick = { bajarY { onGuardar(nombre, false) } })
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
                Casilla(todasSusVoces, colores.tinta, onCambio = null)
                Spacer(Modifier.width(12.dp))
                Text(
                    pluralStringResource(R.plurals.cambiar_en_sus_voces, voces, voces),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta,
                )
            }
        }
        Spacer(Modifier.height(16.dp))
        FilaDeBotones {
            BotonPlano(stringResource(R.string.cancelar), { bajarY(onCancelar) })
            BotonDeTinta(stringResource(R.string.guardar), { bajarY { onGuardar(valor.text, conVarias && todasSusVoces) } })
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
    DialogoDePapel(
        titulo = titulo,
        onCancelar = onCancelar,
        botones = {
            BotonPlano(stringResource(R.string.cancelar), onCancelar)
            BotonDeTinta(stringResource(R.string.guardar), { onGuardar(valor.text) })
        },
    ) {
        EnfocarYAbrirElTeclado(foco)
        if (explicacion != null) {
            Text(explicacion, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
            Spacer(Modifier.height(16.dp))
        }
        OutlinedTextField(
            value = valor,
            onValueChange = { valor = it },
            label = { Text(etiqueta) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(foco),
        )
        if (aviso != null) {
            Spacer(Modifier.height(8.dp))
            Text(aviso, style = MaterialTheme.typography.bodySmall, color = colores.tinta2)
        }
    }
}