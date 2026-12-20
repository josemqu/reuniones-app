package app.reuniones.ui.reunion

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

/**
 * El audio de la Grabación abierta. Vive en un ViewModel de la Activity y no en la pantalla:
 * así sigue sonando, en el mismo lugar, al ir a Ajustes (por ejemplo, a cambiar el tema) y volver,
 * o al girar el teléfono. Ver docs/adr/0002-reproductor-fuera-de-la-pantalla.md.
 */
class Reproduccion : ViewModel() {
    private var ruta: String? = null

    /** Nulo si no hay Grabación abierta o si no se pudo abrir. */
    var reproductor: MediaPlayer? by mutableStateOf(null)
        private set
    var sonando by mutableStateOf(false)
        private set
    var posicion by mutableIntStateOf(0)
        private set
    var total by mutableIntStateOf(0)
        private set

    /** Abre la Grabación de [ruta]. Si ya es la que está abierta, no hace nada y conserva la posición. */
    fun abrir(ruta: String) {
        if (ruta == this.ruta) return
        soltar()
        this.ruta = ruta
        reproductor = runCatching {
            MediaPlayer().apply {
                setDataSource(ruta)
                prepare()
                setOnCompletionListener { sonando = false; posicion = total }
            }
        }.getOrNull()
        total = reproductor?.duration?.coerceAtLeast(0) ?: 0
    }

    /** Reproducir o Pausar. Al final, vuelve a empezar. */
    fun alternar() {
        val reproductor = reproductor ?: return
        if (sonando) {
            reproductor.pause()
        } else {
            if (posicion >= total) reproductor.seekTo(0)
            reproductor.start()
        }
        sonando = !sonando
    }

    /** Lleva el audio a [ms] y lo hace sonar desde ahí: si estaba en pausa, arranca; si ya sonaba, sigue. */
    fun sonarDesde(ms: Int) {
        val reproductor = reproductor ?: return
        posicion = ms
        reproductor.seekTo(ms.toLong(), MediaPlayer.SEEK_CLOSEST)
        if (!sonando) {
            reproductor.start()
            sonando = true
        }
    }

    fun ir(ms: Int) {
        posicion = ms
        reproductor?.seekTo(ms)
    }

    /** Lee dónde va el audio mientras suena. */
    fun actualizarPosicion() {
        val reproductor = reproductor ?: return
        if (sonando) posicion = reproductor.currentPosition
    }

    /** Corta el audio y lo cierra: al salir de la Reunión o si se borra la Grabación. */
    fun soltar() {
        reproductor?.release()
        reproductor = null
        ruta = null
        sonando = false
        posicion = 0
        total = 0
    }

    override fun onCleared() = soltar()
}
