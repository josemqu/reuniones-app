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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Servicio en primer plano que mantiene viva la Grabación con la pantalla apagada
 * o con la app en segundo plano. Muestra una notificación fija con el tiempo grabado
 * y el botón Terminar. Toda la lógica está en Reuniones; esto es solo el pegamento con Android.
 */
class ServicioGrabacion : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val reuniones by lazy { (application as ReunionesApp).reuniones }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACCION_INICIAR -> iniciar()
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
            notificacion(System.currentTimeMillis() - reuniones.tiempoGrabado().toMillis()),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
        )
        scope.launch {
            try {
                reuniones.iniciar()
                val inicio = System.currentTimeMillis() - reuniones.tiempoGrabado().toMillis()
                getSystemService(NotificationManager::class.java).notify(ID_NOTIFICACION, notificacion(inicio))
            } catch (e: Exception) {
                Log.e(TAG, "No se pudo empezar la Grabación", e)
                Toast.makeText(this@ServicioGrabacion, R.string.grabacion_no_empezo, Toast.LENGTH_LONG).show()
                detener()
            }
        }
    }

    private fun terminar() {
        scope.launch {
            try {
                reuniones.terminar()
            } finally {
                detener()
            }
        }
    }

    private fun detener() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** [inicioMs] es la hora en que empezó la Grabación; Android cuenta el tiempo desde ahí. */
    private fun notificacion(inicioMs: Long): Notification {
        val abrir = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val terminar = PendingIntent.getService(
            this, 1,
            Intent(this, ServicioGrabacion::class.java).setAction(ACCION_TERMINAR),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CANAL)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(getString(R.string.grabando))
            .setContentText(getString(R.string.notificacion_grabando_texto))
            .setWhen(inicioMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(abrir)
            .addAction(R.drawable.ic_stop, getString(R.string.terminar), terminar)
            .build()
    }

    private fun crearCanal() {
        val canal = NotificationChannel(CANAL, getString(R.string.canal_grabacion), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(canal)
    }

    companion object {
        private const val TAG = "ServicioGrabacion"
        private const val CANAL = "grabacion"
        private const val ID_NOTIFICACION = 1
        private const val ACCION_INICIAR = "app.reuniones.INICIAR"
        private const val ACCION_TERMINAR = "app.reuniones.TERMINAR"

        /** Empieza una Reunión. Llamar desde la app visible, con el permiso de micrófono dado. */
        fun iniciar(context: Context) {
            ContextCompat.startForegroundService(
                context,
                Intent(context, ServicioGrabacion::class.java).setAction(ACCION_INICIAR),
            )
        }

        fun terminar(context: Context) {
            context.startService(Intent(context, ServicioGrabacion::class.java).setAction(ACCION_TERMINAR))
        }
    }
}
