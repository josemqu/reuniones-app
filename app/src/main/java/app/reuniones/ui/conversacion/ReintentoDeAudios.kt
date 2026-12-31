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
import app.reuniones.ui.ajustes.BotonDeTexto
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
)

val LocalReintentoDeAudios = staticCompositionLocalOf<ReintentoDeAudios?> { null }

/** «Reintentar» bajo un audio que no se pudo transcribir. */
@Composable
fun ReintentarAudio(numero: Int, autor: String) {
    val reintento = LocalReintentoDeAudios.current?.takeIf { it.puedeReintentar } ?: return
    val descripcion = stringResource(R.string.audio_reintentar_de, autor)
    Box(Modifier.semantics { contentDescription = descripcion }) {
        BotonDeTexto(stringResource(R.string.audio_reintentar), onClick = { reintento.onReintentar(numero) })
    }
}

/**
 * Un audio se transcribió después del Resumen: se ofrece rehacerlo, nunca se rehace solo.
 * [onRehacer] abre la ventana con el precio y las Tareas que se pierden; vacío (null) si ahora no se puede.
 */
@Composable
fun AvisoDeRehacerResumen(onRehacer: (() -> Unit)?) {
    if (LocalReintentoDeAudios.current?.ofrecerRehacer != true || onRehacer == null) return
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp)) {
        Text(stringResource(R.string.resumen_sin_el_audio), style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta)
        BotonDeTexto(stringResource(R.string.resumen_rehacer), onClick = onRehacer)
    }
}
