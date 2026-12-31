package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.ui.ajustes.BotonDeTexto
import app.reuniones.ui.detalleError
import app.reuniones.ui.theme.Pizarra

/**
 * Lo que la pantalla de una Conversación necesita para reintentar un audio que falló y para ofrecer rehacer el Resumen.
 * [puedeReintentar] es falso si la Conversación no está Lista o no tiene una forma de transcribir.
 * Va como CompositionLocal para no cambiar la firma de la pantalla, que comparten otras partes.
 */
class ReintentoDeAudios(
    val puedeReintentar: Boolean,
    val onReintentar: (numeroDeMensaje: Int) -> Unit,
    val ofrecerRehacer: Boolean,
    /** El error que frena los audios pedidos (la clave, el Saldo…): no se están reintentando. Vacío (null) si siguen solos. */
    val freno: ErrorProcesamiento?,
    /** Por qué el servicio volvió a rechazar un audio al reintentarlo, por el número de su mensaje. */
    val fallas: Map<Int, ErrorProcesamiento> = emptyMap(),
)

val LocalReintentoDeAudios = staticCompositionLocalOf<ReintentoDeAudios?> { null }

/** «Reintentar» bajo un audio que no se pudo transcribir. */
@Composable
fun ReintentarAudio(numero: Int, autor: String) {
    val reintento = LocalReintentoDeAudios.current?.takeIf { it.puedeReintentar } ?: return
    val descripcion = stringResource(R.string.audio_reintentar_de, autor)
    reintento.fallas[numero]?.let { Text(detalleError(it), style = MaterialTheme.typography.bodyMedium, color = Pizarra.colores.pendientes) }
    Box(Modifier.semantics { contentDescription = descripcion }) {
        BotonDeTexto(stringResource(R.string.audio_reintentar), onClick = { reintento.onReintentar(numero) })
    }
}

/** Lo que dice un audio que se está reintentando, hasta que llega su Transcripción. Si algo lo frenó, dice qué: la caja con las salidas está en «Resumen». */
@Composable
fun ReintentandoAudio() {
    val reintento = LocalReintentoDeAudios.current?.takeIf { it.puedeReintentar } ?: return
    if (reintento.freno != null) {
        Text(detalleError(reintento.freno), style = MaterialTheme.typography.bodyMedium, color = Pizarra.colores.pendientes)
        return
    }
    Text(stringResource(R.string.audio_reintentando), style = MaterialTheme.typography.bodyMedium, color = Pizarra.colores.tinta2)
}

/**
 * Un audio se transcribió después del Resumen: se ofrece rehacerlo, nunca se rehace solo.
 * [onRehacer] abre la ventana con el precio y las Tareas que se pierden.
 */
@Composable
fun AvisoDeRehacerResumen(onRehacer: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        Text(stringResource(R.string.resumen_sin_el_audio), style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta)
        BotonDeTexto(stringResource(R.string.resumen_rehacer), onClick = onRehacer)
    }
}
