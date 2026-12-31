package app.reuniones.conversaciones

import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Uno o más días seguidos de un chat de WhatsApp. Las fechas son locales, tal como las trae el chat, sin zona horaria.
 * No lleva sus mensajes: se piden aparte con [Conversaciones.mensajes].
 */
data class Conversacion(
    val id: Long,
    /** El nombre que el chat tiene en WhatsApp. No cambia. */
    val nombreDelChat: String,
    /** El título que puso el usuario. Vacío (null), el título es [nombreDelChat]. */
    val tituloPuesto: String? = null,
    val autores: List<Autor>,
    val primerMensaje: LocalDateTime,
    val ultimoMensaje: LocalDateTime,
    val cantidadDeMensajes: Int,
    /** Los audios que mandaron los Autores, también los que no llegaron desde WhatsApp. */
    val cantidadDeAudios: Int,
    /** La carpeta de sus audios, para [ArchivosDeChats]. */
    val carpeta: String,
    /** El mismo recorrido que una Reunión. Una Conversación nunca está GRABANDO ni PAUSADA. */
    val estado: EstadoReunion,
    /** Qué falló al procesarla, si el estado es [EstadoReunion.CON_ERROR]. Si está LISTA, qué falló al reintentar un audio ([falloUnReintento]). */
    val error: ErrorProcesamiento? = null,
    /** Cuántas veces seguidas falló el servicio en el paso actual, sin contar la falta de internet. */
    val fallosSeguidos: Int = 0,
    /** De qué forma se pidió transcribir sus audios. Vacío si no se pidió. */
    val forma: FormaDeTranscripcion? = null,
    val tiempoTranscribir: Duration? = null,
    val tiempoResumir: Duration? = null,
) {
    val titulo: String get() = tituloPuesto ?: nombreDelChat
    internal val enElTelefono: Boolean get() = forma == FormaDeTranscripcion.EN_EL_TELEFONO

    /** Los nombres de los Autores por su número, para poner en lugar de «Autor N» ([app.reuniones.reuniones.conNombres] con [PALABRA_AUTOR]). */
    val nombresDeAutores: Map<Int, String> get() = autores.nombres()
}

/** Cómo se escribe un Autor en un Resumen guardado: «Autor 2». Al mostrarlo se pone su nombre. */
const val PALABRA_AUTOR = "Autor"

/** Quien mandó un mensaje. [numero] va desde 1, por orden de aparición en la Conversación, y no cambia. */
data class Autor(
    val numero: Int,
    val nombreDeWhatsApp: String,
    /** El nombre que puso el usuario. Vacío (null), vale el de WhatsApp. */
    val nombrePuesto: String? = null,
) {
    val nombre: String get() = nombrePuesto ?: nombreDeWhatsApp
}

/** Un mensaje de una Conversación. [numero] va desde 1, en el orden del chat: es el que usan las Menciones. */
data class Mensaje(
    val numero: Int,
    /** El número de su [Autor]. */
    val autor: Int,
    val fecha: LocalDateTime,
    val tipo: TipoDeMensaje,
    /** Lo que escribió el Autor. En un archivo, el texto que lo acompaña; puede estar vacío. */
    val texto: String,
    /** Solo si [tipo] es [TipoDeMensaje.AUDIO]. */
    val audio: Audio? = null,
)

/** Qué es un mensaje. [marca] es lo que se lee en lugar de un archivo. */
enum class TipoDeMensaje(val marca: String?) {
    TEXTO(null),
    AUDIO("[audio]"),
    FOTO("[foto]"),
    VIDEO("[video]"),
    DOCUMENTO("[documento]"),
    CONTACTO("[contacto]"),

    /** WhatsApp dice que había un archivo, pero no cuál. */
    NO_LLEGO("[archivo que no llegó]"),
    ELIMINADO("[mensaje eliminado]"),
}

/** El audio de un mensaje. */
data class Audio(
    val estado: EstadoDeAudio,
    /** Dónde quedó guardado. Vacío si no llegó o si se borró. */
    val ruta: String? = null,
    /** Cuánto dura. Vacío si no llegó o si no se pudo medir. */
    val duracion: Duration? = null,
    val transcripcion: String? = null,
)

enum class EstadoDeAudio {
    /** Está guardado y todavía no se transcribió. */
    PENDIENTE,
    TRANSCRITO,

    /** Se transcribió y no tenía palabras. No es una falla. */
    SIN_VOZ,
    FALLO,

    /** El chat lo nombra, pero WhatsApp no lo mandó. */
    NO_LLEGO,
}

/** Lo que se lee de un mensaje: su marca, si tiene, y su texto. */
fun Mensaje.textoVisible(): String {
    val marca = when (audio?.estado) {
        EstadoDeAudio.NO_LLEGO -> "[audio que no llegó]"
        EstadoDeAudio.SIN_VOZ -> "[audio sin voz]"
        EstadoDeAudio.FALLO -> "[audio sin transcribir]"
        else -> tipo.marca
    }
    return listOfNotNull(marca, texto.takeIf { it.isNotEmpty() }).joinToString("\n")
}

/** Los mensajes de un día. */
data class DiaDeMensajes(val dia: LocalDate, val mensajes: List<Mensaje>)

/** Los mensajes separados por día, sin cambiar su orden. */
fun List<Mensaje>.porDia(): List<DiaDeMensajes> =
    groupBy { it.fecha.toLocalDate() }.map { (dia, mensajes) -> DiaDeMensajes(dia, mensajes) }
