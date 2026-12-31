package app.reuniones.conversaciones

import java.time.DateTimeException
import java.time.LocalDateTime

/** Un mensaje tal como está en el chat exportado. [archivo] es el nombre de su adjunto, si lo dice. */
internal data class MensajeLeido(
    val autor: String,
    val fecha: LocalDateTime,
    val tipo: TipoDeMensaje,
    val texto: String,
    val archivo: String? = null,
)

/**
 * Lee el texto de un chat exportado desde WhatsApp en español y con hora de 24 h, de a una línea.
 * Una línea sin fecha sigue el mensaje anterior. Una con fecha y sin Autor es un aviso de WhatsApp y no se guarda.
 */
internal class LectorDeChat {
    private val mensajes = mutableListOf<MensajeLeido>()
    private var autor = ""
    private var fecha = LocalDateTime.MIN

    /** El texto del mensaje que se está leyendo. Vacío (null) antes del primero y después de un aviso. */
    private var texto: StringBuilder? = null

    fun linea(cruda: String) {
        val linea = cruda.filterNot { it == MARCA_INVISIBLE || it == MARCA_DE_ORDEN }
        val comienzo = COMIENZO.matchEntire(linea)
        val cuando = comienzo?.let(::fechaDe)
        if (comienzo == null || cuando == null) {
            texto?.append('\n')?.append(linea)
            return
        }
        cerrar()
        val resto = comienzo.groupValues[6]
        val corte = resto.indexOf(": ")
        // Con fecha y sin Autor: un aviso de WhatsApp. Sus otras líneas tampoco se guardan.
        if (corte <= 0) return
        autor = resto.substring(0, corte)
        fecha = cuando
        texto = StringBuilder(resto.substring(corte + 2))
    }

    fun terminar(): List<MensajeLeido> {
        cerrar()
        return mensajes
    }

    private fun cerrar() {
        val entero = texto?.toString()?.trimEnd() ?: return
        texto = null
        mensajes += interpretar(entero.removeSuffix(EDITADO).trimEnd())
    }

    private fun interpretar(texto: String): MensajeLeido {
        if (texto in ELIMINADO) return MensajeLeido(autor, fecha, TipoDeMensaje.ELIMINADO, "")
        // Sin nada escrito, WhatsApp tampoco dice qué había.
        if (texto.isEmpty() || texto == OMITIDO) return MensajeLeido(autor, fecha, TipoDeMensaje.NO_LLEGO, "")
        val primera = texto.substringBefore('\n')
        if (primera.endsWith(ADJUNTO)) {
            val archivo = primera.removeSuffix(ADJUNTO)
            return MensajeLeido(autor, fecha, tipoDeArchivo(archivo), texto.substringAfter('\n', ""), archivo)
        }
        return MensajeLeido(autor, fecha, TipoDeMensaje.TEXTO, texto)
    }

    private fun fechaDe(comienzo: MatchResult): LocalDateTime? {
        val (dia, mes, anio, hora, minuto) = comienzo.destructured
        return try {
            LocalDateTime.of(anio.toInt(), mes.toInt(), dia.toInt(), hora.toInt(), minuto.toInt())
        } catch (e: DateTimeException) {
            null
        }
    }

    private companion object {
        val COMIENZO = Regex("""(\d{1,2})/(\d{1,2})/(\d{4}), (\d{1,2}):(\d{2}) - (.*)""")

        /** U+200E: WhatsApp la pone antes del nombre de un adjunto. */
        val MARCA_INVISIBLE = Char(0x200E)

        /** U+FEFF: puede estar al principio de un archivo de texto. */
        val MARCA_DE_ORDEN = Char(0xFEFF)
        const val ADJUNTO = " (archivo adjunto)"
        const val EDITADO = "<Se editó este mensaje.>"
        const val OMITIDO = "<Multimedia omitido>"
        val ELIMINADO = setOf("Eliminaste este mensaje.", "Se eliminó este mensaje.")
    }
}

private fun tipoDeArchivo(nombre: String): TipoDeMensaje = when (nombre.substringAfterLast('.', "").lowercase()) {
    "opus", "ogg", "m4a", "mp3", "aac", "amr", "wav" -> TipoDeMensaje.AUDIO
    "jpg", "jpeg", "png", "webp", "gif", "heic" -> TipoDeMensaje.FOTO
    "mp4", "3gp", "mov", "mkv", "webm" -> TipoDeMensaje.VIDEO
    "vcf" -> TipoDeMensaje.CONTACTO
    else -> TipoDeMensaje.DOCUMENTO
}

private const val PREFIJO_DEL_CHAT = "Chat de WhatsApp con "

/** Cuál de los [archivos] del ZIP es el chat: el que se llama como un chat o, si no hay, el primer .txt. */
internal fun archivoDelChat(archivos: List<String>): String? {
    val textos = archivos.filter { it.endsWith(".txt", ignoreCase = true) }
    return textos.firstOrNull { it.startsWith(PREFIJO_DEL_CHAT) } ?: textos.firstOrNull()
}

/** «Chat de WhatsApp con Ana.txt» es «Ana». Si el .txt no se llama así, vale el nombre del ZIP. */
internal fun nombreDelChat(texto: String, zip: String): String {
    val nombres = listOf(texto, zip).map { it.substringBeforeLast('.') }
    val conPrefijo = nombres.firstOrNull { it.startsWith(PREFIJO_DEL_CHAT) }
    return (conPrefijo ?: nombres.last()).removePrefix(PREFIJO_DEL_CHAT).trim().ifEmpty { "Chat de WhatsApp" }
}
