package app.reuniones.conversaciones

import app.reuniones.reuniones.AlmacenDelModelo
import app.reuniones.reuniones.ColaDeProcesamiento
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.reuniones.Costo
import app.reuniones.reuniones.DescargadorDelModelo
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoDeLaDescarga
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.FalloDeServicio
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Reloj
import app.reuniones.reuniones.ResultadoProcesamiento
import app.reuniones.reuniones.Reuniones
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.SinSaldoDeAnthropic
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.Transcriptor
import app.reuniones.reuniones.TranscriptorEnElTelefono
import app.reuniones.reuniones.conMencionesAMensajes
import app.reuniones.reuniones.decidirTrasFallo
import app.reuniones.reuniones.fallarSinElModelo
import java.time.Duration
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Procesa una Conversación en segundo plano: transcribe sus audios de a uno, si el usuario lo pidió, y escribe el Resumen.
 * Cada fallo y cada espera se manejan con las mismas reglas que una Reunión ([decidirTrasFallo]).
 */
internal class ProcesadorDeConversaciones(
    private val repositorio: RepositorioDeConversaciones,
    private val resumidor: ResumidorDeConversacion,
    private val cola: ColaDeProcesamiento,
    private val marcaDeAnthropic: SinSaldoDeAnthropic,
    private val reloj: Reloj,
    private val transcriptor: Transcriptor,
    private val transcriptorEnElTelefono: TranscriptorEnElTelefono,
    private val almacenDelModelo: AlmacenDelModelo,
    private val descargador: DescargadorDelModelo,
    private val consultaDeSaldo: ConsultaDeSaldo?,
) {
    /** Cuida que leer, cambiar y guardar una Conversación pase sin que otro cambio se meta en el medio. */
    internal val mutex = Mutex()

    /** El audio que se está transcribiendo ahora, por Conversación. Vive en memoria: lo demás del avance sale de lo guardado. */
    private val enCurso = MutableStateFlow<Map<Long, AudioEnCurso>>(emptyMap())

    /**
     * Las Conversaciones con un trabajo que está pasando por sus audios, y cuál es ese trabajo. Un audio que se suma mientras tanto
     * no necesita otro pedido a la cola, que cortaría el que está en curso (ya cobrado): el mismo trabajo lo ve al terminar el suyo.
     * Se pone y se saca con [mutex] tomado, junto con la mirada que decide si queda algún audio.
     */
    private val transcribiendo = ConcurrentHashMap<Long, Any>()

    /** Los audios (Conversación y mensaje) que el servicio rechazó una vez: les queda un intento, después de los demás. */
    private val rechazados: MutableSet<Pair<Long, Int>> = ConcurrentHashMap.newKeySet()

    /** Cuánto va de los audios de una Conversación que se está transcribiendo. */
    fun avance(id: Long): Flow<AvanceDeAudios?> =
        combine(repositorio.observarMensajes(id), enCurso.map { it[id] }.distinctUntilChanged(), ::avanceDeAudios).distinctUntilChanged()

    /**
     * Hace lo que falta de la Conversación. Un fallo pasajero la deja esperando y pide reintentar más tarde.
     * Cada Transcripción se guarda al terminar: un corte sigue por el audio que faltaba.
     * Sin ningún texto que resumir no llama a Claude: la Conversación queda lista, sin Resumen.
     *
     * [exigiaInternet] dice si la cola pidió este trabajo con internet. Es false solo si faltaba transcribir en el teléfono.
     */
    suspend fun procesar(id: Long, exigiaInternet: Boolean): ResultadoProcesamiento {
        var transcribioEnLaNube = false
        val resultado = try {
            procesarPasos(id, exigiaInternet) { transcribioEnLaNube = true }
        } catch (e: CancellationException) {
            // Android cortó el trabajo o se borró la Conversación: no queda «transcribiendo» ni «resumiendo», vuelve a esperar.
            withContext(NonCancellable) {
                actualizar(id) { if (estado in EN_MARCHA) copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO) else this }
            }
            throw e
        }
        if (transcribioEnLaNube && consultaDeSaldo != null) {
            // ElevenLabs tarda unos segundos en contar lo que se transcribió.
            delay(Reuniones.ESPERA_ANTES_DE_LEER_EL_SALDO.toMillis())
            consultaDeSaldo.consultar()
        }
        return resultado
    }

    private suspend fun procesarPasos(id: Long, exigiaInternet: Boolean, alUsarLaNube: () -> Unit): ResultadoProcesamiento {
        val conversacion = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
        // Lista con un audio pendiente: el usuario pidió reintentar ese audio solo. No se toca nada más.
        if (conversacion.estado == EstadoReunion.LISTA) {
            // Con un error a la vista, espera a que el usuario lo arregle.
            if (conversacion.forma == null || conversacion.error != null) return ResultadoProcesamiento.TERMINADO
            return transcribirAudios(id, conversacion.enElTelefono, exigiaInternet, alUsarLaNube, suelto = true) ?: ResultadoProcesamiento.TERMINADO
        }
        if (conversacion.estado !in PROCESABLES) return ResultadoProcesamiento.TERMINADO
        // Sin una forma elegida no hay permiso: los audios no se tocan y se resume lo que está escrito.
        if (conversacion.forma != null) {
            transcribirAudios(id, conversacion.enElTelefono, exigiaInternet, alUsarLaNube)?.let { return it }
        }
        return resumir(id, exigiaInternet)
    }

    /** Transcribe los audios que faltan, de a uno y en el orden del chat. Null si ya están todos y se puede seguir con el Resumen. */
    private suspend fun transcribirAudios(
        id: Long,
        enElTelefono: Boolean,
        exigiaInternet: Boolean,
        alUsarLaNube: () -> Unit,
        suelto: Boolean = false,
    ): ResultadoProcesamiento? {
        val trabajo = Any()
        try {
            return transcribirAudios(id, trabajo, enElTelefono, exigiaInternet, alUsarLaNube, suelto)
        } finally {
            // Si Android lo cortó. La marca de un trabajo que lo reemplazó no se toca.
            transcribiendo.remove(id, trabajo)
        }
    }

    private suspend fun transcribirAudios(
        id: Long,
        trabajo: Any,
        enElTelefono: Boolean,
        exigiaInternet: Boolean,
        alUsarLaNube: () -> Unit,
        suelto: Boolean,
    ): ResultadoProcesamiento? {
        val validos = if (suelto) setOf(EstadoReunion.LISTA) else PROCESABLES
        var ultimaFalla: FalloDeServicio? = null
        while (true) {
            val mensaje = siguienteAudio(id, trabajo) ?: break
            if (!suelto && !empezar(id, EstadoReunion.TRANSCRIBIENDO)) return ResultadoProcesamiento.TERMINADO
            val fallo = try {
                intentar(id, PasoProcesamiento.TRANSCRIBIR) {
                    if (enElTelefono) transcribirEnElTelefono(id, mensaje) else transcribirEnLaNube(id, mensaje).also { alUsarLaNube() }
                }
            } finally {
                enCurso.update { it - id }
            }
            // La borraron, o volvió a Sin transcribir, mientras se transcribía: ahí se queda.
            val actual = repositorio.buscar(id)
            if (actual == null || actual.estado !in validos) return ResultadoProcesamiento.TERMINADO
            if (fallo == null) {
                // Un audio que se reintentó y salió bien deja el Resumen viejo: se ofrece rehacerlo, no se rehace solo.
                if (suelto && repositorio.mensajes(id).firstOrNull { it.numero == mensaje.numero }?.audio?.estado == EstadoDeAudio.TRANSCRITO) {
                    conAudioNuevo.update { it + id }
                }
                continue
            }
            // La nube lo rechazó por primera vez: se prueba otra vez, solo, cuando ya no queden otros.
            if (fallo.tipo == TipoFallo.RECHAZADO && rechazados.add(id to mensaje.numero)) continue
            // Una falla de este audio solo, ya sin reintentos, no frena a los demás.
            if (fallo.tipo in FALLAS_DE_UN_AUDIO && !decidirTrasFallo(fallo.tipo, actual.fallosSeguidos).reintentar) {
                guardarAudio(id, mensaje, EstadoDeAudio.FALLO)
                if (suelto) anotarFalla(id, mensaje, fallo)
                ultimaFalla = fallo
                continue
            }
            if (suelto) return trasFalloDeUnAudio(id, trabajo, fallo)
            return trasFallo(id, PasoProcesamiento.TRANSCRIBIR, fallo, exigiaInternet)
        }
        return if (suelto) null else siFallaronTodos(id, ultimaFalla)
    }

    /**
     * El próximo audio por transcribir, leído de nuevo cada vez: el usuario pudo pedir otro mientras tanto. Los que ya se rechazaron
     * una vez van al final. Vacío (null) si no queda ninguno: desde ahí, un audio nuevo necesita otro trabajo.
     */
    private suspend fun siguienteAudio(id: Long, trabajo: Any): Mensaje? = mutex.withLock {
        val pendientes = repositorio.mensajes(id).audiosPendientes()
        val siguiente = pendientes.firstOrNull { (id to it.numero) !in rechazados } ?: pendientes.firstOrNull()
        if (siguiente == null) transcribiendo.remove(id, trabajo) else transcribiendo[id] = trabajo
        siguiente
    }

    /**
     * Si ningún audio se pudo transcribir, no hay nada que resumir de ellos: se frena y se muestra el error.
     * Dice null si alguno salió bien (o no hay audios que contar) y se puede seguir con el Resumen.
     */
    private suspend fun siFallaronTodos(id: Long, ultimaFalla: FalloDeServicio?): ResultadoProcesamiento? {
        val intentados = repositorio.mensajes(id).mapNotNull { it.audio }.filter { it.estado in INTENTADOS }
        if (intentados.isEmpty() || intentados.any { it.estado != EstadoDeAudio.FALLO }) return null
        // Si un corte no dejó la causa, vale una falla de audio cualquiera: Reintentar los vuelve a probar a todos.
        val tipo = ultimaFalla?.tipo ?: TipoFallo.RECHAZADO
        actualizar(id) {
            copy(estado = EstadoReunion.CON_ERROR, error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, tipo, ultimaFalla?.detalle), fallosSeguidos = 0)
        }
        return ResultadoProcesamiento.TERMINADO
    }

    /**
     * El servicio falló (la clave, el Saldo, el permiso…) al reintentar un audio solo, con la Conversación Lista. Si quedan intentos,
     * espera. Si no, la Conversación sigue Lista, con su Resumen y sus Transcripciones, y guarda el error para mostrarlo:
     * los audios pedidos quedan pendientes hasta que el usuario lo arregle ([reintentar]).
     */
    private suspend fun trasFalloDeUnAudio(id: Long, trabajo: Any, fallo: FalloDeServicio): ResultadoProcesamiento {
        var resultado = ResultadoProcesamiento.TERMINADO
        actualizar(id) {
            // Este trabajo termina acá: un audio que se pida desde ahora necesita otro.
            transcribiendo.remove(id, trabajo)
            val decision = decidirTrasFallo(fallo.tipo, fallosSeguidos)
            if (decision.reintentar) {
                resultado = ResultadoProcesamiento.REINTENTAR_MAS_TARDE
                copy(fallosSeguidos = decision.fallosSeguidos)
            } else {
                copy(error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, fallo.tipo, fallo.detalle), fallosSeguidos = 0)
            }
        }
        return resultado
    }

    /** Por qué falló el último Reintentar de cada audio: la Conversación y el número de su mensaje. En memoria. */
    private val fallasAlReintentar = MutableStateFlow<Map<Pair<Long, Int>, ErrorProcesamiento>>(emptyMap())

    /** Por qué falló el último Reintentar de cada audio de la Conversación, por el número de su mensaje. */
    fun fallasAlReintentar(id: Long): Flow<Map<Int, ErrorProcesamiento>> =
        fallasAlReintentar.map { todas -> todas.filterKeys { it.first == id }.mapKeys { it.key.second } }.distinctUntilChanged()

    private fun anotarFalla(id: Long, mensaje: Mensaje, fallo: FalloDeServicio) {
        fallasAlReintentar.update { it + ((id to mensaje.numero) to ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, fallo.tipo, fallo.detalle)) }
    }

    /** El audio que falló vuelve a intentarse, con la forma de la Conversación y sin tocar los demás ni el Resumen. */
    suspend fun reintentarAudio(id: Long, numero: Int): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        if (conversacion.estado != EstadoReunion.LISTA || conversacion.forma == null) return
        val audio = repositorio.mensajes(id).firstOrNull { it.numero == numero }?.audio ?: return
        if (audio.estado != EstadoDeAudio.FALLO || audio.ruta == null) return
        fallasAlReintentar.update { it - (id to numero) }
        rechazados -= id to numero
        // Si ya hay un trabajo con los audios de esta Conversación, este espera su turno ahí. Otro pedido a la cola cortaría
        // el que está en curso, que se cobra igual, y se cobraría dos veces.
        val yaCorre = transcribiendo.containsKey(id)
        repositorio.guardarConAudios(
            conversacion.copy(error = null, fallosSeguidos = if (yaCorre) conversacion.fallosSeguidos else 0),
            mapOf(numero to audio.copy(estado = EstadoDeAudio.PENDIENTE)),
        )
        if (!yaCorre) cola.programar(id, deNuevo = true, necesitaInternet = !conversacion.enElTelefono)
    }

    /**
     * Para llamar al abrir la app, una vez. Lo que tenía permiso y no terminó vuelve a la cola: la app pudo cortarse entre
     * guardar y pedirlo. Son las que esperan o se procesaban, y las Listas con un audio que se pidió reintentar. No reemplaza un
     * trabajo que ya esté en la cola, así que las que esperan el Modelo siguen esperándolo. Las que muestran un error, o quedaron
     * Sin transcribir, no se tocan: siguen cuando lo pide el usuario.
     */
    suspend fun recuperarInterrumpidas(): Unit = mutex.withLock {
        for (conversacion in repositorio.observarTodas().first()) {
            if (conversacion.estado in PROCESABLES || conversacion.reintentaAudios()) {
                cola.programar(conversacion.id, necesitaInternet = necesitaInternet(conversacion.id))
            }
        }
    }

    /** Lista, con algún audio que se pidió reintentar y todavía no terminó. Con un error a la vista no cuenta: espera al usuario. */
    private suspend fun Conversacion.reintentaAudios(): Boolean =
        estado == EstadoReunion.LISTA && forma != null && error == null && repositorio.mensajes(id).audiosPendientes().isNotEmpty()

    /** Las Conversaciones a las que se les transcribió un audio después del Resumen: se les ofrece rehacerlo. En memoria. */
    private val conAudioNuevo = MutableStateFlow<Set<Long>>(emptySet())

    /** Si hay que ofrecer «Rehacer el Resumen» porque un audio se transcribió después de escribirlo. */
    fun ofrecerRehacer(id: Long): Flow<Boolean> = conAudioNuevo.map { id in it }.distinctUntilChanged()

    /** No gasta Saldo ni suma Costo, y nunca prueba con ElevenLabs. */
    private suspend fun transcribirEnElTelefono(id: Long, mensaje: Mensaje) {
        if (!almacenDelModelo.estaListo()) descargador.fallarSinElModelo()
        val inicio = reloj.marca()
        val segmentos = transcriptorEnElTelefono.transcribir(rutaDe(mensaje)) { avanzado(id, mensaje, it) }
        guardarTranscripcion(id, mensaje, segmentos, reloj.marca() - inicio)
    }

    /** Transcribe con ElevenLabs, sin separar Hablantes: un audio es una sola voz, la de su Autor. */
    private suspend fun transcribirEnLaNube(id: Long, mensaje: Mensaje) {
        val inicio = reloj.marca()
        val transcrita = try {
            transcriptor.transcribir(rutaDe(mensaje), conHablantes = false) { avanzado(id, mensaje, it * PARTE_DE_LA_SUBIDA) }
        } catch (e: FalloDeServicio) {
            if (e.tipo == TipoFallo.SIN_CREDITOS) consultaDeSaldo?.marcarSinSaldo(true)
            throw e
        }
        consultaDeSaldo?.marcarSinSaldo(false)
        // Si ElevenLabs no dice cuánto cobró, vale lo que dura el audio.
        val segundos = transcrita.segundosAudio ?: mensaje.audio?.duracion?.let { it.toMillis() / 1000.0 }
        guardarTranscripcion(id, mensaje, transcrita.segmentos, reloj.marca() - inicio, Costo(segundosAudio = segundos))
    }

    private fun rutaDe(mensaje: Mensaje): String =
        mensaje.audio?.ruta ?: throw FalloDeServicio(TipoFallo.SIN_GRABACION, "El mensaje no tiene su audio")

    private fun avanzado(id: Long, mensaje: Mensaje, fraccion: Float) {
        // De a 1 %: la pantalla no se dibuja de nuevo por cada pedacito.
        enCurso.update { it + (id to AudioEnCurso(mensaje.numero, (fraccion * 100).toInt() / 100f)) }
    }

    private suspend fun guardarTranscripcion(id: Long, mensaje: Mensaje, segmentos: List<Segmento>, tardo: Duration, costo: Costo? = null) {
        val texto = segmentos.joinToString(" ") { it.texto.trim() }.trim()
        guardarAudio(
            id, mensaje, if (texto.isEmpty()) EstadoDeAudio.SIN_VOZ else EstadoDeAudio.TRANSCRITO, texto.ifEmpty { null }, tardo, costo,
        )
    }

    /** Guarda cómo quedó un audio, junto con su Costo. Lo que ya se transcribió y se cobró no se pierde aunque Android corte el trabajo acá. */
    private suspend fun guardarAudio(
        id: Long,
        mensaje: Mensaje,
        estado: EstadoDeAudio,
        transcripcion: String? = null,
        tardo: Duration = Duration.ZERO,
        costo: Costo? = null,
    ) = withContext(NonCancellable) {
        mutex.withLock {
            val actual = repositorio.buscar(id) ?: return@withLock
            val audio = checkNotNull(mensaje.audio).copy(estado = estado, transcripcion = transcripcion)
            repositorio.guardarAudio(id, mensaje.numero, audio, costo?.let { sumado(id, it) })
            rechazados -= id to mensaje.numero
            // Cada audio empieza la cuenta de intentos de nuevo. El tiempo suma el de todos, también después de un corte.
            repositorio.guardar(actual.copy(fallosSeguidos = 0, tiempoTranscribir = (actual.tiempoTranscribir ?: Duration.ZERO) + tardo))
        }
    }

    private suspend fun resumir(id: Long, exigiaInternet: Boolean): ResultadoProcesamiento {
        val conversacion = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
        val mensajes = repositorio.mensajes(id)
        val pedido = pedidoDeResumen(conversacion.autores, mensajes)
        if (!pedido.hayTexto) {
            actualizar(id) { copy(estado = estadoAlTerminar(this, mensajes), error = null, fallosSeguidos = 0) }
            return ResultadoProcesamiento.TERMINADO
        }
        if (!empezar(id, EstadoReunion.RESUMIENDO)) return ResultadoProcesamiento.TERMINADO
        val inicio = reloj.marca()
        val fallo = intentar(id, PasoProcesamiento.RESUMIR) {
            val resumida = try {
                resumidor.resumirConversacion(pedido.mensajes, pedido.dias)
            } catch (e: FalloDeServicio) {
                if (e.tipo == TipoFallo.SIN_CREDITOS) marcaDeAnthropic.marcar(true)
                throw e
            }
            marcaDeAnthropic.marcar(false)
            // El título de Claude se ignora y una Mención a un mensaje que no existe queda sin Mención.
            val resumen = resumida.resumen.copy(titulo = "").conMencionesAMensajes(mensajes.map { it.numero }.toSet())
            val tardo = reloj.marca() - inicio
            mutex.withLock {
                // Si la borraron mientras se resumía, no queda un Resumen suelto.
                val actual = repositorio.buscar(id) ?: return@withLock
                sumarCosto(
                    id,
                    Costo(
                        tokensEntrada = resumida.tokensEntrada,
                        tokensSalida = resumida.tokensSalida,
                        tokensEntradaUltimoResumen = resumida.tokensEntrada,
                        tokensSalidaUltimoResumen = resumida.tokensSalida,
                    ),
                )
                repositorio.guardarResumen(id, resumen)
                conAudioNuevo.update { it - id }
                // Con el Resumen guardado ya está lista: si se corta acá, no se vuelve a pedir.
                repositorio.guardar(actual.copy(estado = estadoAlTerminar(actual, mensajes), error = null, fallosSeguidos = 0, tiempoResumir = tardo))
            }
        } ?: return ResultadoProcesamiento.TERMINADO
        return trasFallo(id, PasoProcesamiento.RESUMIR, fallo, exigiaInternet)
    }

    /**
     * Cómo queda la Conversación al terminar de resumir. Si el usuario no pidió transcribir (sin forma) y quedan audios sin transcribir,
     * el Resumen es de solo textos y la Conversación sigue Sin transcribir: así puede pedir «Transcribir los audios» después.
     */
    private fun estadoAlTerminar(conversacion: Conversacion, mensajes: List<Mensaje>): EstadoReunion =
        if (conversacion.forma == null && mensajes.audiosPendientes().isNotEmpty()) EstadoReunion.SIN_TRANSCRIBIR else EstadoReunion.LISTA

    /** Hace un paso. Da por qué falló, o null si salió bien. */
    private suspend fun intentar(id: Long, paso: PasoProcesamiento, hacer: suspend () -> Unit): FalloDeServicio? = try {
        hacer()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: FalloDeServicio) {
        // Un intento fallido que el servicio igual cobró suma al Costo.
        e.costo?.let { costo -> withContext(NonCancellable) { mutex.withLock { sumarCosto(id, costo) } } }
        e
    } catch (e: Exception) {
        // Un error que el adaptador no esperaba: se trata como un fallo pasajero del servicio.
        FalloDeServicio(TipoFallo.SERVIDOR, "Error inesperado en $paso", e)
    }

    /** Pasa a [estado] si todavía se puede procesar: pudo borrarse o volver a Sin transcribir. Dice si pasó. */
    private suspend fun empezar(id: Long, estado: EstadoReunion): Boolean {
        var paso = false
        actualizar(id) {
            paso = this.estado in PROCESABLES
            if (paso) copy(estado = estado, error = null) else this
        }
        return paso
    }

    /**
     * Si falta la conexión y la cola no la exigía (se transcribió en el teléfono), vuelve a la cola exigiéndola:
     * así el Resumen arranca apenas vuelve la red.
     */
    private suspend fun trasFallo(id: Long, paso: PasoProcesamiento, fallo: FalloDeServicio, exigiaInternet: Boolean): ResultadoProcesamiento {
        var resultado = ResultadoProcesamiento.TERMINADO
        actualizar(id) {
            val decision = decidirTrasFallo(fallo.tipo, fallosSeguidos)
            if (decision.reintentar) {
                resultado = ResultadoProcesamiento.REINTENTAR_MAS_TARDE
                copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, fallosSeguidos = decision.fallosSeguidos)
            } else {
                copy(estado = EstadoReunion.CON_ERROR, error = ErrorProcesamiento(paso, fallo.tipo, fallo.detalle), fallosSeguidos = 0)
            }
        }
        if (resultado == ResultadoProcesamiento.REINTENTAR_MAS_TARDE && fallo.tipo == TipoFallo.SIN_CONEXION && !exigiaInternet) {
            // Reemplaza este mismo trabajo: va último, con la Conversación ya guardada.
            cola.programar(id, deNuevo = true, necesitaInternet = true)
            return ResultadoProcesamiento.TERMINADO
        }
        return resultado
    }

    /** Si lo que falta necesita internet. Solo transcribir en el teléfono corre sin conexión; el Resumen siempre la necesita. */
    suspend fun necesitaInternet(id: Long): Boolean =
        repositorio.buscar(id)?.enElTelefono != true || repositorio.mensajes(id).audiosPendientes().isEmpty()

    /**
     * «Resumir solo los textos»: una Conversación Sin transcribir, o parada porque no se pudo transcribir ningún audio, se manda a
     * resumir sin tocar los audios. Al terminar queda Sin transcribir. No hace nada si no se puede ([sePuedeResumirSoloLosTextos]).
     */
    suspend fun resumirSoloLosTextos(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        val mensajes = repositorio.mensajes(id)
        if (!conversacion.sePuedeResumirSoloLosTextos(mensajes)) return
        repositorio.dejarParaResumirSoloLosTextos(conversacion, mensajes)
        cola.programar(id, deNuevo = true, necesitaInternet = true)
    }

    /**
     * «Transcribir los audios» en una Conversación Sin transcribir, con o sin Resumen de solo textos: transcribe lo que falta y escribe un Resumen.
     * Dice si lo pidió. No hace nada si no está Sin transcribir o no queda ningún audio por transcribir.
     */
    suspend fun transcribirLosAudios(id: Long, forma: FormaDeTranscripcion): Boolean = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return false
        if (conversacion.estado != EstadoReunion.SIN_TRANSCRIBIR) return false
        if (repositorio.mensajes(id).audiosPendientes().isEmpty()) return false
        val pedida = conversacion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, forma = forma, error = null, fallosSeguidos = 0)
        repositorio.guardar(pedida)
        if (pedida.enElTelefono && !almacenDelModelo.estaListo()) descargador.pedir()
        cola.programar(id, deNuevo = true, necesitaInternet = !pedida.enElTelefono)
        true
    }

    /** El botón Reintentar: borra el error y sigue por lo que faltaba. Si falló un audio suelto, sigue solo con los que se pidieron. */
    suspend fun reintentar(id: Long): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        if (conversacion.estado != EstadoReunion.CON_ERROR && !conversacion.falloUnReintento) return
        // Una descarga fallida se descarta, para que el reintento la pida de nuevo.
        if (conversacion.error?.tipo == TipoFallo.FALLO_LA_DESCARGA && descargador.estado.value is EstadoDeLaDescarga.Fallida) descargador.cancelar()
        // Si no se pudo ningún audio, el error es de los audios: se vuelven a probar todos. Los que sí salieron no se tocan.
        val audios = if (conversacion.fallaronTodosLosAudios) repositorio.mensajes(id).fallidosOtraVezPendientes() else emptyMap()
        val estado = if (conversacion.falloUnReintento) EstadoReunion.LISTA else EstadoReunion.ESPERANDO_PROCESAMIENTO
        rechazados.removeIf { it.first == id }
        repositorio.guardarConAudios(conversacion.copy(estado = estado, error = null, fallosSeguidos = 0), audios)
        cola.programar(id, deNuevo = true, necesitaInternet = necesitaInternet(id))
    }

    /** Al volver de Ajustes: si falló por falta de clave y esa clave ya está, vuelve a procesar. */
    suspend fun reintentarSiFaltabaLaClave(id: Long, configuracion: Configuracion) {
        val error = repositorio.buscar(id)?.error ?: return
        if (error.tipo == TipoFallo.FALTA_CLAVE && configuracion.hayClavePara(error.paso)) reintentar(id)
    }

    /** Las Conversaciones que necesitan el Modelo: en el teléfono, esperándolo o transcribiéndose, con audios que todavía faltan. */
    suspend fun queUsanElModelo(): List<Conversacion> = mutex.withLock { pendientesDelModelo() }

    private suspend fun pendientesDelModelo(): List<Conversacion> = repositorio.observarTodas().first().filter {
        it.enElTelefono &&
            (it.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO || it.estado == EstadoReunion.TRANSCRIBIENDO) &&
            repositorio.mensajes(it.id).audiosPendientes().isNotEmpty()
    }

    private suspend fun reintentosEnElTelefono(): List<Conversacion> =
        repositorio.observarTodas().first().filter { it.enElTelefono && it.reintentaAudios() }

    /**
     * El usuario borra el Modelo: las Conversaciones que lo esperaban o lo usaban vuelven a Sin transcribir, sin forma elegida.
     * Lo ya transcrito se queda. Ajustes avisa antes con [queUsanElModelo]. Devuelve cuántas volvieron.
     */
    suspend fun devolverLasDelModelo(): Int = mutex.withLock {
        val devueltas = pendientesDelModelo()
        devueltas.forEach {
            cola.cancelar(it.id)
            repositorio.guardar(it.copy(estado = EstadoReunion.SIN_TRANSCRIBIR, forma = null, error = null, fallosSeguidos = 0))
        }
        // Un audio suelto que lo esperaba se deja de reintentar: si no, la app volvería a bajar el Modelo que el usuario borró.
        reintentosEnElTelefono().forEach {
            cola.cancelar(it.id)
            repositorio.guardarConAudios(it.copy(fallosSeguidos = 0), repositorio.mensajes(it.id).pendientesComoFallidos())
        }
        devueltas.size
    }

    /**
     * La descarga del Modelo cambió. Al terminar, las Conversaciones que lo esperaban vuelven a la cola ya, sin esperar el
     * reintento con demora. Si falló, todas muestran el error con su causa. La descarga fallida se queda como está.
     */
    suspend fun alCambiarLaDescarga(estado: EstadoDeLaDescarga) {
        if (estado is EstadoDeLaDescarga.EnCurso) return
        mutex.withLock {
            // Los audios sueltos que lo esperaban, igual: siguen, o muestran el error sin que la Conversación deje de estar Lista.
            for (conversacion in reintentosEnElTelefono().filterNot { transcribiendo.containsKey(it.id) }) {
                if (estado is EstadoDeLaDescarga.Fallida) {
                    cola.cancelar(conversacion.id)
                    val error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.FALLO_LA_DESCARGA, estado.mensaje)
                    repositorio.guardar(conversacion.copy(error = error, fallosSeguidos = 0))
                } else if (almacenDelModelo.estaListo()) {
                    cola.programar(conversacion.id, deNuevo = true, necesitaInternet = false)
                }
            }
            for (conversacion in pendientesDelModelo().filter { it.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO }) {
                if (estado is EstadoDeLaDescarga.Fallida) {
                    cola.cancelar(conversacion.id)
                    repositorio.guardar(
                        conversacion.copy(
                            estado = EstadoReunion.CON_ERROR,
                            error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.FALLO_LA_DESCARGA, estado.mensaje),
                            fallosSeguidos = 0,
                        ),
                    )
                } else if (almacenDelModelo.estaListo()) {
                    cola.programar(conversacion.id, deNuevo = true, necesitaInternet = necesitaInternet(conversacion.id))
                }
            }
        }
    }

    /** Si la Conversación espera que se baje el Modelo, cuánto lleva la descarga. Vacío (null) si no la espera. */
    fun descargaQueEspera(id: Long): Flow<EstadoDelModelo.Descargando?> =
        combine(repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } }, descargador.estado) { conversacion, descarga ->
            val espera = conversacion != null && conversacion.enElTelefono &&
                conversacion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO && !almacenDelModelo.estaListo()
            if (espera && descarga is EstadoDeLaDescarga.EnCurso) EstadoDelModelo.Descargando(descarga.fraccion, descarga.esperandoWifi) else null
        }.distinctUntilChanged()

    /** Marca o desmarca una Tarea del Resumen: [esperada] es la que vio el usuario. No hace nada si ya no existe. */
    suspend fun marcarTarea(id: Long, indice: Int, hecha: Boolean, esperada: Tarea): Unit = mutex.withLock {
        val resumen = repositorio.resumen(id) ?: return
        if (indice !in resumen.tareas.indices) return
        // Si en ese lugar ahora hay otra Tarea (se rehízo el Resumen), no se marca una que el usuario no eligió.
        if (resumen.tareas[indice].copy(hecha = false) != esperada.copy(hecha = false)) return
        repositorio.guardarResumen(
            id,
            resumen.copy(tareas = resumen.tareas.mapIndexed { i, tarea: Tarea -> if (i == indice) tarea.copy(hecha = hecha) else tarea }),
        )
    }

    /** Cambia el título. En blanco, o igual al nombre del chat, no queda título puesto: vale el nombre del chat. */
    suspend fun cambiarTitulo(id: Long, titulo: String) {
        actualizar(id) { copy(tituloPuesto = titulo.trim().takeIf { it.isNotEmpty() && it != nombreDelChat }) }
    }

    /** Cambia una Conversación solo si todavía existe (pudo borrarse mientras se procesaba). */
    private suspend fun actualizar(id: Long, cambio: Conversacion.() -> Conversacion): Unit = mutex.withLock {
        val conversacion = repositorio.buscar(id) ?: return
        repositorio.guardar(conversacion.cambio())
    }

    /** Suma [costo] al de la Conversación, si todavía existe. Hay que llamarla con [mutex] tomado. */
    private suspend fun sumarCosto(id: Long, costo: Costo) {
        if (repositorio.buscar(id) == null) return
        repositorio.guardarCosto(id, sumado(id, costo))
    }

    private suspend fun sumado(id: Long, costo: Costo): Costo = repositorio.costo(id)?.plus(costo) ?: costo

    private companion object {
        val EN_MARCHA = setOf(EstadoReunion.TRANSCRIBIENDO, EstadoReunion.RESUMIENDO)

        /** Estados desde los que se puede procesar. Transcribiendo o Resumiendo: la app se cerró a mitad. */
        val PROCESABLES = EN_MARCHA + EstadoReunion.ESPERANDO_PROCESAMIENTO

        /** Los audios que ya se probaron: los que llegaron y no esperan. */
        val INTENTADOS = setOf(EstadoDeAudio.TRANSCRITO, EstadoDeAudio.SIN_VOZ, EstadoDeAudio.FALLO)

        /** Subir el audio a ElevenLabs es la primera parte del avance; la respuesta completa el resto. */
        const val PARTE_DE_LA_SUBIDA = 0.5f
    }
}
