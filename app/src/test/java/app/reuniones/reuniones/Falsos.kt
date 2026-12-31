package app.reuniones.reuniones

import java.time.Duration
import java.time.Instant

/** Termina la Grabación y contesta «Transcribir» a la pregunta, como el usuario que quiere procesarla ya. */
suspend fun Reuniones.terminarYTranscribir() {
    terminar()
    porConfirmarTranscripcion.value?.let { transcribir(it.reunion.id, FormaDeTranscripcion.EN_LA_NUBE) }
}

/** Carga un audio y contesta «Transcribir» a la pregunta. */
suspend fun Reuniones.cargarYTranscribir(audio: AudioACargar): Reunion =
    cargar(audio).also { transcribir(it.id, FormaDeTranscripcion.EN_LA_NUBE) }

/** Reloj que avanza solo cuando el test lo pide. */
class RelojFalso(private var instante: Instant) : Reloj {
    private var transcurrido = Duration.ZERO

    override fun ahora(): Instant = instante
    override fun marca(): Duration = transcurrido

    fun avanzar(tiempo: Duration) {
        instante += tiempo
        transcurrido += tiempo
    }
}

/** Transcriptor que no llama a ElevenLabs: devuelve lo que el test le pide, o falla. */
class TranscriptorFalso : Transcriptor {
    var segmentos: List<Segmento> = listOf(Segmento(1, Duration.ZERO, Duration.ofSeconds(4), "Bueno, arranquemos."))
    var falla: TipoFallo? = null

    /** El mensaje del servicio que acompaña a [falla], si lo hay. */
    var detalleFalla: String? = null

    /** Los segundos de audio que "mandó" en cada intento. */
    var segundosAudio: Double? = 600.0

    /** El uso que informa un intento fallido, como un servicio que cobra aunque falle. Vacío: no informa nada. */
    var costoAlFallar: Costo? = null

    /** Una excepción que no es un FalloDeServicio, como un error que el adaptador no esperaba. */
    var excepcion: Exception? = null
    val transcritas = mutableListOf<String>()

    /** Se llama mientras "transcribe", para mirar cómo se ve la Reunión en ese momento. */
    var durante: suspend () -> Unit = {}

    private var alSubir: (Float) -> Unit = {}

    /** Avisa, como el Transcriptor real mientras manda el audio, cuánto se subió. Solo sirve dentro de [durante]. */
    fun subir(fraccion: Float) = alSubir(fraccion)

    /** Si cada Transcripción pedida separaba Hablantes. */
    val conHablantes = mutableListOf<Boolean>()

    override suspend fun transcribir(rutaGrabacion: String, conHablantes: Boolean, alSubir: (Float) -> Unit): Transcrita {
        this.conHablantes += conHablantes
        this.alSubir = alSubir
        transcritas += rutaGrabacion
        durante()
        falla?.let { throw FalloDeServicio(it, "falla de prueba", costo = costoAlFallar, detalle = detalleFalla) }
        excepcion?.let { throw it }
        return Transcrita(segmentos, segundosAudio)
    }
}

/** Transcriptor en el teléfono que no usa el modelo: devuelve lo que el test le pide, o falla. */
class TranscriptorEnElTelefonoFalso : TranscriptorEnElTelefono {
    var segmentos: List<Segmento> = listOf(Segmento(1, Duration.ZERO, Duration.ofSeconds(4), "Bueno, arranquemos."))
    var falla: TipoFallo? = null
    val transcritas = mutableListOf<String>()

    /** Se llama mientras "transcribe", para mirar cómo se ve la Reunión en ese momento. */
    var durante: suspend () -> Unit = {}

    private var alAvanzar: (Float) -> Unit = {}

    /** Avisa, como el transcriptor real, cuánto de la Transcripción va. Solo sirve dentro de [durante]. */
    fun avanzar(fraccion: Float) = alAvanzar(fraccion)

    override suspend fun transcribir(rutaGrabacion: String, alAvanzar: (Float) -> Unit): List<Segmento> {
        this.alAvanzar = alAvanzar
        transcritas += rutaGrabacion
        durante()
        falla?.let { throw FalloDeServicio(it, "falla de prueba en el teléfono") }
        return segmentos
    }
}

/** Almacén del modelo que dice lo que el test le pide. */
class AlmacenDelModeloFalso : AlmacenDelModelo {
    var listo = false
    var peso = 672_000_000L

    override fun estaListo() = listo
    override fun pesoEnBytes() = peso
    override fun rutaDeArchivos(): String? = if (listo) "/modelo" else null
    override fun borrar() {
        listo = false
    }
}

/** Resumidor que no llama a Claude: devuelve lo que el test le pide, o falla. */
class ResumidorFalso : Resumidor {
    var resumen = Resumen(
        titulo = "Organización de la feria de libros",
        temas = listOf("Fecha y lugar de la feria"),
        decisiones = listOf(Punto("La feria se hace el sábado 14 en el salón grande.")),
        tareas = listOf(Tarea("Pedir 20 mesas a la escuela", "Hablante 1", "esta semana")),
        pendientes = listOf(Punto("¿Se cobra entrada?")),
    )
    var falla: TipoFallo? = null

    /** Los tokens que "usó" en cada intento. */
    var tokensEntrada: Long? = 2_000
    var tokensSalida: Long? = 500

    /** El uso que informa un intento fallido, como un servicio que cobra aunque falle. Vacío: no informa nada. */
    var costoAlFallar: Costo? = null
    val resumidas = mutableListOf<String>()

    /** Si cada Resumen pedido tenía Hablantes en la Transcripción. */
    val conHablantes = mutableListOf<Boolean>()

    /** Se llama mientras "resume", para mirar cómo se ve la Reunión en ese momento. */
    var durante: suspend () -> Unit = {}

    override suspend fun resumir(transcripcion: String, conHablantes: Boolean): Resumida {
        resumidas += transcripcion
        this.conHablantes += conHablantes
        durante()
        falla?.let { throw FalloDeServicio(it, "falla de prueba", costo = costoAlFallar) }
        return Resumida(resumen, tokensEntrada, tokensSalida)
    }
}

/** Cola que anota qué Reuniones se mandaron a procesar, en vez de usar WorkManager. */
class ColaFalsa : ColaDeProcesamiento {
    val programadas = mutableListOf<Long>()
    val reprogramadas = mutableListOf<Long>()

    /** Las Reuniones que se pidieron sin exigir internet. */
    val sinInternet = mutableListOf<Long>()

    override fun programar(reunionId: Long, deNuevo: Boolean, necesitaInternet: Boolean) {
        if (deNuevo) reprogramadas += reunionId else programadas += reunionId
        if (!necesitaInternet) sinInternet += reunionId
    }

    val canceladas = mutableListOf<Long>()

    override fun cancelar(reunionId: Long) {
        canceladas += reunionId
    }
}

/** Grabador que no toca el micrófono: anota qué Reunión graba y qué archivos se borraron. */
class GrabadorFalso : Grabador {
    var grabandoReunion: Long? = null
        private set
    val borradas = mutableListOf<String>()
    var pausado = false
        private set
    var fallarAlIniciar = false

    override fun iniciar(reunionId: Long) {
        if (fallarAlIniciar) throw IllegalStateException("El micrófono está ocupado")
        grabandoReunion = reunionId
        guardado = null
    }

    /** Al terminar, el micrófono falla después de cerrar: lo que ya estaba en disco queda ([enDisco]). */
    var fallarAlTerminar = false

    override fun terminar(): String {
        val id = checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        grabandoReunion = null
        if (fallarAlTerminar) throw IllegalStateException("El micrófono no se cerró bien")
        return ruta(id).also { sinUnir += it }
    }

    /** Lo que "oye" el micrófono ahora. */
    var nivel = 0f
    private var guardado: Duration? = null

    override fun nivel(): Float = nivel
    override fun ultimoGuardado(): Duration? = guardado

    /** El Grabador cerró un pedazo en la marca [marca] del reloj. */
    fun guardarPedazo(marca: Duration) {
        guardado = marca
    }

    fun olvidarPedazos() {
        guardado = null
    }

    override fun pausar() {
        checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        pausado = true
    }

    override fun reanudar() {
        checkNotNull(grabandoReunion) { "No hay Grabación en curso" }
        pausado = false
    }

    override fun borrar(ruta: String) {
        borradas += ruta
    }

    val carpetasBorradas = mutableListOf<Long>()

    override fun borrarArchivos(reunionId: Long) {
        carpetasBorradas += reunionId
    }

    /** Lo que quedó bien grabado en disco de cada Reunión cortada de golpe (sin el último pedazo). */
    val enDisco = mutableMapOf<Long, Duration>()
    private val sinUnir = mutableSetOf<String>()
    val unidas = mutableListOf<String>()
    var fallarAlUnir = false

    override fun recuperar(reunionId: Long): GrabacionRecuperada? {
        val duracion = enDisco[reunionId] ?: return null
        return GrabacionRecuperada(ruta(reunionId), duracion).also { sinUnir += it.ruta }
    }

    override fun faltaUnir(ruta: String): Boolean = ruta in sinUnir

    override fun unir(ruta: String) {
        if (fallarAlUnir) throw java.io.IOException("Pedazo ilegible")
        sinUnir -= ruta
        unidas += ruta
    }

    private fun ruta(id: Long) = "grabaciones/$id/grabacion.m4a"

    /** Lo que se cargó, por Reunión. */
    val cargadas = mutableMapOf<Long, String>()

    override suspend fun cargar(reunionId: Long, audio: AudioACargar): GrabacionCargada {
        audio.abrir().use { it.readBytes() }
        val ruta = "grabaciones/$reunionId/" + audio.nombre
        cargadas[reunionId] = ruta
        return GrabacionCargada(ruta, (audio as AudioFalso).duracion)
    }
}

/** Un audio del teléfono para cargar. Con [ilegible], abrirlo falla como un archivo roto. */
class AudioFalso(
    override val nombre: String,
    override val fecha: Instant? = null,
    override val bytes: Long? = 1_000_000,
    val duracion: Duration = Duration.ofMinutes(30),
    val ilegible: Boolean = false,
) : AudioACargar {
    override fun abrir(): java.io.InputStream =
        if (ilegible) throw java.io.IOException("No se puede leer el audio") else ByteArray(8).inputStream()
}
