package app.reuniones

import android.app.Application
import app.reuniones.datos.BaseDeDatos
import app.reuniones.datos.RepositorioRoom
import app.reuniones.grabacion.GrabadorMediaRecorder
import app.reuniones.grabacion.RelojDelSistema
import app.reuniones.reuniones.Reuniones

/** Arma el núcleo una sola vez; lo comparten la pantalla y el servicio de Grabación. */
class ReunionesApp : Application() {
    val reuniones: Reuniones by lazy {
        Reuniones(
            repositorio = RepositorioRoom(BaseDeDatos.abrir(this).reuniones()),
            grabador = GrabadorMediaRecorder(this),
            reloj = RelojDelSistema,
        )
    }
}
