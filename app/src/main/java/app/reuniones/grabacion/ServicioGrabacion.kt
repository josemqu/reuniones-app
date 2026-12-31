package app.reuniones.grabacion

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.reuniones.MainActivity
import app.reuniones.R
import app.reuniones.ReunionesApp
import app.reuniones.datos.EstadoDeLaBase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Reunion
import app.reuniones.ui.formatoDuracion
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.Duration

/**
 * Servicio en primer plano que mantiene viva la Grabación con la pantalla apagada
 * o con la app en segundo plano. Muestra una notificación fija con el tiempo grabado
 * y los botones Pausar (o Seguir) y Terminar. Si entra o sale una llamada, pausa la Grabación
 * y la sigue al cortar. Toda la lógica está en Reuniones; esto es solo el pegamento con Android.
 */
class ServicioGrabacion : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val app get() = application as ReunionesApp
    private val reuniones by lazy { app.reuniones }

    /** La notificación se muestra enseguida, también si Android arrancó la app recién y la base no está lista. */
    private val reunionesSiEstan get() = if (app.estadoDeLaBase.value == EstadoDeLaBase.Lista) reuniones else null
    private var observarNotificacion: Job? = null
    private var vigilarDuracion: Job? = null
    private var renovarTiempo: Job? = null

    /** Llegó Terminar: si Iniciar todavía no terminó de abrir el micrófono, no registra nada más. */
    private var terminando = false
    private var destruido = false
    private val llamadas by lazy {
        DetectorDeLlamadas(
            this,
            alEmpezar = { scope.launch { reuniones.pausarPorLlamada() } },
            alTerminar = { scope.launch { reuniones.reanudarTrasLlamada() } },
        )
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_INICIAR -> iniciar()
            ACCION_PAUSAR -> scope.launch { if (app.prepararBase()) reuniones.pausar() }
            ACCION_REANUDAR -> scope.launch { if (app.prepararBase()) reuniones.reanudar() }
            ACCION_TERMINAR -> terminar()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun iniciar() {
        crearCanal()
        // Android pide mostrar la notificación enseguida, antes de abrir el micrófono.
        ServiceCompat.startForeground(
            this,
            ID_NOTIFICACION,
            notificacion(reunionesSiEstan?.enCurso?.value, porLlamada = false),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        terminando = false
        scope.launch {
            try {
                check(app.prepararBase()) { "La base no está lista" }
                reuniones.iniciar()
                // Terminar pudo llegar mientras se abría el micrófono, o el servicio pudo
                // destruirse: no se registra nada que después nadie desregistre.
                if (terminando || destruido) return@launch
                llamadas.empezar()
                actualizarNotificacion()
                avisarSiSigueGrabando()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo empezar la Grabación", e)
                Toast.makeText(this@ServicioGrabacion, R.string.grabacion_no_empezo, Toast.LENGTH_LONG).show()
                detener()
            }
        }
    }

    private fun terminar() {
        terminando = true
        scope.launch {
            try {
                check(app.prepararBase()) { "La base no está lista" }
                reuniones.terminar()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // No se tumba la app: lo grabado queda en disco y se recupera al abrirla.
                Log.e(TAG, "No se pudo terminar la Grabación", e)
                Toast.makeText(this@ServicioGrabacion, R.string.grabacion_no_termino, Toast.LENGTH_LONG).show()
            } finally {
                if (!destruido) detener()
            }
        }
    }

    /** Cambia la notificación cada vez que la Grabación se pausa o sigue. */
    private fun actualizarNotificacion() {
        if (observarNotificacion != null) return
        observarNotificacion = scope.launch {
            reuniones.enCurso.combine(reuniones.pausadaPorLlamada) { reunion, porLlamada -> reunion to porLlamada }
                .collect { (reunion, porLlamada) ->
                    if (reunion == null) return@collect
                    getSystemService(NotificationManager::class.java)
                        .notify(ID_NOTIFICACION, notificacion(reunion, porLlamada))
                }
        }
        // El tiempo del título avanza solo mientras graba.
        renovarTiempo = scope.launch {
            while (true) {
                delay(1_000)
                val reunion = reuniones.enCurso.value ?: continue
                if (reunion.estado != EstadoReunion.GRABANDO) continue
                getSystemService(NotificationManager::class.java)
                    .notify(ID_NOTIFICACION, notificacion(reunion, porLlamada = false))
            }
        }
    }

    /** A las 3 horas de Grabación avisa una vez que sigue grabando. La Grabación no se corta. */
    private fun avisarSiSigueGrabando() {
        if (vigilarDuracion != null) return
        vigilarDuracion = scope.launch {
            while (!reuniones.hayQueAvisarQueSigueGrabando()) delay(30_000)
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(CANAL_AVISOS, getString(R.string.canal_avisos), NotificationManager.IMPORTANCE_DEFAULT),
            )
            val abrir = PendingIntent.getActivity(
                this@ServicioGrabacion,
                0,
                Intent(this@ServicioGrabacion, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE,
            )
            val aviso = NotificationCompat.Builder(this@ServicioGrabacion, CANAL_AVISOS)
                .setSmallIcon(R.drawable.ic_mic)
                .setContentTitle(getString(R.string.aviso_sigue_grabando_titulo))
                .setContentText(getString(R.string.aviso_sigue_grabando_texto))
                .setStyle(NotificationCompat.BigTextStyle().bigText(getString(R.string.aviso_sigue_grabando_texto)))
                .setContentIntent(abrir)
                .setAutoCancel(true)
                .addAction(R.drawable.ic_stop, getString(R.string.terminar), accion(ACCION_TERMINAR, 1))
                .build()
            manager.notify(ID_AVISO, aviso)
        }
    }

    private fun detener() {
        llamadas.terminar()
        observarNotificacion?.cancel()
        observarNotificacion = null
        renovarTiempo?.cancel()
        renovarTiempo = null
        vigilarDuracion?.cancel()
        vigilarDuracion = null
        getSystemService(NotificationManager::class.java).cancel(ID_AVISO)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        destruido = true
        llamadas.terminar()
        scope.cancel()
        super.onDestroy()
    }

    /**
     * Grabando: el título dice «Grabando · 12:04» y se renueva cada segundo (ver [actualizarNotificacion]).
     * En pausa: el tiempo queda fijo en el título y el botón pasa a ser Seguir.
     */
    private fun notificacion(reunion: Reunion?, porLlamada: Boolean): Notification {
        val pausada = reunion?.estado == EstadoReunion.PAUSADA
        val tiempo = reunionesSiEstan?.tiempoGrabado() ?: Duration.ZERO
        val abrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_mic)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(abrir)
        if (pausada) {
            builder
                .setContentTitle(getString(R.string.notificacion_pausada_titulo, formatoDuracion(tiempo)))
                .setContentText(getString(if (porLlamada) R.string.pausada_por_llamada else R.string.notificacion_pausada_texto))
                .setShowWhen(false)
                .setUsesChronometer(false)
                .addAction(R.drawable.ic_play, getString(R.string.seguir), accion(ACCION_REANUDAR, 2))
        } else {
            builder
                .setContentTitle(getString(R.string.notificacion_grabando_titulo, formatoDuracion(tiempo)))
                .setContentText(getString(R.string.notificacion_grabando_texto))
                .setShowWhen(false)
                .setUsesChronometer(false)
                .addAction(R.drawable.ic_pause, getString(R.string.pausar), accion(ACCION_PAUSAR, 3))
        }
        return builder
            .addAction(R.drawable.ic_stop, getString(R.string.terminar), accion(ACCION_TERMINAR, 1))
            .build()
    }

    private fun accion(accion: String, codigo: Int) = PendingIntent.getService(
        this, codigo,
        Intent(this, ServicioGrabacion::class.java).setAction(accion),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun crearCanal() {
        val canal = NotificationChannel(CANAL, getString(R.string.canal_grabacion), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    companion object {
        private const val TAG = "ServicioGrabacion"
        private const val CANAL = "grabacion"
        private const val ID_NOTIFICACION = 1
        private const val CANAL_AVISOS = "avisos"
        private const val ID_AVISO = 2
        private const val ACCION_INICIAR = "app.reuniones.INICIAR"
        private const val ACCION_TERMINAR = "app.reuniones.TERMINAR"
        private const val ACCION_PAUSAR = "app.reuniones.PAUSAR"
        private const val ACCION_REANUDAR = "app.reuniones.REANUDAR"

        /** Empieza una Reunión. Llamar desde la app visible, con el permiso de micrófono dado. */
        fun iniciar(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ServicioGrabacion::class.java).setAction(ACCION_INICIAR),
            )
        }

        fun pausar(context: Context) {
            context.startService(Intent(context, ServicioGrabacion::class.java).setAction(ACCION_PAUSAR))
        }

        fun reanudar(context: Context) {
            context.startService(Intent(context, ServicioGrabacion::class.java).setAction(ACCION_REANUDAR))
        }

        fun terminar(context: Context) {
            context.startService(Intent(context, ServicioGrabacion::class.java).setAction(ACCION_TERMINAR))
        }
    }
}
