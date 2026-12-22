package app.reuniones

import android.app.Application
import app.reuniones.claves.ClavesCifradas
import app.reuniones.claves.Proveedor
import app.reuniones.datos.BaseDeDatos
import app.reuniones.datos.RepositorioRoom
import app.reuniones.grabacion.GrabadorMediaRecorder
import app.reuniones.grabacion.RelojDelSistema
import app.reuniones.procesamiento.ColaWorkManager
import app.reuniones.datos.AlmacenDeLecturaDeSaldoPreferencias
import app.reuniones.datos.AlmacenDeFormaPreferencias
import app.reuniones.datos.AlmacenDeSinSaldoPreferencias
import app.reuniones.modelo.AlmacenDelModeloEnDisco
import app.reuniones.modelo.DescargadorWorkManager
import app.reuniones.reuniones.AlmacenDelModelo
import app.reuniones.transcripcion.TranscriptorSherpa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import app.reuniones.datos.ClavesDeSaldo
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.saldo.LectorDeSaldoElevenLabs
import app.reuniones.datos.AlmacenDeTemaPreferencias
import app.reuniones.reuniones.PreferenciaDeTema
import app.reuniones.reuniones.Reuniones
import app.reuniones.resumen.ResumidorClaude
import app.reuniones.transcripcion.TranscriptorElevenLabs

/** Arma el núcleo una sola vez; lo comparten la pantalla, el servicio de Grabación y el procesamiento. */
class ReunionesApp : Application() {
    /** Las claves de los servicios. Una sola instancia: la usan Ajustes y el procesamiento. */
    val claves: ClavesCifradas by lazy { ClavesCifradas(this) }

    /** El Tema elegido (Sistema, Claro u Oscuro). */
    val tema: PreferenciaDeTema by lazy { PreferenciaDeTema(AlmacenDeTemaPreferencias(this)) }

    /** El Saldo de ElevenLabs. Una sola instancia: la usan Ajustes, la Lista y el procesamiento. */
    val consultaDeSaldo: ConsultaDeSaldo by lazy {
        ConsultaDeSaldo(
            lector = LectorDeSaldoElevenLabs(clave = { claves.leer(Proveedor.ELEVENLABS) }),
            almacen = AlmacenDeLecturaDeSaldoPreferencias(this),
            reloj = RelojDelSistema,
            sinSaldo = AlmacenDeSinSaldoPreferencias(this, clave = ClavesDeSaldo.ELEVENLABS_SIN_SALDO),
        )
    }

    /** Los archivos del modelo de la Transcripción en el teléfono: los usan la descarga, Ajustes y el transcriptor. */
    private val almacenDelModelo: AlmacenDelModelo by lazy { AlmacenDelModeloEnDisco(this) }

    val reuniones: Reuniones by lazy {
        val base = BaseDeDatos.abrir(this)
        Reuniones(
            repositorio = RepositorioRoom(base.reuniones(), base.transcripciones(), base.resumenes(), base.hablantes(), base.costos()),
            grabador = GrabadorMediaRecorder(this),
            reloj = RelojDelSistema,
            transcriptor = TranscriptorElevenLabs(clave = { claves.leer(Proveedor.ELEVENLABS) }),
            resumidor = ResumidorClaude(clave = { claves.leer(Proveedor.ANTHROPIC) }),
            cola = ColaWorkManager(this),
            sinSaldo = AlmacenDeSinSaldoPreferencias(this),
            consultaDeSaldo = consultaDeSaldo,
            transcriptorEnElTelefono = TranscriptorSherpa(this, almacenDelModelo),
            almacenDelModelo = almacenDelModelo,
            almacenDeForma = AlmacenDeFormaPreferencias(this),
            descargador = DescargadorWorkManager(this),
        ).also { reuniones ->
            // Al terminar o fallar la descarga, las Reuniones que esperaban el modelo vuelven a la cola.
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch { reuniones.vigilarLaDescarga() }
        }
    }
}
