package app.reuniones.grabacion

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat

/**
 * Avisa cuando empieza y cuando termina una llamada, sin pedir permisos de teléfono.
 *
 * - Android 12 o más nuevo: mira el modo de audio. Durante una llamada (que suena, en curso
 *   o por internet, como WhatsApp) el modo deja de ser NORMAL.
 * - Android 10 y 11: escucha el estado de llamada del teléfono, que ahí no pide permiso.
 *
 * [alEmpezar] y [alTerminar] se llaman en el hilo principal.
 */
class DetectorDeLlamadas(
    private val context: Context,
    private val alEmpezar: () -> Unit,
    private val alTerminar: () -> Unit,
) {
    private var enLlamada = false
    private var detener: (() -> Unit)? = null

    fun empezar() {
        if (detener != null) return
        detener = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) escucharModoDeAudio() else escucharTelefono()
    }

    fun terminar() {
        detener?.invoke()
        detener = null
        enLlamada = false
    }

    private fun cambio(llamada: Boolean) {
        if (llamada == enLlamada) return
        enLlamada = llamada
        if (llamada) alEmpezar() else alTerminar()
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun escucharModoDeAudio(): () -> Unit {
        val audio = context.getSystemService(AudioManager::class.java)
        val oyente = AudioManager.OnModeChangedListener { modo -> cambio(modo != AudioManager.MODE_NORMAL) }
        audio.addOnModeChangedListener(ContextCompat.getMainExecutor(context), oyente)
        return { audio.removeOnModeChangedListener(oyente) }
    }

    @Suppress("DEPRECATION")
    private fun escucharTelefono(): () -> Unit {
        val telefono = context.getSystemService(TelephonyManager::class.java)
        val oyente = object : PhoneStateListener(ContextCompat.getMainExecutor(context)) {
            override fun onCallStateChanged(estado: Int, numero: String?) {
                cambio(estado != TelephonyManager.CALL_STATE_IDLE)
            }
        }
        telefono.listen(oyente, PhoneStateListener.LISTEN_CALL_STATE)
        return { telefono.listen(oyente, PhoneStateListener.LISTEN_NONE) }
    }
}
