package app.reuniones.ui.conversacion

import android.media.MediaPlayer
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import app.reuniones.conversaciones.AbridorDeAudios
import app.reuniones.conversaciones.AudioAbierto
import app.reuniones.conversaciones.AudiosDeMensajes

/**
 * Los audios de la Conversación abierta. Vive en un ViewModel de la Activity, como [app.reuniones.ui.reunion.Reproduccion]:
 * el audio sigue sonando al ir a Ajustes y volver o al girar el teléfono.
 * Ver docs/adr/0002-reproductor-fuera-de-la-pantalla.md. No suena a la vez que la Grabación de una Reunión: MainActivity suelta uno al abrir el otro.
 */
class ReproduccionDeAudios : ViewModel() {
    val audios = AudiosDeMensajes(AbridorConMediaPlayer)

    /** Corta el audio que suena y lo cierra. */
    fun soltar() = audios.soltar()

    override fun onCleared() = soltar()
}

/** Quién maneja los audios de los mensajes. Sin esto (por ejemplo, en una vista previa), los mensajes no llevan reproductor. */
val LocalReproduccionDeAudios = staticCompositionLocalOf<ReproduccionDeAudios?> { null }

private object AbridorConMediaPlayer : AbridorDeAudios {
    override fun abrir(ruta: String, alTerminar: () -> Unit): AudioAbierto? {
        val reproductor = MediaPlayer()
        val abierto = runCatching {
            reproductor.setDataSource(ruta)
            reproductor.prepare()
        }.isSuccess
        if (!abierto) {
            reproductor.release()
            return null
        }
        reproductor.setOnCompletionListener { alTerminar() }
        return object : AudioAbierto {
            override val duracionMs get() = reproductor.duration
            override val posicionMs get() = reproductor.currentPosition
            override fun empezar() = reproductor.start()
            override fun pausar() = reproductor.pause()
            override fun irA(ms: Int) = reproductor.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
            override fun soltar() = reproductor.release()
        }
    }
}
