package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant

/** Reloj que avanza solo cuando el test lo pide. */
class RelojFalso(private var instante: Instant) : Reloj {
    private var transcurrido = Duration.ZERO

    override fun ahora(): Instant = instante
    override fun marca(): Duration = transcurrido

    fun avanzar(tiempo: Duration) {
        instante += tiempo
        transcurrido += tiempo
    }
}

/** Grabador que no toca el micrófono: anota qué Reunión graba y qué Grabaciones se borraron. */
class GrabadorFalso : Grabador {
    var grabandoReunion: Long? = null
        private set
    val borradas = mutableListOf<String>()
    var pausado = false
        private set
    var fallarAlIniciar = false

    override fun iniciar(reunionId: Long) {
        if (fallarAlIniciar) throw IllegalStateException("El micrófono está ocupado")
        grabandoReunion = reunionId
    }

    override fun terminar(): String {
        val id = checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        grabandoReunion = null
        return "grabaciones/$id/grabacion.m4a"
    }

    override fun pausar() {
        checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        pausado = true
    }

    override fun reanudar() {
        checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        pausado = false
    }

    override fun borrar(ruta: String) {
        borradas += ruta
    }
}
