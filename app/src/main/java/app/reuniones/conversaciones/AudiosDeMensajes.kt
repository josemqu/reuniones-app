package app.reuniones.conversaciones

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Un audio abierto, listo para sonar. Lo implementa un adaptador de Android. */
interface AudioAbierto {
    val duracionMs: Int
    val posicionMs: Int
    fun empezar()
    fun pausar()
    fun irA(ms: Int)
    fun soltar()
}

/** Abre el archivo de [ruta]. Llama a [alTerminar] cuando el audio llega al final. Devuelve nulo si no se puede abrir. */
fun interface AbridorDeAudios {
    fun abrir(ruta: String, alTerminar: () -> Unit): AudioAbierto?
}

/**
 * Qué audio suena ahora. [numero] es el del mensaje: sigue siendo el de un audio en pausa o ya terminado hasta que se abre otro.
 * [noSePudo] es el mensaje cuyo audio no se pudo abrir.
 */
data class EstadoDeAudios(
    val numero: Int? = null,
    val sonando: Boolean = false,
    val posicionMs: Int = 0,
    val totalMs: Int = 0,
    val noSePudo: Int? = null,
)

/**
 * Los audios de los mensajes de una Conversación. Suena uno solo por vez: abrir otro corta el que suena.
 * Al terminar un audio, no sigue con el próximo.
 */
class AudiosDeMensajes(private val abridor: AbridorDeAudios) {
    private val _estado = MutableStateFlow(EstadoDeAudios())
    val estado: StateFlow<EstadoDeAudios> = _estado.asStateFlow()

    private var abierto: AudioAbierto? = null

    /** Reproducir o Pausar el audio del mensaje [numero]. Si ya terminó, vuelve a empezar. */
    fun alternar(numero: Int, ruta: String) {
        val audio = abrirSiHaceFalta(numero, ruta) ?: return
        if (_estado.value.sonando) {
            audio.pausar()
            _estado.value = _estado.value.copy(sonando = false, posicionMs = audio.posicionMs)
        } else {
            if (_estado.value.posicionMs >= _estado.value.totalMs) audio.irA(0)
            audio.empezar()
            _estado.value = _estado.value.copy(sonando = true)
        }
    }

    /** Hace sonar el audio del mensaje [numero] desde el principio, aunque ya esté sonando o haya terminado. */
    fun sonarDesdeElPrincipio(numero: Int, ruta: String) {
        val audio = abrirSiHaceFalta(numero, ruta) ?: return
        audio.irA(0)
        audio.empezar()
        _estado.value = _estado.value.copy(sonando = true, posicionMs = 0)
    }

    /** Lleva el audio del mensaje [numero] a [ms], sin cambiar si suena o está en pausa. */
    fun ir(numero: Int, ruta: String, ms: Int) {
        val audio = abrirSiHaceFalta(numero, ruta) ?: return
        val destino = ms.coerceIn(0, _estado.value.totalMs)
        audio.irA(destino)
        _estado.value = _estado.value.copy(posicionMs = destino)
    }

    /** Lee dónde va el audio mientras suena. */
    fun actualizarPosicion() {
        val audio = abierto ?: return
        if (_estado.value.sonando) _estado.value = _estado.value.copy(posicionMs = audio.posicionMs)
    }

    /** Corta el audio y lo cierra: al salir de la Conversación, al abrir una Reunión o si se borran sus audios. */
    fun soltar() {
        abierto?.soltar()
        abierto = null
        _estado.value = EstadoDeAudios()
    }

    /** El audio abierto de [numero]. Si suena otro, lo corta primero. Nulo si no se pudo abrir. */
    private fun abrirSiHaceFalta(numero: Int, ruta: String): AudioAbierto? {
        if (_estado.value.numero == numero) abierto?.let { return it }
        soltar()
        var nuevo: AudioAbierto? = null
        nuevo = abridor.abrir(ruta) {
            // Solo si sigue siendo este audio el abierto.
            if (nuevo != null && nuevo === abierto) _estado.value = _estado.value.copy(sonando = false, posicionMs = _estado.value.totalMs)
        }
        if (nuevo == null) {
            _estado.value = EstadoDeAudios(noSePudo = numero)
            return null
        }
        abierto = nuevo
        _estado.value = EstadoDeAudios(numero = numero, totalMs = nuevo.duracionMs.coerceAtLeast(0))
        return nuevo
    }
}
