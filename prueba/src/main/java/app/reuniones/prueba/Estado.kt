package app.reuniones.prueba

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Lo que la pantalla muestra. El registro también se guarda en un archivo, por si Android mata la app. */
object Estado {
    val lineas = MutableStateFlow<List<String>>(emptyList())
    val corriendo = MutableStateFlow(false)
    val avance = MutableStateFlow("")

    @Volatile var cancelar = false

    private var registro: File? = null
    private val hora = SimpleDateFormat("HH:mm:ss", Locale.US)

    fun carpeta(ctx: Context) = File(ctx.filesDir, "informes").apply { mkdirs() }
    fun archivoRegistro(ctx: Context) = File(carpeta(ctx), "registro.txt")
    fun archivoTranscripcion(ctx: Context) = File(carpeta(ctx), "transcripcion.txt")
    fun archivoHablantes(ctx: Context) = File(carpeta(ctx), "hablantes.txt")
    fun archivoResumenes(ctx: Context) = File(carpeta(ctx), "resumenes.txt")

    @Synchronized
    fun iniciar(ctx: Context) {
        if (registro != null) return
        val f = archivoRegistro(ctx.applicationContext)
        registro = f
        if (f.exists()) lineas.value = f.readLines().takeLast(400)
    }

    @Synchronized
    fun nuevoRegistro() {
        registro?.writeText("")
        lineas.value = emptyList()
    }

    @Synchronized
    fun linea(s: String) {
        val l = hora.format(Date()) + "  " + s
        runCatching { registro?.appendText(l + "\n") }
        lineas.value = (lineas.value + l).takeLast(400)
    }
}
