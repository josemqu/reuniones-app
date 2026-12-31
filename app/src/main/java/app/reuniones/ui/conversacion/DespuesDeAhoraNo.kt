package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.PermisoDeTranscribir
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.Tarea
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.FilaDeBotones
import app.reuniones.ui.HojaRasgada
import app.reuniones.ui.OpcionConRadio
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoMegabytes
import app.reuniones.ui.reunion.PapelDeEstado
import app.reuniones.ui.theme.Pizarra

/**
 * El papel de una Conversación Sin transcribir que todavía no tiene Resumen: dos salidas.
 * «Resumir solo los textos» solo se ofrece si hay algún texto que resumir ([hayTextos]).
 */
@Composable
internal fun SalidasDeSinTranscribir(hayTextos: Boolean, onTranscribirAudios: () -> Unit, onResumirSoloLosTextos: () -> Unit) {
    val colores = Pizarra.colores
    PapelDeEstado(bajoElHeader = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colores.tareas, modifier = Modifier.size(24.dp))
            Text(
                stringResource(if (hayTextos) R.string.sin_transcribir_conversacion_texto else R.string.sin_transcribir_conversacion_solo_audios),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.tinta,
            )
        }
        Spacer(Modifier.height(16.dp))
        BotonDeTinta(stringResource(R.string.transcribir_los_audios), onTranscribirAudios, Modifier.fillMaxWidth())
        if (hayTextos) {
            Spacer(Modifier.height(8.dp))
            BotonPlano(stringResource(R.string.resumir_solo_los_textos), onResumirSoloLosTextos, Modifier.fillMaxWidth())
        }
    }
}

/** El papel que va antes de un Resumen de solo textos: dice que le faltan los audios y deja pedir «Transcribir los audios». */
@Composable
internal fun AvisoDeResumenDeSoloTextos(onTranscribirAudios: () -> Unit) {
    val colores = Pizarra.colores
    PapelDeEstado(bajoElHeader = true) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colores.tareas, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.resumen_de_solo_textos_aviso), style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
        }
        Spacer(Modifier.height(16.dp))
        BotonDeTinta(stringResource(R.string.transcribir_los_audios), onTranscribirAudios, Modifier.fillMaxWidth())
    }
}

/**
 * La ventana del permiso para transcribir los audios que faltan: precio y tiempo de cada forma, y una sola respuesta para todos.
 * Con [tareasQueSePierden] (las Tareas hechas del Resumen que se va a reemplazar) avisa cuáles son antes de pedir el permiso.
 * Se puede usar para cualquier pedido que escriba otro Resumen: no sabe de qué pantalla viene.
 */
@Composable
internal fun TranscribirAudiosHoja(
    permiso: PermisoDeTranscribir,
    reemplazaElResumen: Boolean,
    tareasQueSePierden: List<Tarea>,
    onTranscribir: (FormaDeTranscripcion) -> Unit,
    onCancelar: () -> Unit,
) {
    val colores = Pizarra.colores
    // Viene marcada la última forma usada; si nunca hubo, la nube.
    var elegida by remember { mutableStateOf(permiso.forma ?: FormaDeTranscripcion.EN_LA_NUBE) }
    val faltaElModelo = elegida == FormaDeTranscripcion.EN_EL_TELEFONO && !permiso.modeloListo
    HojaRasgada(onCerrar = onCancelar) { bajarY ->
        Text(
            pluralStringResource(R.plurals.permiso_audios_titulo, permiso.audios, permiso.audios),
            style = MaterialTheme.typography.headlineSmall,
            color = colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.transcribir_audios_cobro), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
        Spacer(Modifier.height(14.dp))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OpcionConRadio(
                titulo = stringResource(R.string.forma_telefono),
                detalle = listOfNotNull(
                    if (permiso.modeloListo) null else stringResource(R.string.forma_telefono_sin_modelo, formatoMegabytes(permiso.pesoDelModelo)),
                    stringResource(R.string.permiso_audios_telefono, formatoDuracion(permiso.tiempoEnElTelefono)),
                ).joinToString("\n"),
                icono = R.drawable.ic_smartphone,
                elegida = elegida == FormaDeTranscripcion.EN_EL_TELEFONO,
                onClick = { elegida = FormaDeTranscripcion.EN_EL_TELEFONO },
            )
            OpcionConRadio(
                titulo = stringResource(R.string.forma_nube),
                detalle = stringResource(
                    R.string.permiso_audios_nube,
                    formatoDolares(permiso.dolares).let { if (it.startsWith("menos")) it.replaceFirstChar(Char::uppercase) else "Unos $it" },
                    formatoDuracion(permiso.tiempoEnLaNube),
                ),
                icono = R.drawable.ic_cloud,
                elegida = elegida == FormaDeTranscripcion.EN_LA_NUBE,
                onClick = { elegida = FormaDeTranscripcion.EN_LA_NUBE },
            )
        }
        if (reemplazaElResumen) {
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.transcribir_audios_otro_resumen), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        AvisoDeTareasPerdidas(tareasQueSePierden)
        Spacer(Modifier.height(18.dp))
        FilaDeBotones {
            BotonPlano(stringResource(R.string.cancelar), { bajarY(onCancelar) })
            BotonDeTinta(
                stringResource(if (faltaElModelo) R.string.descargar_y_transcribir else R.string.transcribir),
                { bajarY { onTranscribir(elegida) } },
            )
        }
    }
}

/** «Estas Tareas hechas se pierden»: la lista, para que el usuario lo sepa antes de pedir otro Resumen. No dice nada si no se pierde ninguna. */
@Composable
internal fun AvisoDeTareasPerdidas(tareas: List<Tarea>) {
    if (tareas.isEmpty()) return
    val colores = Pizarra.colores
    Spacer(Modifier.height(12.dp))
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            pluralStringResource(R.plurals.tareas_hechas_se_pierden, tareas.size, tareas.size),
            style = MaterialTheme.typography.titleMedium,
            color = colores.pendientes,
        )
        tareas.forEach { Text("• " + it.descripcion, style = MaterialTheme.typography.bodyMedium, color = colores.tinta) }
    }
}
