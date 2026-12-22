package app.reuniones.prueba

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.SamplerConfig
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.concurrent.thread
import kotlin.math.max

/** Prueba el Resumen local: escribe el Resumen de la última Transcripción local con Gemma 4 y mide. */
@OptIn(ExperimentalApi::class)
class ResumenService : Service() {

    private class Corrida(val modelo: Modelos.Archivo, val gpu: Boolean, val enTrozos: Boolean) {
        val nombre: String
            get() = (if (modelo === Modelos.gemmaChico) "Gemma 4 E2B" else "Gemma 4 E4B") +
                (if (gpu) ", GPU" else ", CPU") + (if (enTrozos) ", en trozos" else ", entero")
    }

    @Volatile private var maxGrados = 0f
    @Volatile private var maxTermico = 0
    @Volatile private var maxPssMb = 0L
    @Volatile private var miradas = 0
    @Volatile private var miradasApagada = 0
    @Volatile private var sinCache = false
    @Volatile private var soloTrozos = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(2, aviso("Empezando"), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (Estado.corriendo.value) return START_NOT_STICKY
        val soloCpu = intent?.getBooleanExtra("soloCpu", false) ?: false
        sinCache = intent?.getBooleanExtra("sinCache", false) ?: false
        soloTrozos = intent?.getBooleanExtra("soloTrozos", false) ?: false
        Estado.iniciar(this)
        Estado.cancelar = false
        Estado.corriendo.value = true
        thread(name = "resumen") {
            val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
            val candado = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "prueba:resumir")
            candado.acquire(6 * 60 * 60 * 1000L)
            try {
                correr(soloCpu)
            } catch (t: Throwable) {
                Estado.linea("ERROR: " + t.stackTraceToString().take(3000))
            } finally {
                runCatching { candado.release() }
                Estado.corriendo.value = false
                Estado.avance.value = ""
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun correr(soloCpu: Boolean) {
        // Si una corrida cierra la app de golpe, la próxima vez la prueba sigue desde la corrida siguiente.
        val marca = java.io.File(Estado.carpeta(this), "plan.txt")
        // La marca vale solo para el mismo plan. Si cambian los modelos descargados, la prueba empieza de cero.
        val firma = "v2-" + Modelos.listo(this, Modelos.gemmaChico) + "-" + Modelos.listo(this, Modelos.gemmaGrande)
        val partes = if (marca.exists()) marca.readText().trim().split("|") else emptyList()
        val desde = if (partes.size == 2 && partes[1] == firma) partes[0].toIntOrNull() ?: 0 else 0
        if (desde == 0) Estado.nuevoRegistro() else Estado.linea("LA APP SE CERRO EN LA CORRIDA ANTERIOR. Sigue desde la corrida numero ${desde + 1}")
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        Estado.linea("=== PRUEBA DE RESUMEN LOCAL ===")
        Estado.linea("Telefono: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}")
        Estado.linea("Motor: LiteRT-LM 0.21.0. Salida forzada al esquema JSON del Resumen.")
        val lineas = Estado.archivoTranscripcion(this).readLines().filter { it.isNotBlank() }
        val texto = lineas.joinToString("\n")
        Estado.linea("Transcripcion: ${lineas.size} lineas, ${texto.length} letras, ${texto.split(Regex("\\s+")).size} palabras")
        val libre = filesDir.usableSpace / 1_000_000
        Estado.linea("Espacio libre en el telefono: $libre MB")
        if (!sinCache && libre < 3000) {
            // El motor guarda archivos de apoyo grandes. Sin espacio, la app se cierra de golpe.
            sinCache = true
            Estado.linea("Hay poco espacio: el motor corre sin guardar archivos de apoyo")
        }
        val b0 = bateria()
        Estado.linea("Bateria al empezar: %.0f %%, %.1f C, %s".format(Locale.US, b0.first, b0.second, if (b0.third) "ENCHUFADO" else "sin enchufar"))

        ExperimentalFlags.enableBenchmark = true
        ExperimentalFlags.enableConversationConstrainedDecoding = true
        val archivo = Estado.archivoResumenes(this)
        if (desde == 0) archivo.writeText("")

        val chico = Modelos.gemmaChico
        val grande = Modelos.gemmaGrande
        val hayChico = Modelos.listo(this, chico)
        val hayGrande = Modelos.listo(this, grande)
        // La GPU va al final: si falla feo y cierra la app, las medidas de la CPU ya quedaron guardadas.
        // Primero lo que usa menos memoria. Si Android cierra la app en una corrida, las anteriores ya quedaron guardadas.
        val plan = ArrayList<Corrida>()
        if (hayGrande) {
            // El modelo chico ya se midió. Con el modelo grande descargado, la prueba mide solo el grande.
            if (!soloCpu) plan.add(Corrida(grande, gpu = true, enTrozos = true))
            plan.add(Corrida(grande, gpu = false, enTrozos = true))
            if (!soloCpu && !soloTrozos) plan.add(Corrida(grande, gpu = true, enTrozos = false))
        } else if (hayChico) {
            plan.add(Corrida(chico, gpu = false, enTrozos = true))
            if (!soloCpu) plan.add(Corrida(chico, gpu = true, enTrozos = true))
            if (!soloTrozos) {
                plan.add(Corrida(chico, gpu = false, enTrozos = false))
                if (!soloCpu) plan.add(Corrida(chico, gpu = true, enTrozos = false))
            }
        }

        var vigilar = true
        val vigia = thread(name = "vigia") {
            while (vigilar) {
                runCatching {
                    maxGrados = max(maxGrados, bateria().second)
                    maxTermico = max(maxTermico, pm.currentThermalStatus)
                    maxPssMb = max(maxPssMb, Debug.getPss() / 1024)
                    miradas++
                    if (!pm.isInteractive) miradasApagada++
                }
                runCatching { Thread.sleep(5_000) }
            }
        }
        val tTotal = SystemClock.elapsedRealtime()
        try {
            for ((n, c) in plan.withIndex()) {
                if (n < desde) continue
                if (Estado.cancelar) {
                    Estado.linea("Prueba cancelada")
                    break
                }
                marca.writeText((n + 1).toString() + "|" + firma)
                maxPssMb = 0
                maxGrados = 0f
                miradas = 0
                miradasApagada = 0
                val antes = bateria()
                Estado.linea("CORRIDA: ${c.nombre}")
                try {
                    unaCorrida(c, lineas, archivo)
                } catch (t: Throwable) {
                    Estado.linea("  FALLO: " + t.toString().take(600))
                }
                val b = bateria()
                val apagada = if (miradas > 0) miradasApagada * 100 / miradas else 0
                Estado.linea(
                    "  medidas: bateria %.0f %% (gasto %.0f puntos, %d mAh), %.1f C maximo, termico maximo $maxTermico, memoria maxima $maxPssMb MB, pantalla apagada el $apagada %% del tiempo".format(
                        Locale.US, b.first, antes.first - b.first, (antes.fourth - b.fourth) / 1000, max(maxGrados, b.second),
                    ),
                )
            }
            marca.delete()
            Estado.linea("TOTAL: %.1f s".format(Locale.US, seg(tTotal)))
            Estado.linea("=== FIN ===")
        } finally {
            vigilar = false
            vigia.interrupt()
        }
    }

    private fun unaCorrida(c: Corrida, lineas: List<String>, archivo: java.io.File) {
        paso(c.nombre + ": cargando el modelo")
        var t = SystemClock.elapsedRealtime()
        val motor = Engine(
            EngineConfig(
                modelPath = Modelos.ruta(this, c.modelo.nombre).path,
                backend = if (c.gpu) Backend.GPU() else Backend.CPU(),
                // El Resumen entero necesita leer toda la Transcripción de una vez, y eso pide mucha memoria.
                maxNumTokens = if (c.enTrozos) 6144 else 16384,
                cacheDir = if (sinCache) ":nocache" else cacheDir.path,
            ),
        )
        motor.initialize()
        val apoyo = cacheDir.listFiles().orEmpty().filter { it.isFile }.sumOf { it.length() } / 1_000_000
        Estado.linea("  cargar el modelo tardo %.1f s. Archivos de apoyo guardados: $apoyo MB".format(Locale.US, seg(t)))
        try {
            val partes = if (c.enTrozos) lineas.chunked(60) else listOf(lineas)
            val salidas = ArrayList<String>()
            val tCorrida = SystemClock.elapsedRealtime()
            for ((i, parte) in partes.withIndex()) {
                if (Estado.cancelar) break
                paso("${c.nombre}: escribiendo el Resumen, parte ${i + 1} de ${partes.size}")
                t = SystemClock.elapsedRealtime()
                val charla = motor.createConversation(
                    ConversationConfig(
                        samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 1.0, seed = 0),
                        maxOutputToken = if (c.enTrozos) 2000 else 4000,
                        enableResponseFormat = true,
                    ),
                )
                try {
                    val respuesta = charla.sendMessage(
                        PROMPT.replace("{{TRANSCRIPCION}}", parte.joinToString("\n")),
                        responseFormat = ResponseFormat.json(ESQUEMA),
                    )
                    val texto = respuesta.contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
                    val m = runCatching { charla.getBenchmarkInfo() }.getOrNull()
                    Estado.linea(
                        "  parte ${i + 1} de ${partes.size}: tardo %.1f s. Leyo %d tokens a %.0f por segundo. Escribio %d tokens a %.1f por segundo. Primer token a los %.1f s. Fin: ${respuesta.finishReason}".format(
                            Locale.US, seg(t), m?.lastPrefillTokenCount ?: -1, m?.lastPrefillTokensPerSecond ?: -1.0,
                            m?.lastDecodeTokenCount ?: -1, m?.lastDecodeTokensPerSecond ?: -1.0, m?.timeToFirstTokenInSecond ?: -1.0,
                        ),
                    )
                    Estado.linea("    " + analizar(texto, parte.joinToString("\n")))
                    salidas.add(texto)
                } finally {
                    charla.close()
                }
            }
            Estado.linea("  ESCRIBIR EL RESUMEN tardo %.1f s".format(Locale.US, seg(tCorrida)))
            archivo.appendText("===== ${c.nombre} =====\n" + salidas.joinToString("\n--- otra parte ---\n") + "\n\n")
        } finally {
            motor.close()
        }
    }

    /** Dice si la salida es un Resumen válido y cuántas cosas tiene. No muestra el contenido. */
    private fun analizar(json: String, transcripcion: String): String = try {
        val o = JSONObject(json)
        val horas = Regex("\\[\\d+:\\d\\d(:\\d\\d)?]").findAll(transcripcion).map { it.value }.toSet()
        var menciones = 0
        var existen = 0
        var responsables = 0
        fun contar(lista: JSONArray?): Int {
            if (lista == null) return 0
            for (i in 0 until lista.length()) {
                val item = lista.optJSONObject(i) ?: continue
                val m = item.opt("mencion")
                if (m is String) {
                    menciones++
                    if (m in horas) existen++
                }
                if (item.opt("responsable") is String) responsables++
            }
            return lista.length()
        }
        val decisiones = contar(o.optJSONArray("decisiones"))
        val tareas = contar(o.optJSONArray("tareas"))
        val pendientes = contar(o.optJSONArray("pendientes"))
        "JSON valido. Titulo: ${if (o.optString("titulo").isNotBlank()) "si" else "no"}. Temas ${o.optJSONArray("temas")?.length() ?: 0}, Decisiones $decisiones, Tareas $tareas ($responsables con responsable), Pendientes $pendientes. Menciones $menciones, de las que $existen existen en la Transcripcion. Largo ${json.length} letras"
    } catch (e: Exception) {
        "JSON ROTO (largo ${json.length} letras): " + e.message.orEmpty().take(150)
    }

    private data class Cuatro(val first: Float, val second: Float, val third: Boolean, val fourth: Int)

    /** Porcentaje, grados, enchufado, micro amperios hora. */
    private fun bateria(): Cuatro {
        val i = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val nivel = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val escala = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        val enchufado = (i?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
        val bm = getSystemService(Context.BATTERY_SERVICE) as BatteryManager
        return Cuatro(nivel * 100f / escala, temp, enchufado, bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER))
    }

    private fun seg(desde: Long) = (SystemClock.elapsedRealtime() - desde) / 1000.0

    private fun paso(texto: String) {
        Estado.avance.value = texto
        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(2, aviso(texto))
    }

    private fun aviso(texto: String): Notification {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel("prueba", "Prueba", NotificationManager.IMPORTANCE_LOW))
        return Notification.Builder(this, "prueba")
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle("Prueba Local: Resumen")
            .setContentText(texto)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private companion object {
        /** El prompt de Reuniones, cambiado para una Transcripción local: sin Hablantes y con horas [mm:ss]. */
        val PROMPT = """
Sos un asistente que resume reuniones de trabajo presenciales. Las personas hablan español rioplatense.

Abajo está la Transcripción de una Reunión. Cada línea empieza con la hora entre corchetes. La Transcripción no dice quién habla. Sale de un sistema automático, así que puede tener palabras mal escritas. Usá el contexto para entender lo que quisieron decir.

Escribí el Resumen en español, con frases cortas y claras. Respondé solo con un JSON con estas partes:

- **titulo**: un título corto para la Reunión, de 3 a 8 palabras.
- **temas**: los asuntos de los que se habló. Una frase por Tema.
- **decisiones**: lo que se acordó. Solo lo que quedó acordado de verdad, no las ideas que se mencionaron. Cada una tiene **texto** y **mencion**.
- **tareas**: lo que alguien tiene que hacer después de la Reunión. Cada una tiene **descripcion**, **responsable**, **fecha** y **mencion**.
  - **responsable**: el nombre de la persona que se nombró. Usá null si no se dijo.
  - **fecha**: la fecha o el plazo tal como se dijo (por ejemplo "el viernes" o "antes de fin de mes"). Usá null si no se dijo.
- **pendientes**: preguntas que quedaron sin respuesta. Cada una tiene **texto** y **mencion**.

**Mención**: cada decisión, tarea y pendiente lleva en **mencion** la hora de la línea de la Transcripción donde se dijo, tal cual está entre corchetes (por ejemplo "[12:05]"). Si se habló en varias líneas, usá la primera. Usá null si no la encontrás.

Reglas:

- No inventes nada que no esté en la Transcripción.
- Si una parte no tiene nada, dejala como lista vacía.
- Ignorá charlas que no tienen que ver con la Reunión (saludos, chistes, comentarios sueltos).

<transcripcion>
{{TRANSCRIPCION}}
</transcripcion>
""".trim()

        /** El esquema de salida de Reuniones (app/src/main/resources/resumen/esquema.json), sin las descripciones. */
        val ESQUEMA = """
{"type":"object","properties":{"titulo":{"type":"string"},"temas":{"type":"array","items":{"type":"string"}},"decisiones":{"type":"array","items":{"type":"object","properties":{"texto":{"type":"string"},"mencion":{"type":["string","null"]}},"required":["texto","mencion"],"additionalProperties":false}},"tareas":{"type":"array","items":{"type":"object","properties":{"descripcion":{"type":"string"},"responsable":{"type":["string","null"]},"fecha":{"type":["string","null"]},"mencion":{"type":["string","null"]}},"required":["descripcion","responsable","fecha","mencion"],"additionalProperties":false}},"pendientes":{"type":"array","items":{"type":"object","properties":{"texto":{"type":"string"},"mencion":{"type":["string","null"]}},"required":["texto","mencion"],"additionalProperties":false}}},"required":["titulo","temas","decisiones","tareas","pendientes"],"additionalProperties":false}
""".trim()
    }
}
