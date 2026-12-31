package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDeFormaDeTranscripcion
import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.AlmacenDeFormaEnMemoria
import app.reuniones.reuniones.AlmacenDelModelo
import app.reuniones.reuniones.ColaDeProcesamiento
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Precios
import app.reuniones.reuniones.SinDescargador
import app.reuniones.reuniones.SinModelo
import app.reuniones.reuniones.SinTranscriptorEnElTelefono
import app.reuniones.reuniones.Transcriptor
import app.reuniones.reuniones.TranscriptorEnElTelefono
import app.reuniones.reuniones.Transcrita
import app.reuniones.reuniones.tiempoDeTranscribirEnElTelefono
import app.reuniones.reuniones.tiempoEsperado
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.Reloj
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Resumida
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TareaAbiertaDeConversacion
import app.reuniones.reuniones.conNombres
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.claveDeNombre
import app.reuniones.reuniones.filaDeLista
import app.reuniones.reuniones.vocesDe
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Una cola que no hace nada: el valor por defecto. En la app es WorkManager. */
private object SinCola : ColaDeProcesamiento {
    override fun programar(reunionId: Long, deNuevo: Boolean, necesitaInternet: Boolean) = Unit
    override fun cancelar(reunionId: Long) = Unit
}

/** Un resumidor que no resume: el valor por defecto, para quien solo lee chats. */
private object SinResumidor : ResumidorDeConversacion {
    override suspend fun resumirConversacion(mensajes: String, dias: String): Resumida =
        throw FalloDeServicio(TipoFallo.RECHAZADO, "No hay resumidor de Conversaciones")
}

/** Un transcriptor que no transcribe: el valor por defecto, para quien solo lee chats. */
private object SinTranscriptor : Transcriptor {
    override suspend fun transcribir(rutaGrabacion: String, conHablantes: Boolean, alSubir: (Float) -> Unit): Transcrita =
        throw FalloDeServicio(TipoFallo.FALTA_CLAVE, "No hay transcriptor en la nube")
}

/** El reloj de la JVM, para el núcleo sin Android. En la app se pasa el del sistema, que cuenta también con la pantalla apagada. */
private object RelojDeLaJvm : Reloj {
    override fun ahora(): Instant = Instant.now()
    override fun marca(): Duration = Duration.ofNanos(System.nanoTime())
}

/** En qué está el chat que se está compartiendo. Es lo que muestra la hoja «Compartir». */
sealed interface ChatEnLaHoja {
    data object Leyendo : ChatEnLaHoja

    /**
     * El chat se leyó. Se guardan los días de [desde] a [hasta], que son los de la [opcion] elegida; [cuenta] dice cuánto hay en ellos.
     * [opciones] dice cuánto hay en cada opción fija, para mostrarlo antes de elegir. Los días siempre caen entre [primerDia] y [ultimoDia].
     */
    data class Leido(
        val nombre: String,
        val primerDia: LocalDate,
        val ultimoDia: LocalDate,
        val opcion: OpcionDeDias,
        val desde: LocalDate,
        val hasta: LocalDate,
        val cuenta: CuentaDeDias,
        val opciones: Map<OpcionDeDias, CuentaDeDias>,
        /** El chat no trae ningún audio: se exportó sin archivos. */
        val sinAudios: Boolean = false,
        /** El usuario ya tocó «Crear Conversación». */
        val creando: Boolean = false,
        /** Si se transcriben los audios de estos días, y cómo. Null si no llegó ninguno: no hay nada que preguntar. */
        val permiso: PermisoDeTranscribir? = null,
        /** Los días elegidos entran en un solo Resumen. Si no, «Crear Conversación» no se puede tocar. */
        val entra: Boolean = true,
        /** Si no [entra]: el primer día desde el que sí entra, hasta [hasta]. Vacío (null) si ni el último día solo entra. */
        val usarDesde: LocalDate? = null,
    ) : ChatEnLaHoja {
        val dias: ClosedRange<LocalDate> get() = desde..hasta
    }

    /** No quedó nada guardado. */
    data class NoSePudo(val motivo: Motivo) : ChatEnLaHoja

    /** Ya está la Conversación. La pantalla la abre y llama a [Conversaciones.cancelar] para cerrar la hoja. */
    data class Creada(val id: Long) : ChatEnLaHoja

    enum class Motivo { FORMATO_DESCONOCIDO, FALTA_ESPACIO }
}

/**
 * Los Autores (numerados desde 1 por aparición) y los Mensajes (numerados desde 1 en el orden del chat) de [elegidos].
 * Es lo mismo que se guarda y lo que se le manda a Claude, así que la hoja mide el pedido de verdad.
 */
private fun armarMensajes(elegidos: List<MensajeLeido>, audioDe: (MensajeLeido) -> Audio?): Pair<List<Autor>, List<Mensaje>> {
    val autores = elegidos.map { it.autor }.distinct().mapIndexed { i, nombre -> Autor(i + 1, nombre) }
    val numeros = autores.associate { it.nombreDeWhatsApp to it.numero }
    val mensajes = elegidos.mapIndexed { i, m -> Mensaje(i + 1, numeros.getValue(m.autor), m.fecha, m.tipo, m.texto, audioDe(m)) }
    return autores to mensajes
}

/** Qué días del chat se guardan. Todas cuentan hasta el último día con mensajes. */
enum class OpcionDeDias { ULTIMO_DIA, ULTIMOS_3, ULTIMOS_7, TODO, OTROS }

/**
 * Lo que hay en unos días del chat. [audios] son todos los del chat; [audiosQueNoLlegaron] son los que no vinieron en el ZIP,
 * y [minutos] suma solo los que sí vinieron (0 si no hay, y al menos 1 si hay alguno con duración).
 */
data class CuentaDeDias(val mensajes: Int, val audios: Int, val minutos: Int, val audiosQueNoLlegaron: Int = 0)

/**
 * Las Conversaciones de WhatsApp. No sabe de Android.
 * Recibe el ZIP de un chat, lo lee, y guarda los días elegidos en un [RepositorioDeConversaciones] y sus audios en [ArchivosDeChats].
 *
 * Hay un solo chat en la hoja por vez, y vive acá y no en la pantalla: girar el teléfono o cambiar de app no lo pierde.
 */
class Conversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val archivos: ArchivosDeChats,
    private val resumidor: ResumidorDeConversacion = SinResumidor,
    /** Corre [procesar] en segundo plano. Sin ella, la Conversación queda esperando. */
    private val cola: ColaDeProcesamiento = SinCola,
    /** La misma marca «Sin Saldo» de Anthropic que usan las Reuniones: el aviso de la Lista la lee. */
    marcaDeAnthropic: SinSaldoDeAnthropic = SinSaldoDeAnthropic(),
    reloj: Reloj = RelojDeLaJvm,
    /** Los nombres ya usados en las Reuniones, para ofrecerlos al nombrar un Autor. */
    private val nombresDeReuniones: Flow<List<String>> = flowOf(emptyList()),
    transcriptor: Transcriptor = SinTranscriptor,
    transcriptorEnElTelefono: TranscriptorEnElTelefono = SinTranscriptorEnElTelefono,
    private val almacenDelModelo: AlmacenDelModelo = SinModelo,
    private val descargador: DescargadorDelModelo = SinDescargador,
    /** Con qué forma se transcribió la última vez. Es la misma preferencia que usan las Reuniones. */
    private val almacenDeForma: AlmacenDeFormaDeTranscripcion = AlmacenDeFormaEnMemoria(),
    /** El Saldo de ElevenLabs: se marca si se acaba y se vuelve a leer después de transcribir en la nube. */
    consultaDeSaldo: ConsultaDeSaldo? = null,
) {
    private val procesador = ProcesadorDeConversaciones(
        repositorio, resumidor, cola, marcaDeAnthropic, reloj,
        transcriptor, transcriptorEnElTelefono, almacenDelModelo, descargador, consultaDeSaldo,
    )
    private val rehacer = RehacerConversaciones(repositorio, cola, procesador.mutex)
    private val audiosBorrables = BorrarAudiosDeConversaciones(repositorio, archivos, procesador.mutex)

    private val _enLaHoja = MutableStateFlow<ChatEnLaHoja?>(null)

    /** El chat que se está compartiendo. Vacío (null) si la hoja no está. */
    val enLaHoja: StateFlow<ChatEnLaHoja?> = _enLaHoja.asStateFlow()

    /** Cuida [trabajo], [leido] y [limpio]. */
    private val turno = Mutex()

    /** Lo que se está copiando, leyendo o creando. */
    private var trabajo: Job? = null

    @Volatile
    private var leido: ChatLeido? = null
    private var limpio = false

    private class ChatLeido(
        val nombre: String,
        val mensajes: List<MensajeLeido>,
        /** Los audios que sí vinieron en el ZIP, por su nombre, con lo que duran. */
        val duraciones: Map<String, Duration?>,
        val resumidor: ResumidorDeConversacion,
        /** Lo marcado en el permiso. Queda acá para no perderlo al pasar por días sin audios. Null es «Ahora no». */
        @Volatile var forma: FormaDeTranscripcion?,
    ) {
        val primerDia: LocalDate = mensajes.minOf { it.fecha.toLocalDate() }
        val ultimoDia: LocalDate = mensajes.maxOf { it.fecha.toLocalDate() }

        fun rango(opcion: OpcionDeDias): ClosedRange<LocalDate> = when (opcion) {
            OpcionDeDias.ULTIMO_DIA, OpcionDeDias.OTROS -> ultimoDia..ultimoDia
            OpcionDeDias.ULTIMOS_3 -> maxOf(primerDia, ultimoDia.minusDays(2))..ultimoDia
            OpcionDeDias.ULTIMOS_7 -> maxOf(primerDia, ultimoDia.minusDays(6))..ultimoDia
            OpcionDeDias.TODO -> primerDia..ultimoDia
        }

        fun cuenta(dias: ClosedRange<LocalDate>): CuentaDeDias {
            val delRango = mensajes.filter { it.fecha.toLocalDate() in dias }
            val audios = delRango.filter { it.tipo == TipoDeMensaje.AUDIO }
            val llegados = audios.filter { it.archivo != null && it.archivo in duraciones }
            val segundos = llegados.sumOf { duraciones[it.archivo]?.seconds ?: 0L }
            val minutos = if (segundos <= 0) 0 else maxOf(1L, Math.round(segundos / 60.0)).toInt()
            return CuentaDeDias(delRango.size, audios.size, minutos, audios.size - llegados.size)
        }

        /** Lo que dura cada audio que llegó, de esos días. */
        fun audiosQueLlegaron(dias: ClosedRange<LocalDate>): List<Duration?> = mensajes
            .filter { it.fecha.toLocalDate() in dias && it.tipo == TipoDeMensaje.AUDIO && it.archivo in duraciones }
            .map { duraciones[it.archivo] }

        /** Los tokens que se estiman para [dias]: se arma el mismo pedido que se mandaría, con sus instrucciones. */
        fun tokens(dias: ClosedRange<LocalDate>): Long {
            val elegidos = mensajes.filter { it.fecha.toLocalDate() in dias }
            val (autores, numerados) = armarMensajes(elegidos) { m ->
                if (m.tipo != TipoDeMensaje.AUDIO) return@armarMensajes null
                Audio(if (m.archivo != null && m.archivo in duraciones) EstadoDeAudio.PENDIENTE else EstadoDeAudio.NO_LLEGO)
            }
            val pedido = pedidoDeResumen(autores, numerados)
            val segundos = elegidos.filter { it.tipo == TipoDeMensaje.AUDIO && it.archivo in duraciones }
                .sumOf { duraciones[it.archivo]?.seconds ?: 0L }
            return tokensEstimados(resumidor.pedidoCompleto(pedido.mensajes, pedido.dias), segundos)
        }

        /** El primer día desde el que [dias] hasta su último día entra, o null si ni ese último día solo entra. */
        fun desdeQueEntra(dias: ClosedRange<LocalDate>): LocalDate? {
            val ultimo = dias.endInclusive
            if (tokens(ultimo..ultimo) > LIMITE_DE_TOKENS) return null
            // Cuantos más días, más tokens: se busca el corte de a mitades. El día de «no» no entra; el de «si», sí.
            var no = -1L
            var si = ChronoUnit.DAYS.between(dias.start, ultimo)
            while (si - no > 1) {
                val medio = (no + si) / 2
                if (tokens(dias.start.plusDays(medio)..ultimo) <= LIMITE_DE_TOKENS) si = medio else no = medio
            }
            val dia = dias.start.plusDays(si)
            // Un día sin mensajes no sirve de punto de partida: se sube al primero que tenga.
            return mensajes.map { it.fecha.toLocalDate() }.filter { it >= dia && it <= ultimo }.minOrNull() ?: dia
        }

        fun hoja(opcion: OpcionDeDias, dias: ClosedRange<LocalDate>): ChatEnLaHoja.Leido {
            val tokens = tokens(dias)
            val entra = tokens <= LIMITE_DE_TOKENS
            return hojaDe(opcion, dias, entra, if (entra) null else desdeQueEntra(dias))
        }

        private fun hojaDe(opcion: OpcionDeDias, dias: ClosedRange<LocalDate>, entra: Boolean, usarDesde: LocalDate?) = ChatEnLaHoja.Leido(
            nombre = nombre,
            primerDia = primerDia,
            ultimoDia = ultimoDia,
            opcion = opcion,
            desde = dias.start,
            hasta = dias.endInclusive,
            cuenta = cuenta(dias),
            opciones = OpcionDeDias.entries.filter { it != OpcionDeDias.OTROS }.associateWith { cuenta(rango(it)) },
            sinAudios = duraciones.isEmpty(),
            entra = entra,
            usarDesde = usarDesde,
        )
    }

    /**
     * La app se abrió. La primera vez borra lo que quedó de una creación que se cortó; después no hace nada.
     * Con [seguirConElChat] (Android cerró la app con la hoja abierta), vuelve a leer el chat que ya estaba copiado.
     */
    suspend fun alAbrir(seguirConElChat: Boolean = false) = trabajar {
        if (limpio) return@trabajar null
        val quedo = seguirConElChat && try {
            archivos.recibido() != null
        } catch (e: IOException) {
            false
        }
        if (!quedo) archivos.descartarRecibido()
        borrarLoQueQuedoAMedias()
        if (quedo) leyendo { leer() } else null
    }

    /** Llegó un chat compartido. Lo copia y lo lee. Reemplaza al que estaba en la hoja, que se borra. Vuelve cuando terminó. */
    suspend fun recibir(chat: ChatCompartido) = trabajar {
        trabajo?.cancelAndJoin()
        archivos.descartarRecibido()
        borrarLoQueQuedoAMedias()
        leyendo {
            archivos.recibir(chat)
            leer()
        }
    }

    /** Elige una de las opciones de días. «Otros días» deja los que ya estaban. No hace nada si el chat ya se está creando. */
    fun elegirDias(opcion: OpcionDeDias) = cambiarDias { chat, actual ->
        chat.hoja(opcion, if (opcion == OpcionDeDias.OTROS) actual.dias else chat.rango(opcion))
    }

    /** Mueve «Desde» [dias] días (con signo), sin salir del chat ni pasar de «Hasta». Pasa a «Otros días». */
    fun moverDesde(dias: Long) = cambiarDias { chat, actual ->
        chat.hoja(OpcionDeDias.OTROS, actual.desde.plusDays(dias).coerceIn(chat.primerDia, actual.hasta)..actual.hasta)
    }

    /** Mueve «Hasta» [dias] días (con signo), sin salir del chat ni pasar por «Desde». Pasa a «Otros días». */
    fun moverHasta(dias: Long) = cambiarDias { chat, actual ->
        chat.hoja(OpcionDeDias.OTROS, actual.desde..actual.hasta.plusDays(dias).coerceIn(actual.desde, chat.ultimoDia))
    }

    /** Marca cómo se transcriben los audios. Null es «Ahora no». No hace nada si el chat ya se está creando. */
    fun elegirForma(forma: FormaDeTranscripcion?) = cambiarDias { chat, actual ->
        chat.forma = forma
        actual
    }

    /** El botón «Usar desde…» del aviso de largo: elige los últimos días que entran, hasta el mismo «Hasta». Pasa a «Otros días». */
    fun usarLosDiasQueEntran() = cambiarDias { chat, actual ->
        val desde = actual.usarDesde ?: return@cambiarDias actual
        chat.hoja(OpcionDeDias.OTROS, desde..actual.hasta)
    }

    private fun cambiarDias(nuevo: (ChatLeido, ChatEnLaHoja.Leido) -> ChatEnLaHoja.Leido) {
        val chat = leido ?: return
        _enLaHoja.update { actual ->
            if (actual is ChatEnLaHoja.Leido && !actual.creando) conPermiso(chat, nuevo(chat, actual)) else actual
        }
    }

    private fun conPermiso(chat: ChatLeido, hoja: ChatEnLaHoja.Leido): ChatEnLaHoja.Leido {
        val audios = chat.audiosQueLlegaron(hoja.dias)
        return hoja.copy(permiso = if (audios.isEmpty()) null else permiso(audios, chat.forma))
    }

    private fun permiso(audios: List<Duration?>, forma: FormaDeTranscripcion?): PermisoDeTranscribir {
        val duracion = audios.filterNotNull().fold(Duration.ZERO, Duration::plus)
        return PermisoDeTranscribir(
            audios = audios.size,
            duracion = duracion,
            dolares = Precios.dolaresDeTranscribir(duracion),
            tiempoEnLaNube = tiempoEsperado(PasoProcesamiento.TRANSCRIBIR, duracion, anteriores = emptyList()),
            tiempoEnElTelefono = tiempoDeTranscribirEnElTelefono(duracion),
            forma = forma,
            modeloListo = almacenDelModelo.estaListo(),
            pesoDelModelo = almacenDelModelo.pesoEnBytes(),
        )
    }

    /** Crea la Conversación con los días elegidos del chat leído y descarta el resto. Vuelve cuando terminó. */
    suspend fun crear() = trabajar {
        val chat = leido
        val actual = _enLaHoja.value
        // Un segundo toque no crea otra.
        // Sin mensajes en los días elegidos no hay nada que guardar.
        if (chat == null || actual !is ChatEnLaHoja.Leido || actual.creando || actual.cuenta.mensajes == 0) return@trabajar null
        // Si no entra en un solo Resumen no se crea, y no se parte: el usuario elige menos días.
        if (!actual.entra) return@trabajar null
        _enLaHoja.value = actual.copy(creando = true)
        suspend { guardar(chat, actual.dias, actual.permiso?.forma) }
    }

    /** Cierra la hoja: para lo que se esté haciendo y borra lo que llegó. Una Conversación ya creada queda. */
    suspend fun cancelar() = turno.withLock {
        trabajo?.cancelAndJoin()
        trabajo = null
        leido = null
        _enLaHoja.value = null
        archivos.descartarRecibido()
    }

    /** Las filas de la Lista, con las cuentas de su Resumen, de la más nueva a la más vieja por su último mensaje. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun filas(): Flow<List<FilaDeConversacion>> = repositorio.observarTodas().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(
            todas.sortedByDescending { it.ultimoMensaje }.map { c ->
                combine(repositorio.observarResumen(c.id), avance(c)) { resumen, avance -> filaDeLista(c, resumen, avance) }
            },
        ) { it.toList() }
    }

    /** «Transcribiendo audio 3 de 6». Vacío (null) si no se está transcribiendo. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun avance(id: Long): Flow<AvanceDeAudios?> = conversacion(id).flatMapLatest { c -> if (c == null) flowOf(null) else avance(c) }

    private fun avance(conversacion: Conversacion): Flow<AvanceDeAudios?> =
        if (conversacion.estado == EstadoReunion.TRANSCRIBIENDO) procesador.avance(conversacion.id) else flowOf(null)

    /** El Resumen de una Conversación. Vacío (null) mientras no hay, o si no había ningún texto que resumir. */
    fun resumen(id: Long): Flow<Resumen?> = repositorio.observarResumen(id)

    /** El Costo de una Conversación: los minutos de todos los intentos en la nube y el Resumen. Vacío (null) mientras no hay. */
    fun costo(id: Long): Flow<Costo?> = repositorio.observarCosto(id)

    /**
     * Hace lo que falta de la Conversación: transcribir sus audios, si se pidió, y su Resumen. Lo llama la cola,
     * con el mismo [exigiaInternet] con el que se programó.
     */
    suspend fun procesar(id: Long, exigiaInternet: Boolean = true): ResultadoProcesamiento = procesador.procesar(id, exigiaInternet)

    /**
     * Si el trabajo puede seguir cuando Android no deja ponerlo en primer plano. Transcribir en el teléfono no:
     * un audio largo se cortaría a los 10 minutos y volvería a empezar sin terminar nunca.
     */
    suspend fun sePuedeProcesarSinPrimerPlano(id: Long): Boolean = procesador.necesitaInternet(id)

    /** Si la Conversación [id] espera que se baje el Modelo, cuánto lleva la descarga. Vacío (null) si no la espera. */
    fun descargaQueEspera(id: Long): Flow<EstadoDelModelo.Descargando?> = procesador.descargaQueEspera(id)

    /** Las Conversaciones que esperan el Modelo o lo usan. Ajustes cuenta cuántas son antes de borrarlo. */
    suspend fun queUsanElModelo(): List<Conversacion> = procesador.queUsanElModelo()

    /** El usuario borra el Modelo: las que lo esperaban o lo usaban vuelven a Sin transcribir. Llamar antes de borrar sus archivos. */
    suspend fun devolverLasDelModelo(): Int = procesador.devolverLasDelModelo()

    /** La descarga cambió: al terminar, las que esperaban el Modelo siguen solas; si falló, muestran el error. */
    suspend fun alCambiarLaDescarga(estado: EstadoDeLaDescarga) = procesador.alCambiarLaDescarga(estado)

    /** Sigue la descarga mientras la app vive: lo lanza la app una sola vez, en su ámbito. */
    suspend fun vigilarLaDescarga() {
        descargador.estado.collect { alCambiarLaDescarga(it) }
    }

    /** Para llamar al abrir la app: lo que tenía permiso y no terminó vuelve a la cola, sin duplicar lo que ya está en ella. */
    suspend fun recuperarInterrumpidas() = procesador.recuperarInterrumpidas()

    /** El botón Reintentar. */
    suspend fun reintentar(id: Long) = procesador.reintentar(id)

    /** El botón Reintentar de un audio sin transcribir: lo prueba de nuevo, solo ese, con la forma de la Conversación. */
    suspend fun reintentarAudio(id: Long, numero: Int) = procesador.reintentarAudio(id, numero)

    /** Por qué falló el último Reintentar de cada audio, por el número de su mensaje. Se borra al volver a probarlo. */
    fun fallasAlReintentar(id: Long): Flow<Map<Int, ErrorProcesamiento>> = procesador.fallasAlReintentar(id)

    /** Si hay que ofrecer «Rehacer el Resumen»: un audio se transcribió después de escribirlo. No se rehace solo. */
    fun ofrecerRehacer(id: Long): Flow<Boolean> = procesador.ofrecerRehacer(id)

    /** Las Estadísticas de una Conversación: su Costo y lo que mandó cada persona. Se actualizan mientras se procesa. */
    fun estadisticas(id: Long): Flow<EstadisticasDeConversacion> = estadisticasDe(repositorio, id)

    /** Lo que se gastó en todas las Conversaciones juntas, para el total de Ajustes (se suma al de las Reuniones con [mas]). */
    fun estadisticasGlobales(): Flow<EstadisticasGlobales> = estadisticasGlobalesDe(repositorio)

    /** Qué perdería y cuánto costaría rehacer el Resumen. Vacío si no se puede ahora. */
    suspend fun avisoDeRehacer(id: Long): AvisoDeRehacer? = rehacer.avisoDeRehacer(id)

    /** Le pide a Claude un Resumen nuevo con lo que ya está escrito. El viejo queda hasta que llegue el nuevo. */
    suspend fun rehacerResumen(id: Long) = rehacer.rehacerResumen(id)

    /** Qué perdería y cuánto costaría transcribir en la nube los audios que se transcribieron en el teléfono. Vacío si no se puede. */
    suspend fun avisoDeTranscribirEnLaNube(id: Long): AvisoDeTranscribirEnLaNube? = rehacer.avisoDeTranscribirEnLaNube(id)

    /** Transcribe en la nube los audios guardados (ver [RehacerConversaciones.transcribirEnLaNube]) y rehace el Resumen. Solo lo pide el usuario: la app nunca pasa sola a la nube. */
    suspend fun transcribirEnLaNube(id: Long) = rehacer.transcribirEnLaNube(id)

    /** Al volver de Ajustes: si la Conversación falló por falta de clave y esa clave ya está, vuelve a procesarla. */
    suspend fun reintentarSiFaltabaLaClave(id: Long, configuracion: Configuracion) = procesador.reintentarSiFaltabaLaClave(id, configuracion)

    /**
     * El permiso para transcribir los audios que quedan de una Conversación Sin transcribir, con el precio y el tiempo de lo que falta.
     * Vacío (null) si no queda ningún audio por transcribir. Viene marcada la última forma usada, como en la hoja «Compartir».
     * Se actualiza si cambian los audios o la descarga del Modelo.
     */
    fun permisoDeAudios(id: Long): Flow<PermisoDeTranscribir?> =
        combine(repositorio.observarMensajes(id), descargador.estado) { mensajes, _ ->
            val audios = mensajes.audiosPendientes().filter { it.audio?.ruta != null }.map { it.audio?.duracion }
            if (audios.isEmpty()) null else permiso(audios, almacenDeForma.ultima() ?: FormaDeTranscripcion.EN_LA_NUBE)
        }

    /**
     * «Resumir solo los textos»: una Conversación Sin transcribir, o parada porque falló la Transcripción de todos sus audios, se
     * resume sin transcribirlos y queda Sin transcribir. Los audios solo suman el texto que ya tienen. No hace nada si no se puede
     * ([sePuedeResumirSoloLosTextos]).
     */
    suspend fun resumirSoloLosTextos(id: Long) = procesador.resumirSoloLosTextos(id)

    /**
     * «Transcribir los audios» de una Conversación Sin transcribir, de la forma que el usuario eligió en el permiso. Al terminar
     * se escribe otro Resumen, también si ya había uno de solo textos (las Tareas hechas se pierden: ver [tareasQueSePierden]).
     * La forma elegida pasa a ser la que viene marcada la próxima vez. No hace nada si no queda ningún audio por transcribir.
     */
    suspend fun transcribirLosAudios(id: Long, forma: FormaDeTranscripcion) {
        if (procesador.transcribirLosAudios(id, forma)) almacenDeForma.guardar(forma)
    }

    /**
     * Marca o desmarca la Tarea [indice] del Resumen. No hace nada si en ese lugar ahora hay otra que no es [esperada], la que
     * vio el usuario.
     */
    suspend fun marcarTarea(id: Long, indice: Int, hecha: Boolean, esperada: Tarea) = procesador.marcarTarea(id, indice, hecha, esperada)

    /** Cambia el título de la Conversación. Un título en blanco devuelve el nombre del chat. */
    suspend fun cambiarTitulo(id: Long, titulo: String) = procesador.cambiarTitulo(id, titulo)

    /** Las Tareas abiertas de todas las Conversaciones, con los nombres de los Autores: de la más nueva a la más vieja, en el orden de su Resumen. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun tareasAbiertas(): Flow<List<TareaAbiertaDeConversacion>> = repositorio.observarTodas().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(todas.sortedByDescending { it.ultimoMensaje }.map { c -> repositorio.observarResumen(c.id).map { tareasAbiertas(c, it) } }) { it.toList().flatten() }
    }

    private fun tareasAbiertas(conversacion: Conversacion, resumen: Resumen?): List<TareaAbiertaDeConversacion> {
        if (resumen == null) return emptyList()
        return resumen.tareas.zip(resumen.conNombres(conversacion.nombresDeAutores, PALABRA_AUTOR).tareas).mapIndexedNotNull { indice, (tarea, conNombres) ->
            if (tarea.hecha) null else TareaAbiertaDeConversacion(conversacion, indice, tarea, conNombres)
        }
    }

    /**
     * Le pone nombre a un Autor. Un nombre en blanco vuelve al de WhatsApp. Los mensajes y el Resumen guardados no cambian:
     * los nombres se aplican al mostrar.
     *
     * Si otro Autor ya tiene ese nombre (sin contar mayúsculas ni espacios en los bordes), los dos son la misma persona y se
     * escribe igual que el que ya estaba. Con [todasSusVoces], el nombre cambia también en los demás Autores de la misma persona.
     */
    suspend fun nombrarAutor(id: Long, autor: Int, nombre: String, todasSusVoces: Boolean = false) {
        val autores = repositorio.buscar(id)?.autores ?: return
        if (autores.none { it.numero == autor }) return
        val voces = if (todasSusVoces) vocesDe(autor, autores.nombres()) else listOf(autor)
        val escrito = nombre.trim().ifEmpty { null }?.let { limpio ->
            autores.firstOrNull { it.numero !in voces && claveDeNombre(it.nombre) == claveDeNombre(limpio) }?.nombre ?: limpio
        }
        voces.forEach { repositorio.nombrarAutor(id, it, escrito) }
    }

    /**
     * Los nombres para elegir al nombrar un Autor de la Conversación [id]: primero los de esa Conversación,
     * después los de las demás (de la más nueva a la más vieja) y los de las Reuniones. Sin repetir.
     */
    fun nombresParaElegir(id: Long): Flow<List<String>> = combine(repositorio.observarTodas(), nombresDeReuniones) { todas, deReuniones ->
        val propia = todas.filter { it.id == id }
        (nombresUsados(propia) + nombresUsados(todas.filter { it.id != id }) + deReuniones).distinctBy(::claveDeNombre)
    }

    /** Una Conversación por su id. Vacío si no existe. */
    fun conversacion(id: Long): Flow<Conversacion?> =
        repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } }

    /** Los mensajes de una Conversación, en el orden del chat. */
    fun mensajes(id: Long): Flow<List<Mensaje>> = repositorio.observarMensajes(id)

    /**
     * Lo que se pierde al borrar los audios de la Conversación [id]. Vacío (null) mientras no se puede: solo cuando la transcripción
     * terminó (está Lista y no queda ningún audio por transcribir) y todavía hay audios guardados. Se actualiza solo.
     */
    fun avisoDeBorrarAudios(id: Long): Flow<AvisoDeBorrarAudios?> =
        combine(conversacion(id), repositorio.observarMensajes(id)) { conversacion, mensajes -> audiosBorrables.aviso(conversacion, mensajes) }
            .distinctUntilChanged()

    /**
     * Borra todos los audios de la Conversación juntos y conserva los mensajes, las Transcripciones y el Resumen. Un audio que falló ya no
     * se puede reintentar, y ya no se ofrece transcribir en la nube. Quien llama confirma antes con el usuario. No hace nada si ahora no se puede.
     */
    suspend fun borrarLosAudios(id: Long) = audiosBorrables.borrar(id)

    /** Borra la Conversación entera, con sus audios. */
    suspend fun borrar(id: Long) {
        val conversacion = repositorio.buscar(id) ?: return
        cola.cancelar(id)
        // Primero los audios: si se corta acá, la Conversación sigue en la Lista y se puede volver a borrar.
        archivos.borrar(conversacion.carpeta)
        repositorio.borrar(id)
    }

    /**
     * Prepara un trabajo con el turno tomado, lo larga y espera a que termine sin el turno, así [cancelar] puede pararlo.
     * [preparar] da null si no hay nada que hacer.
     */
    private suspend fun trabajar(preparar: suspend () -> (suspend () -> Unit)?): Unit = coroutineScope {
        val nuevo = turno.withLock {
            preparar()?.let { hacer -> launch { intentar(hacer) }.also { trabajo = it } }
        }
        nuevo?.join()
    }

    private fun leyendo(hacer: suspend () -> Unit): suspend () -> Unit {
        leido = null
        _enLaHoja.value = ChatEnLaHoja.Leyendo
        return hacer
    }

    private suspend fun intentar(hacer: suspend () -> Unit) {
        val motivo = try {
            return hacer()
        } catch (e: CancellationException) {
            throw e
        } catch (e: SinEspacioParaElChat) {
            ChatEnLaHoja.Motivo.FALTA_ESPACIO
        } catch (e: Exception) {
            ChatEnLaHoja.Motivo.FORMATO_DESCONOCIDO
        }
        leido = null
        archivos.descartarRecibido()
        _enLaHoja.value = ChatEnLaHoja.NoSePudo(motivo)
    }

    /** Solo antes de crear la primera de esta apertura: una carpeta sin Conversación es de una creación que se cortó. */
    private suspend fun borrarLoQueQuedoAMedias() {
        if (limpio) return
        archivos.borrarSalvo(repositorio.observarTodas().first().map { it.carpeta }.toSet())
        limpio = true
    }

    private suspend fun leer() {
        val recibido = archivos.recibido() ?: throw IOException("No llegó el chat")
        val archivo = archivoDelChat(recibido.archivos) ?: throw IOException("El ZIP no trae un chat")
        val contexto = currentCoroutineContext()
        val lector = LectorDeChat()
        recibido.leerLineas(archivo) {
            contexto.ensureActive()
            lector.linea(it)
        }
        val mensajes = lector.terminar()
        // Un chat que solo tiene avisos de WhatsApp tampoco sirve: no hay nada para guardar.
        if (mensajes.isEmpty()) throw IOException("Ninguna línea es un mensaje")
        val nombre = nombreDelChat(texto = archivo, zip = recibido.nombre)
        val llegaron = recibido.archivos.toSet()
        val audios = mensajes.filter { it.tipo == TipoDeMensaje.AUDIO }.mapNotNull { it.archivo }.distinct().filter { it in llegaron }
        val duraciones = archivos.duraciones(audios)
        contexto.ensureActive()
        val chat = ChatLeido(nombre, mensajes, duraciones, resumidor, forma = almacenDeForma.ultima() ?: FormaDeTranscripcion.EN_LA_NUBE)
        leido = chat
        _enLaHoja.value = conPermiso(chat, chat.hoja(OpcionDeDias.ULTIMO_DIA, chat.rango(OpcionDeDias.ULTIMO_DIA)))
    }

    /** [elegida] es la forma de transcribir los audios. Null es «Ahora no», o que no hay audios. */
    private suspend fun guardar(chat: ChatLeido, dias: ClosedRange<LocalDate>, elegida: FormaDeTranscripcion?) {
        val elegidos = chat.mensajes.filter { it.fecha.toLocalDate() in dias }
        val recibido = archivos.recibido() ?: throw IOException("El chat ya no está")
        val queLlegaron = recibido.archivos.toSet()
        val guardados = archivos.guardarAudios(
            elegidos.filter { it.tipo == TipoDeMensaje.AUDIO }.mapNotNull { it.archivo }.distinct().filter { it in queLlegaron },
        )
        val forma = elegida.takeIf { guardados.audios.isNotEmpty() }
        var creada = false
        try {
            val (autores, mensajes) = armarMensajes(elegidos) { it.audio(guardados) }
            val conversacion = Conversacion(
                id = 0,
                nombreDelChat = chat.nombre,
                autores = autores,
                primerMensaje = mensajes.minOf { it.fecha },
                ultimoMensaje = mensajes.maxOf { it.fecha },
                cantidadDeMensajes = mensajes.size,
                cantidadDeAudios = mensajes.count { it.tipo == TipoDeMensaje.AUDIO },
                carpeta = guardados.carpeta,
                // Sin audios guardados se resume enseguida; con ellos, solo se sigue si el usuario eligió cómo transcribirlos.
                estado = if (guardados.audios.isEmpty() || forma != null) EstadoReunion.ESPERANDO_PROCESAMIENTO else EstadoReunion.SIN_TRANSCRIBIR,
                forma = forma,
            )
            // Guardarla no se corta a la mitad: o queda entera, o no queda.
            withContext(NonCancellable) {
                val id = repositorio.crear(conversacion, mensajes)
                creada = true
                if (forma != null) almacenDeForma.guardar(forma)
                if (conversacion.enElTelefono && !almacenDelModelo.estaListo()) descargador.pedir()
                if (conversacion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO) cola.programar(id, necesitaInternet = !conversacion.enElTelefono)
                leido = null
                _enLaHoja.value = ChatEnLaHoja.Creada(id)
                archivos.descartarRecibido()
            }
        } finally {
            if (!creada) withContext(NonCancellable) { archivos.borrar(guardados.carpeta) }
        }
    }

    private fun MensajeLeido.audio(guardados: AudiosGuardados): Audio? {
        if (tipo != TipoDeMensaje.AUDIO) return null
        val guardado = guardados.audios[archivo] ?: return Audio(EstadoDeAudio.NO_LLEGO)
        return Audio(EstadoDeAudio.PENDIENTE, guardado.ruta, guardado.duracion)
    }
}