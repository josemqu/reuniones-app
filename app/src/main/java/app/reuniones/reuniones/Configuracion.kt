package app.reuniones.reuniones

/** Lo que se sabe de la clave de un servicio. INVALIDA: el servicio dijo que no es válida la última vez que se probó. */
enum class EstadoDeClave { FALTA, GUARDADA, INVALIDA }

/** Los dos pasos de Ajustes, en orden: con qué se transcribe y la clave que escribe el Resumen. */
enum class PasoDeAjustes { TRANSCRIPCION, RESUMEN }

/** Lo que dice el título de Ajustes. */
enum class TituloDeAjustes { FALTAN_DOS, FALTA_UNO, ARREGLAR_UNA_CLAVE, LISTA }

/**
 * Qué puede hacer la app con lo que el usuario configuró. Está lista con una forma de transcribir
 * (la clave de ElevenLabs o el Modelo en el teléfono: alcanza con una) y la clave de Anthropic.
 * La usan Ajustes y «Antes de grabar», para que digan lo mismo. Nunca bloquea la Grabación.
 */
data class Configuracion(
    val elevenLabs: EstadoDeClave,
    val anthropic: EstadoDeClave,
    /** El Modelo está entero en el teléfono. Mientras se baja, no. */
    val modeloListo: Boolean,
) {
    val transcribe: Boolean get() = elevenLabs == EstadoDeClave.GUARDADA || modeloListo
    val resume: Boolean get() = anthropic == EstadoDeClave.GUARDADA
    val lista: Boolean get() = transcribe && resume

    fun hecho(paso: PasoDeAjustes): Boolean = when (paso) {
        PasoDeAjustes.TRANSCRIPCION -> transcribe
        PasoDeAjustes.RESUMEN -> resume
    }

    /** El paso no está hecho porque su clave no es válida. */
    fun conClaveInvalida(paso: PasoDeAjustes): Boolean = !hecho(paso) && when (paso) {
        PasoDeAjustes.TRANSCRIPCION -> elevenLabs
        PasoDeAjustes.RESUMEN -> anthropic
    } == EstadoDeClave.INVALIDA

    /** Los pasos sin hacer, en orden. */
    val faltan: List<PasoDeAjustes> get() = PasoDeAjustes.entries.filterNot(::hecho)

    val titulo: TituloDeAjustes get() = when {
        lista -> TituloDeAjustes.LISTA
        faltan.any(::conClaveInvalida) -> TituloDeAjustes.ARREGLAR_UNA_CLAVE
        faltan.size == 2 -> TituloDeAjustes.FALTAN_DOS
        else -> TituloDeAjustes.FALTA_UNO
    }

    /** El paso que viene abierto: el primero sin hacer; con todo hecho, el primero que pide atención (por ejemplo, Saldo bajo). */
    fun pasoQueSeAbre(conAviso: Set<PasoDeAjustes> = emptySet()): PasoDeAjustes? =
        faltan.firstOrNull() ?: PasoDeAjustes.entries.firstOrNull { it in conAviso }

    /** Si hay clave guardada para el servicio que usa [paso]. Unir los Pedazos no usa ninguna. */
    fun hayClavePara(paso: PasoProcesamiento): Boolean = when (paso) {
        PasoProcesamiento.UNIR_PEDAZOS -> true
        PasoProcesamiento.TRANSCRIBIR -> elevenLabs != EstadoDeClave.FALTA
        PasoProcesamiento.RESUMIR -> anthropic != EstadoDeClave.FALTA
    }
}
