package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.Audio
import app.reuniones.ui.ControlesDeAudio
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.delay

/**
 * El audio de un mensaje: su botón de reproducir, su barra y su duración, ahí mismo. No hay reproductor fijo abajo.
 * Un audio sin archivo (no llegó o se borró) no lleva reproductor.
 */
@Composable
fun AudioDeMensaje(numero: Int, audio: Audio, modifier: Modifier = Modifier) {
    val ruta = audio.ruta ?: return
    val reproduccion = LocalReproduccionDeAudios.current ?: return
    val audios = reproduccion.audios
    val estado by audios.estado.collectAsState()
    val esteSuena = estado.numero == numero
    val sonando = esteSuena && estado.sonando
    // Antes de abrirlo se muestra lo que dura según el chat.
    val total = if (esteSuena) estado.totalMs else (audio.duracion?.toMillis()?.toInt() ?: 0)
    LaunchedEffect(sonando) {
        while (sonando) {
            audios.actualizarPosicion()
            delay(250)
        }
    }
    Column(modifier.fillMaxWidth()) {
        ControlesDeAudio(
            sonando = sonando,
            posicionMs = if (esteSuena) estado.posicionMs else 0,
            totalMs = total,
            onAlternar = { audios.alternar(numero, ruta) },
            onIr = { audios.ir(numero, ruta, it) },
            descripcionDeLaBarra = stringResource(R.string.audio_barra),
        )
        if (estado.noSePudo == numero) {
            Text(
                stringResource(R.string.audio_no_se_pudo),
                style = MaterialTheme.typography.bodyMedium,
                color = Pizarra.colores.tinta2,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp),
            )
        }
    }
}
