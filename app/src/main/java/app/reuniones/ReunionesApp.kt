package app.reuniones

import android.app.Application
import app.reuniones.claves.ClavesCifradas
import app.reuniones.claves.Proveedor
import app.reuniones.datos.BaseDeDatos
import app.reuniones.datos.RepositorioRoom
import app.reuniones.grabacion.GrabadorMediaRecorder
import app.reuniones.grabacion.RelojDelSistema
import app.reuniones.procesamiento.ColaWorkManager
import app.reuniones.reuniones.Reuniones
import app.reuniones.transcripcion.TranscriptorElevenLabs

/** Arma el núcleo una sola vez; lo comparten la pantalla, el servicio de Grabación y el procesamiento. */
class ReunionesApp : Application() {
    val reuniones: Reuniones by lazy {
        val base = BaseDeDatos.abrir(this)
        val claves = ClavesCifradas(this)
        Reuniones(
            repositorio = RepositorioRoom(base.reuniones(), base.transcripciones()),
            grabador = GrabadorMediaRecorder(this),
            reloj = RelojDelSistema,
            transcriptor = TranscriptorElevenLabs(clave = { claves.leer(Proveedor.ELEVENLABS) }),
            cola = ColaWorkManager(this),
        )
    }
}
