package app.reuniones.grabacion

import android.os.SystemClock
import app.reuniones.reuniones.Reloj
import java.time.Duration
import java.time.Instant

object RelojDelSistema : Reloj {
    override fun ahora(): Instant = Instant.now()

    /** Cuenta también el tiempo con la pantalla apagada. */
    override fun marca(): Duration = Duration.ofMillis(SystemClock.elapsedRealtime())
}
