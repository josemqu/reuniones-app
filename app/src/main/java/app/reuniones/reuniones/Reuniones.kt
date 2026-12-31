package app.reuniones.reuniones

import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * El núcleo de la app. No sabe de Android ni de HTTP.
 * Graba Reuniones con un [Grabador], las guarda en un [RepositorioReuniones]
 * y las procesa (Transcripción y Resumen) en segundo plano con una [ColaDeProcesamiento].
 */
class Reuniones(
    private val repositorio: RepositorioReuniones,
    private val grabador: Grabador,
    private val reloj: Reloj,
    private val transcriptor: Transcriptor,
    private val resumidor: Resumidor,
    private val cola: ColaDeProcesamiento,
    sinSaldo: AlmacenDeSinSaldo = AlmacenDeSinSaldoEnMemoria(),
    private val consultaDeSaldo: ConsultaDeSaldo? = null,
    private val esperaAntesDeLeerElSaldo: Duration = ESPERA_ANTES_DE_LEER_EL_SALDO,
    /** Transcribe Reuniones pedidas «En el teléfono». Sin modelo, la app usa uno que dice que falta. */
    private val transcriptorEnElTelefono: TranscriptorEnElTelefono = SinTranscriptorEnElTelefono,
    /** Dónde están los archivos del modelo de [transcriptorEnElTelefono]. */
    private val almacenDelModelo: AlmacenDelModelo = SinModelo,
    /** Con qué forma se transcribió la última vez, para marcarla la próxima. */
    private val almacenDeForma: AlmacenDeFormaDeTranscripcion = AlmacenDeFormaEnMemoria(),
    /** Baja el modelo de [almacenDelModelo] cuando falta. */
    private val descargador: DescargadorDelModelo = SinDescargador,
    /** La marca «Sin Saldo» de Anthropic. Se comparte con las Conversaciones; si no se pasa, usa [sinSaldo]. */
    private val marcaDeAnthropic: SinSaldoDeAnthropic = SinSaldoDeAnthropic(sinSaldo),
    /** Los nombres que el usuario puso a los Autores de las Conversaciones: se ofrecen al nombrar un Hablante. */
    private val nombresDeConversaciones: Flow<List<String>> = flowOf(emptyList()),
) {

    /**
     * El Saldo de ElevenLabs de la última lectura guardada, mientras sea bajo; si no, null.
     * Alimenta el aviso de la Lista. Usa la lectura guardada, así que se ve sin conexión. Nunca bloquea nada.
     */
    fun saldoBajo(): Flow<Saldo?> =
        consultaDeSaldo?.lectura?.map { lectura -> lectura?.saldo?.takeIf { it.esBajo } } ?: flowOf(null)

    /** Si Anthropic rechazó el último Resumen por falta de crédito. Se borra cuando un Resumen sale bien. */
    private val anthropicMarcado: StateFlow<Boolean> get() = marcaDeAnthropic.marcada

    fun anthropicSinSaldo(): Boolean = anthropicMarcado.value

    /**
     * Las líneas de aviso de arriba de la Lista, ElevenLabs primero. «Sin Saldo en ElevenLabs» reemplaza a «Saldo bajo».
     * Cada línea se va sola cuando el servicio acepta un pedido o una lectura nueva muestra Saldo.
     */
    fun avisosDeSaldo(): Flow<List<AvisoDeSaldo>> = combine(
        saldoBajo(),
        consultaDeSaldo?.sinSaldoElevenLabs ?: flowOf(false),
        anthropicMarcado,
    ) { bajo, sinElevenLabs, sinAnthropic ->
        listOfNotNull(
            if (sinElevenLabs) AvisoDeSaldo.SinSaldoElevenLabs else bajo?.let { AvisoDeSaldo.SaldoBajoElevenLabs(it) },
            if (sinAnthropic) AvisoDeSaldo.SinSaldoAnthropic else null,
        )
    }

    private fun marcarAnthropic(marcada: Boolean) = marcaDeAnthropic.marcar(marcada)

    /** Las Reuniones, de la más nueva a la más vieja. */
    fun lista(): Flow<List<Reunion>> =
        repositorio.observarTodas().map { todas -> todas.sortedByDescending { it.inicio } }

    /** Una Reunión por su id. Vacío si no existe (por ejemplo, si se descartó). */
    fun reunion(id: Long): Flow<Reunion?> =
        repositorio.observarTodas().map { todas -> todas.firstOrNull { it.id == id } }

    /** Empieza una Reunión nueva y su Grabación. */
    suspend fun iniciar(): Reunion = mutex.withLock {
        enCurso.value?.let { return it }
        val nueva = Reunion(
            id = 0,
            titulo = null,
            inicio = reloj.ahora(),
            duracion = Duration.ZERO,
            estado = EstadoReunion.GRABANDO,
        )
        val reunion = nueva.copy(id = repositorio.guardar(nueva))
        try {
            grabador.iniciar(reunion.id)
        } catch (e: Exception) {
            repositorio.borrar(reunion.id)
            throw e
        }
        acumulado = Duration.ZERO
        marcaTramo = reloj.marca()
        _enCurso.value = reunion
        reunion
    }

    /** Termina la Grabación en curso. La Reunión queda Sin transcribir y se pregunta si transcribirla. */
    suspend fun terminar(): Unit = mutex.withLock {
        val actual = enCurso.value ?: return
        val duracion = tiempoGrabado()
        val ruta = try {
            grabador.terminar()
        } catch (e: Exception) {
            // El micrófono no se cerró bien: se rescata lo que quedó en disco, como tras un cierre de golpe.
            _enCurso.value = null
            _pausadaPorLlamada.value = false
            rescatar(actual)
            return
        }
        _enCurso.value = null
        _pausadaPorLlamada.value = false
        val terminada = actual.copy(
            duracion = duracion,
            estado = EstadoReunion.SIN_TRANSCRIBIR,
            rutaGrabacion = ruta,
        )
        repositorio.guardar(terminada)
        preguntar(terminada)
    }

    /** Pausa la Grabación en curso. El tiempo en pausa no cuenta en la duración. */
    suspend fun pausar(): Unit = mutex.withLock { pausarSinBloquear() }

    /** Sigue la Grabación en pausa, en el mismo audio. */
    suspend fun reanudar(): Unit = mutex.withLock { reanudarSinBloquear() }

    /**
     * Entró o salió una llamada: pausa la Grabación y recuerda que fue por la llamada.
     * Si ya estaba en pausa, no hace nada: al cortar, sigue en pausa.
     */
    suspend fun pausarPorLlamada(): Unit = mutex.withLock {
        if (enCurso.value?.estado != EstadoReunion.GRABANDO) return
        pausarSinBloquear()
        _pausadaPorLlamada.value = true
    }

    /** Se cortó la llamada: sigue la Grabación solo si se pausó por ella. */
    suspend fun reanudarTrasLlamada(): Unit = mutex.withLock {
        if (!_pausadaPorLlamada.value) return
        reanudarSinBloquear()
    }

    private val _pausadaPorLlamada = MutableStateFlow(false)

    /** La Grabación en curso está en pausa por una llamada y sigue sola al cortar. */
    val pausadaPorLlamada: StateFlow<Boolean> = _pausadaPorLlamada.asStateFlow()

    private suspend fun pausarSinBloquear() {
        val actual = enCurso.value ?: return
        if (actual.estado != EstadoReunion.GRABANDO) return
        grabador.pausar()
        acumulado = tiempoGrabado()
        marcaTramo = null
        val pausada = actual.copy(estado = EstadoReunion.PAUSADA, duracion = acumulado)
        repositorio.guardar(pausada)
        _enCurso.value = pausada
    }

    private suspend fun reanudarSinBloquear() {
        _pausadaPorLlamada.value = false
        val actual = enCurso.value ?: return
        if (actual.estado != EstadoReunion.PAUSADA) return
        grabador.reanudar()
        marcaTramo = reloj.marca()
        val grabando = actual.copy(estado = EstadoReunion.GRABANDO)
        repositorio.guardar(grabando)
        _enCurso.value = grabando
    }

    /** Borra una Grabación corta que el usuario no quiere. Cierra la pregunta. */
    suspend fun descartar(id: Long) = borrar(id)

    /** Borra la Reunión entera: sus datos y todos sus archivos. La que se está grabando no se borra. */
    suspend fun borrar(id: Long) = mutex.withLock {
        if (_enCurso.value?.id == id) return@withLock
        cola.cancelar(id)
        grabador.borrarArchivos(id)
        repositorio.borrar(id)
        olvidarPregunta(id)
    }

    /**
     * Borra solo el audio para ahorrar espacio. La Transcripción y el Resumen quedan.
     * No hace nada mientras falte transcribir: sin el audio no se podría.
     */
    suspend fun borrarGrabacion(id: Long): Unit = mutex.withLock {
        val reunion = repositorio.buscar(id) ?: return
        val ruta = reunion.rutaGrabacion ?: return
        if (repositorio.transcripcion(id) == null) return
        grabador.borrar(ruta)
        repositorio.guardar(reunion.copy(rutaGrabacion = null))
    }

    /**
     * Crea una Reunión con un audio que ya estaba en el teléfono. Queda Sin transcribir y se pregunta si transcribirla.
     * El título es el nombre del archivo sin la extensión; la fecha, la del archivo (o la de ahora).
     * @throws java.io.IOException si el audio no se puede leer o copiar. Entonces no queda nada.
     */
    suspend fun cargar(audio: AudioACargar): Reunion {
        val nueva = Reunion(
            id = 0,
            titulo = audio.nombre.substringBeforeLast('.').trim().ifEmpty { null },
            inicio = audio.fecha ?: reloj.ahora(),
            duracion = Duration.ZERO,
            estado = EstadoReunion.SIN_TRANSCRIBIR,
            cargada = true,
        )
        val bytes = audio.bytes
        if (bytes != null && bytes > LIMITE_AUDIO_BYTES) {
            // No se copia: no se podría transcribir, y ocuparía lugar en el teléfono.
            val error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.AUDIO_MUY_GRANDE)
            val conError = nueva.copy(estado = EstadoReunion.CON_ERROR, error = error)
            return mutex.withLock { conError.copy(id = repositorio.guardar(conError)) }
        }
        val id = mutex.withLock { repositorio.guardar(nueva) }
        val grabacion = try {
            grabador.cargar(id, audio)
        } catch (e: Exception) {
            withContext(NonCancellable) { borrar(id) }
            throw e
        }
        val reunion = nueva.copy(id = id, rutaGrabacion = grabacion.ruta, duracion = grabacion.duracion)
        mutex.withLock { repositorio.guardar(reunion) }
        preguntar(reunion)
        return reunion
    }

    /**
     * El usuario pide transcribir una Reunión Sin transcribir: va a la cola. Es el único camino
     * por el que una Reunión nueva se manda a un servicio. En cualquier otro estado no hace nada.
     * La [forma] la elige siempre el usuario: no tiene valor por defecto, porque la app nunca elige una sola.
     */
    suspend fun transcribir(id: Long, forma: FormaDeTranscripcion): Unit = mutex.withLock {
        olvidarPregunta(id)
        val reunion = repositorio.buscar(id) ?: return
        if (reunion.estado != EstadoReunion.SIN_TRANSCRIBIR) return
        val pedida = reunion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, forma = forma)
        repositorio.guardar(pedida)
        almacenDeForma.guardar(forma)
        if (pedida.enElTelefono && !almacenDelModelo.estaListo()) descargador.pedir()
        cola.programar(id, necesitaInternet = necesitaInternet(pedida))
    }

    /** Lo que Ajustes muestra del modelo: falta, se está bajando o está listo. Cambia con la descarga y al borrarlo. */
    fun estadoDelModelo(): Flow<EstadoDelModelo> = combine(descargador.estado, cambiosDelModelo) { descarga, _ ->
        when {
            descarga is EstadoDeLaDescarga.EnCurso -> EstadoDelModelo.Descargando(descarga.fraccion, descarga.esperandoWifi)
            almacenDelModelo.estaListo() -> EstadoDelModelo.Listo(almacenDelModelo.pesoEnBytes())
            else -> EstadoDelModelo.Falta(almacenDelModelo.pesoEnBytes(), (descarga as? EstadoDeLaDescarga.Fallida)?.mensaje)
        }
    }.distinctUntilChanged()

    /** El usuario pide bajar el modelo desde Ajustes. No hace nada si ya está o ya se está bajando. */
    fun descargarModelo() {
        if (!almacenDelModelo.estaListo() && descargador.estado.value !is EstadoDeLaDescarga.EnCurso) descargador.pedir()
    }

    /**
     * Si la Reunión espera que se baje el modelo, cuánto lleva la descarga. Null si no espera el modelo
     * (otra forma, otro paso, o la descarga no corre). Con él la pantalla muestra «Descargando el modelo».
     */
    fun descargaQueEspera(id: Long): Flow<EstadoDelModelo.Descargando?> =
        combine(reunion(id), estadoDelModelo()) { reunion, modelo ->
            val espera = reunion != null && reunion.enElTelefono &&
                reunion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO
            if (espera) modelo as? EstadoDelModelo.Descargando else null
        }.distinctUntilChanged()

    /**
     * La descarga cambió. Al terminar (el modelo quedó listo), las Reuniones que esperaban el modelo vuelven a la cola
     * ya, sin esperar el reintento con demora de la cola. Si la descarga falló, todas muestran el error con su causa.
     * La descarga fallida se queda como está: Ajustes muestra la causa hasta que alguien reintente o pida bajarlo de nuevo.
     */
    suspend fun alCambiarLaDescarga(estado: EstadoDeLaDescarga) {
        if (estado is EstadoDeLaDescarga.EnCurso) return
        cambiosDelModelo.update { it + 1 }
        mutex.withLock {
            for (reunion in esperandoElModelo()) {
                if (estado is EstadoDeLaDescarga.Fallida) {
                    cola.cancelar(reunion.id)
                    repositorio.guardar(
                        reunion.copy(
                            estado = EstadoReunion.CON_ERROR,
                            error = ErrorProcesamiento(PasoProcesamiento.TRANSCRIBIR, TipoFallo.FALLO_LA_DESCARGA, estado.mensaje),
                            fallosSeguidos = 0,
                        ),
                    )
                } else {
                    cola.programar(reunion.id, deNuevo = true, necesitaInternet = necesitaInternet(reunion))
                }
            }
        }
    }

    /** Sigue la descarga mientras la app vive: lo lanza la app una sola vez, en su ámbito. */
    suspend fun vigilarLaDescarga() {
        descargador.estado.collect { alCambiarLaDescarga(it) }
    }

    /**
     * Si el trabajo de procesar la Reunión puede seguir cuando Android no deja ponerlo en primer plano.
     * Transcribir en el teléfono no: sin servicio en primer plano el trabajo tiene 10 minutos de tope, y una Reunión larga
     * se cortaría y volvería a empezar sin terminar nunca. Los otros pasos (subir a ElevenLabs, resumir) son cortos.
     */
    suspend fun sePuedeProcesarSinPrimerPlano(id: Long): Boolean {
        val reunion = repositorio.buscar(id) ?: return true
        return !(reunion.enElTelefono && repositorio.transcripcion(id) == null)
    }

    /** Las Reuniones que necesitan el modelo y todavía no tienen Transcripción: esperándolo o transcribiéndose con él. */
    suspend fun reunionesQueUsanElModelo(): List<Reunion> = mutex.withLock { pendientesDelModelo() }

    private suspend fun pendientesDelModelo(): List<Reunion> = repositorio.observarTodas().first().filter {
        it.enElTelefono &&
            (it.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO || it.estado == EstadoReunion.TRANSCRIBIENDO) &&
            repositorio.transcripcion(it.id) == null
    }

    private suspend fun esperandoElModelo(): List<Reunion> =
        pendientesDelModelo().filter { it.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO }

    /**
     * El usuario borra el modelo. Las Reuniones que lo esperaban o lo usaban vuelven a Sin transcribir
     * (Ajustes avisa antes con [reunionesQueUsanElModelo]). La app nunca llama a esto sola.
     */
    suspend fun borrarModelo() {
        mutex.withLock {
            pendientesDelModelo().forEach {
                cola.cancelar(it.id)
                repositorio.guardar(it.copy(estado = EstadoReunion.SIN_TRANSCRIBIR, forma = null, error = null, fallosSeguidos = 0))
            }
            descargador.cancelar()
            almacenDelModelo.borrar()
        }
        cambiosDelModelo.update { it + 1 }
    }

    private val cambiosDelModelo = MutableStateFlow(0)

    /**
     * El usuario toca «Transcribir» en una Reunión Sin transcribir: se abre la misma pregunta que al terminar de grabar.
     * No hace nada si la Reunión ya no está Sin transcribir.
     */
    suspend fun preguntarSiTranscribir(id: Long): Unit = mutex.withLock {
        val reunion = repositorio.buscar(id) ?: return
        if (reunion.estado != EstadoReunion.SIN_TRANSCRIBIR) return
        preguntar(reunion)
    }

    /** «Ahora no»: cierra la pregunta. La Reunión queda Sin transcribir, con su Grabación. */
    fun dejarSinTranscribir(id: Long) = olvidarPregunta(id)

    /** Cambia el título de la Reunión. Un título en blanco la deja sin título. */
    suspend fun cambiarTitulo(id: Long, titulo: String) {
        actualizar(id) { copy(titulo = titulo.trim().ifEmpty { null }) }
    }

    /**
     * Le pone nombre a un Hablante de la Reunión. Un nombre en blanco lo vuelve a "Hablante N".
     * La Transcripción y el Resumen guardados no cambian: los nombres se aplican al mostrar.
     *
     * Si otro Hablante de la Reunión ya tiene ese nombre (sin contar mayúsculas ni espacios), los dos pasan a ser
     * la misma persona y se escribe igual que el que ya estaba. Con [todasSusVoces], el nombre cambia también en
     * los demás Hablantes de la misma persona ([vocesDe]); si no, solo en [hablante].
     */
    suspend fun nombrarHablante(id: Long, hablante: Int, nombre: String, todasSusVoces: Boolean = false): Unit = mutex.withLock {
        if (repositorio.buscar(id) == null) return
        val nombres = repositorio.observarNombresHablantes(id).first()
        val voces = if (todasSusVoces) vocesDe(hablante, nombres) else listOf(hablante)
        val limpio = nombre.trim().ifEmpty { null }
        val escrito = limpio?.let { n ->
            nombres.entries.firstOrNull { it.key !in voces && claveDeNombre(it.value) == claveDeNombre(n) }?.value ?: n
        }
        voces.forEach { repositorio.guardarNombreHablante(id, it, escrito) }
    }

    /**
     * Los nombres para elegir al nombrar un Hablante de la Reunión [id]: primero los de esa Reunión,
     * después los de las demás, de la más nueva a la más vieja. Sin repetir.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun nombresParaElegir(id: Long): Flow<List<String>> = lista().flatMapLatest { todas ->
        val orden = listOf(id) + todas.map { it.id }.filter { it != id }
        combine(combine(orden.map { repositorio.observarNombresHablantes(it) }) { porReunion -> nombresParaElegir(porReunion.toList()) }, nombresDeConversaciones) { deReuniones, deConversaciones ->
            (deReuniones + deConversaciones).distinctBy(::claveDeNombre)
        }
    }

    /** Todos los nombres que el usuario puso a Hablantes, de la Reunión más nueva a la más vieja, sin repetir. Se ofrecen en las Conversaciones. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun nombresUsados(): Flow<List<String>> = lista().flatMapLatest { todas ->
        if (todas.isEmpty()) flowOf(emptyList()) else combine(todas.map { repositorio.observarNombresHablantes(it.id) }) { porReunion -> nombresParaElegir(porReunion.toList()) }
    }

    /** Los nombres de los Hablantes de una Reunión, por número de Hablante. Los que no tienen nombre no están. */
    fun nombresHablantes(id: Long): Flow<Map<Int, String>> = repositorio.observarNombresHablantes(id)

    /** La Transcripción de una Reunión. Vacío (null) mientras no se transcribió. */
    fun transcripcion(id: Long): Flow<List<Segmento>?> = repositorio.observarTranscripcion(id)

    /** El Resumen de una Reunión. Vacío (null) mientras no se resumió, o si no se detectó voz. */
    fun resumen(id: Long): Flow<Resumen?> = repositorio.observarResumen(id)

    /** Las estadísticas de una Reunión. Se actualizan mientras se procesa. Sin datos en las Reuniones viejas. */
    fun estadisticas(id: Long): Flow<Estadisticas> =
        combine(
            repositorio.observarCosto(id),
            repositorio.observarTranscripcion(id),
            repositorio.observarNombresHablantes(id),
            reunion(id),
        ) { costo, transcripcion, nombres, reunion ->
            val duracionEnElTelefono = reunion?.takeIf { it.enElTelefono && transcripcion != null }?.duracion
            Estadisticas.de(costo, transcripcion, nombres, duracionEnElTelefono)
        }

    /** Lo que se gastó en cada servicio sumando todas las Reuniones. Se actualiza solo. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun estadisticasGlobales(): Flow<EstadisticasGlobales> = lista().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(EstadisticasGlobales())
        combine(todas.map { reunion -> repositorio.observarCosto(reunion.id).map { reunion to it } }) {
            EstadisticasGlobales.de(it.toList())
        }
    }

    /**
     * Cuánto avanzó el paso que se está haciendo en la Reunión (Transcribir o Resumir). Vacío si no se hace ninguno.
     * Se actualiza solo, cada medio segundo, mientras el paso corre.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun avance(id: Long): Flow<AvanceDePaso?> = pasosEnCurso.map { it[id] }.distinctUntilChanged().flatMapLatest { enCurso ->
        if (enCurso == null) {
            flowOf<AvanceDePaso?>(null)
        } else {
            flow<AvanceDePaso?> {
                while (true) {
                    emit(enCurso.avance(reloj.marca()))
                    delay(CADA_CUANTO_AVANZA)
                }
            }
        }
    }.distinctUntilChanged()

    /** Los pasos que se están haciendo ahora, por Reunión. Viven en memoria: el procesamiento corre en este mismo proceso. */
    private val pasosEnCurso = MutableStateFlow<Map<Long, PasoEnCurso>>(emptyMap())

    private suspend fun empezarAMedir(reunion: Reunion, paso: PasoProcesamiento): Duration {
        val inicio = reloj.marca()
        val anteriores = repositorio.observarTodas().first().filter { it.id != reunion.id }
        pasosEnCurso.update { it + (reunion.id to PasoEnCurso(paso, inicio, tiempoEsperado(paso, reunion.duracion, anteriores, reunion.forma ?: FormaDeTranscripcion.EN_LA_NUBE))) }
        return inicio
    }

    /** El Transcriptor avisa cuánto subió del audio. Al llegar a 1, el resto del círculo sigue por tiempo. */
    private fun subido(id: Long, fraccion: Float) {
        pasosEnCurso.update { todos ->
            val enCurso = todos[id] ?: return@update todos
            val cambiado = if (fraccion >= 1f) {
                enCurso.copy(subida = 1f, finSubida = enCurso.finSubida ?: reloj.marca())
            } else {
                enCurso.copy(subida = fraccion.coerceAtLeast(0f))
            }
            todos + (id to cambiado)
        }
    }

    /** El transcriptor del teléfono avisa cuánto lleva de la Transcripción (de 0 a 1). */
    private fun avanzado(id: Long, fraccion: Float) {
        pasosEnCurso.update { todos ->
            val enCurso = todos[id] ?: return@update todos
            todos + (id to enCurso.copy(real = fraccion.coerceIn(0f, 1f)))
        }
    }

    private fun dejarDeMedir(id: Long) {
        pasosEnCurso.update { it - id }
    }

    /** Las Reuniones con lo que muestra la Lista (cuentas, Hablantes, Costo), de la más nueva a la más vieja. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun filas(): Flow<List<FilaDeReunion>> = lista().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(todas.map { reunion -> fila(reunion) }) { filas -> filas.toList() }
    }

    private fun fila(reunion: Reunion): Flow<FilaDeReunion> = combine(
        repositorio.observarResumen(reunion.id),
        repositorio.observarTranscripcion(reunion.id),
        repositorio.observarNombresHablantes(reunion.id),
        repositorio.observarCosto(reunion.id),
    ) { resumen, transcripcion, nombres, costo -> filaDeLista(reunion, resumen, transcripcion, nombres, costo) }

    /**
     * Marca como hecha (o abierta otra vez) la Tarea número [indice] del Resumen de la Reunión.
     * [tarea] es la Tarea que vio el usuario: si en ese lugar ahora hay otra (se volvió a hacer el Resumen),
     * no hace nada, para no marcar una Tarea que el usuario no eligió.
     * Tampoco hace nada si la Reunión no tiene Resumen o no tiene esa Tarea.
     */
    suspend fun marcarTarea(id: Long, indice: Int, tarea: Tarea, hecha: Boolean): Unit = mutex.withLock {
        val resumen = repositorio.resumen(id) ?: return
        if (indice !in resumen.tareas.indices) return
        if (resumen.tareas[indice].copy(hecha = false) != tarea.copy(hecha = false)) return
        val tareas = resumen.tareas.toMutableList().also { it[indice] = it[indice].copy(hecha = hecha) }
        repositorio.guardarResumen(id, resumen.copy(tareas = tareas))
    }

    /** Las Tareas abiertas de todas las Reuniones: de la Reunión más nueva a la más vieja, en el orden del Resumen. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun tareasAbiertas(): Flow<List<TareaAbiertaDeReunion>> = lista().flatMapLatest { todas ->
        if (todas.isEmpty()) return@flatMapLatest flowOf(emptyList())
        combine(todas.map { reunion -> tareasAbiertas(reunion) }) { porReunion -> porReunion.flatMap { it } }
    }

    private fun tareasAbiertas(reunion: Reunion): Flow<List<TareaAbiertaDeReunion>> =
        combine(repositorio.observarResumen(reunion.id), repositorio.observarNombresHablantes(reunion.id)) { resumen, nombres ->
            if (resumen == null) return@combine emptyList()
            resumen.tareas.zip(resumen.conNombres(nombres).tareas).mapIndexedNotNull { indice, (tarea, conNombres) ->
                if (tarea.hecha) null else TareaAbiertaDeReunion(reunion, indice, tarea, conNombres)
            }
        }

    /**
     * Hace los pasos del procesamiento que faltan. Cada paso guarda su resultado,
     * así un reintento no repite lo que ya salió bien.
     *
     * Un fallo pasajero deja la Reunión esperando y pide reintentar (ver [trasFallo]).
     *
     * [exigiaInternet] dice si la cola pidió este procesamiento con internet. Es false solo para una Transcripción
     * en el teléfono; si después el Resumen se queda sin conexión, la Reunión vuelve a la cola y espera la red.
     */
    suspend fun procesar(id: Long, exigiaInternet: Boolean = true): ResultadoProcesamiento {
        var transcribio = false
        val resultado = procesarPasos(id, exigiaInternet) { transcribio = true }
        if (transcribio) leerElSaldoTrasProcesar()
        return resultado
    }

    /**
     * Al terminar de procesar una Reunión se lee el Saldo de nuevo. Se espera unos segundos:
     * ElevenLabs tarda en contar la Transcripción.
     */
    private suspend fun leerElSaldoTrasProcesar() {
        val consulta = consultaDeSaldo ?: return
        delay(esperaAntesDeLeerElSaldo.toMillis())
        consulta.consultar()
    }

    private suspend fun procesarPasos(id: Long, exigiaInternet: Boolean, alTranscribir: () -> Unit): ResultadoProcesamiento {
        val reunion = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
        if (reunion.estado !in PROCESABLES) return ResultadoProcesamiento.TERMINADO
        for (paso in pasos) {
            val actual = repositorio.buscar(id) ?: return ResultadoProcesamiento.TERMINADO
            if (paso.hecho(actual)) continue
            actualizar(id) { copy(estado = paso.estado, error = null) }
            // Transcribir y Resumir se miden: el círculo de cada uno avanza según lo que tardaron las Reuniones anteriores.
            // Un reintento empieza a medir de nuevo.
            val medido = paso.nombre != PasoProcesamiento.UNIR_PEDAZOS
            val inicio = if (medido) empezarAMedir(actual, paso.nombre) else null
            val fallo = try {
                paso.hacer(actual)
                null
            } catch (e: CancellationException) {
                // Android cortó el trabajo (sin internet, sin batería) o se borró la Reunión.
                // No queda "transcribiendo" ni "resumiendo": vuelve a esperar.
                withContext(NonCancellable) {
                    actualizar(id) { if (estado == paso.estado) copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO) else this }
                }
                throw e
            } catch (e: FalloDeServicio) {
                // Un intento fallido que el servicio igual cobró suma al Costo.
                e.costo?.let { mutex.withLock { sumarCosto(id, it) } }
                e
            } catch (e: Exception) {
                // Un error que el adaptador no esperaba: se trata como un fallo pasajero del servicio.
                FalloDeServicio(TipoFallo.SERVIDOR, "Error inesperado en ${paso.nombre}", e)
            } finally {
                if (medido) dejarDeMedir(id)
            }
            // El usuario borró el modelo mientras el paso corría: la Reunión volvió a Sin transcribir y ahí se queda.
            if (repositorio.buscar(id)?.estado == EstadoReunion.SIN_TRANSCRIBIR) return ResultadoProcesamiento.TERMINADO
            if (fallo != null) return trasFallo(id, paso.nombre, fallo.tipo, fallo.detalle, exigiaInternet)
            // Cada paso que sale bien empieza la cuenta de intentos de nuevo y guarda cuánto tardó.
            if (paso.nombre == PasoProcesamiento.TRANSCRIBIR && !actual.enElTelefono) alTranscribir()
            val tardo = inicio?.let { reloj.marca() - it }
            actualizar(id) {
                when (paso.nombre) {
                    PasoProcesamiento.TRANSCRIBIR -> copy(fallosSeguidos = 0, tiempoTranscribir = tardo)
                    PasoProcesamiento.RESUMIR -> copy(fallosSeguidos = 0, tiempoResumir = tardo)
                    PasoProcesamiento.UNIR_PEDAZOS -> copy(fallosSeguidos = 0)
                }
            }
        }
        actualizar(id) { copy(estado = EstadoReunion.LISTA, error = null, fallosSeguidos = 0) }
        return ResultadoProcesamiento.TERMINADO
    }

    /**
     * Sin internet, la Reunión espera y se reintenta sin límite: no cuenta como intento.
     * Un fallo pasajero del servicio cuenta; al llegar a [INTENTOS_AUTOMATICOS], queda con error.
     * Una falla del teléfono se intenta [INTENTOS_EN_EL_TELEFONO] veces en total (la falla y un reintento): si se repite, el usuario decide.
     *
     * Si falta la conexión y la cola no la exigía (Transcripción en el teléfono, ya hecha), la Reunión vuelve a la cola
     * exigiendo internet: así el Resumen arranca apenas vuelve la red, sin esperar la demora de los reintentos.
     */
    private suspend fun trasFallo(
        id: Long,
        paso: PasoProcesamiento,
        tipo: TipoFallo,
        detalle: String?,
        exigiaInternet: Boolean,
    ): ResultadoProcesamiento {
        var resultado = ResultadoProcesamiento.TERMINADO
        actualizar(id) {
            val decision = decidirTrasFallo(tipo, fallosSeguidos)
            if (decision.reintentar) {
                resultado = ResultadoProcesamiento.REINTENTAR_MAS_TARDE
                copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, fallosSeguidos = decision.fallosSeguidos)
            } else {
                copy(estado = EstadoReunion.CON_ERROR, error = ErrorProcesamiento(paso, tipo, detalle), fallosSeguidos = 0)
            }
        }
        if (resultado == ResultadoProcesamiento.REINTENTAR_MAS_TARDE && tipo == TipoFallo.SIN_CONEXION && !exigiaInternet) {
            // Reemplaza este mismo trabajo: va último, con la Reunión ya guardada.
            cola.programar(id, deNuevo = true, necesitaInternet = true)
            return ResultadoProcesamiento.TERMINADO
        }
        return resultado
    }

    /**
     * Si el procesamiento que falta necesita internet. Solo la Transcripción en el teléfono corre sin conexión:
     * una vez guardada, lo que queda es el Resumen, que sí la necesita.
     */
    private suspend fun necesitaInternet(reunion: Reunion): Boolean =
        !reunion.enElTelefono || repositorio.transcripcion(reunion.id) != null

    /**
     * Qué perdería el usuario al rehacer el Resumen de la Reunión. Vacío si no se puede rehacer:
     * hace falta una Transcripción con voz, y que la Reunión no esté procesándose.
     * No hace falta un Resumen: si el último intento falló o nunca se escribió, también se puede pedir de nuevo.
     */
    suspend fun avisoDeRehacer(id: Long): AvisoDeRehacer? {
        if (!sePuedeRehacer(id)) return null
        return AvisoDeRehacer(
            tareasHechas = repositorio.resumen(id)?.tareas?.count { it.hecha } ?: 0,
            dolares = Estadisticas.dolaresDelUltimoResumen(repositorio.costo(id)),
        )
    }

    /**
     * Le pide a Claude un Resumen nuevo con la Transcripción guardada, sin necesitar la Grabación.
     * El Resumen viejo queda hasta que llegue el nuevo: si algo falla, no se pierde.
     * Si se puede rehacer, la Reunión vuelve a la cola; si no, no hace nada.
     */
    suspend fun rehacerResumen(id: Long): Unit = mutex.withLock {
        if (!sePuedeRehacer(id)) return
        val reunion = repositorio.buscar(id) ?: return
        repositorio.guardar(reunion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null, fallosSeguidos = 0))
        cola.programar(id, deNuevo = true)
    }

    /** Si la Reunión tiene una Transcripción con voz y no se está procesando: lista, o parada por un error. */
    private suspend fun sePuedeRehacer(id: Long): Boolean {
        val reunion = repositorio.buscar(id) ?: return false
        if (reunion.estado != EstadoReunion.LISTA && reunion.estado != EstadoReunion.CON_ERROR) return false
        return !repositorio.transcripcion(id).isNullOrEmpty()
    }

    /**
     * Qué perdería y cuánto gastaría el usuario al rehacer en la nube una Reunión transcrita en el teléfono.
     * Vacío si no se puede: solo una Reunión hecha en el teléfono, lista o con error, y con su Grabación.
     * Al revés (rehacer en el teléfono una Reunión hecha en la nube) no existe.
     */
    suspend fun avisoDeTranscribirEnLaNube(id: Long): AvisoDeTranscribirEnLaNube? {
        val reunion = repositorio.buscar(id)?.takeIf { sePuedeTranscribirEnLaNube(it) } ?: return null
        return AvisoDeTranscribirEnLaNube(
            tareasHechas = repositorio.resumen(id)?.tareas?.count { it.hecha } ?: 0,
            dolares = Precios.dolaresDeTranscribir(reunion.duracion) +
                (Estadisticas.dolaresDelUltimoResumen(repositorio.costo(id)) ?: 0.0),
        )
    }

    /**
     * Rehace en la nube (ElevenLabs) una Reunión transcrita en el teléfono, sea porque falló o para tener los Hablantes.
     * Reemplaza la Transcripción y el Resumen: el Resumen viejo queda hasta que llegue el nuevo.
     * Solo la pide el usuario; la app nunca pasa sola a la nube. Si no se puede, no hace nada.
     */
    suspend fun transcribirEnLaNube(id: Long): Unit = mutex.withLock {
        val reunion = repositorio.buscar(id)?.takeIf { sePuedeTranscribirEnLaNube(it) } ?: return
        repositorio.borrarTranscripcion(id)
        repositorio.guardar(
            reunion.copy(
                estado = EstadoReunion.ESPERANDO_PROCESAMIENTO,
                error = null,
                fallosSeguidos = 0,
                forma = FormaDeTranscripcion.EN_LA_NUBE,
            ),
        )
        cola.programar(id, deNuevo = true)
    }

    private fun sePuedeTranscribirEnLaNube(reunion: Reunion): Boolean =
        reunion.enElTelefono &&
            (reunion.estado == EstadoReunion.LISTA || reunion.estado == EstadoReunion.CON_ERROR) &&
            reunion.rutaGrabacion != null

    /** El botón Reintentar: borra el error y vuelve a procesar desde el paso que falló. */
    suspend fun reintentar(id: Long): Unit = mutex.withLock {
        val reunion = repositorio.buscar(id) ?: return
        if (reunion.estado != EstadoReunion.CON_ERROR) return
        // Un audio demasiado grande va a fallar igual: no se reintenta.
        if (reunion.error?.tipo == TipoFallo.AUDIO_MUY_GRANDE) return
        // La descarga fallida sigue a la vista en Ajustes: al reintentar se descarta, para que el reintento la pida de nuevo.
        if (reunion.error?.tipo == TipoFallo.FALLO_LA_DESCARGA && descargador.estado.value is EstadoDeLaDescarga.Fallida) descargador.cancelar()
        repositorio.guardar(reunion.copy(estado = EstadoReunion.ESPERANDO_PROCESAMIENTO, error = null, fallosSeguidos = 0))
        cola.programar(id, deNuevo = true, necesitaInternet = necesitaInternet(reunion))
    }

    /**
     * Al volver de Ajustes: si la Reunión falló por falta de clave y esa clave ya está, la vuelve a procesar.
     * Alcanza con la clave del paso que falló: una Reunión transcrita en el teléfono no espera la de ElevenLabs.
     * Sin clave solo se ofrece «Ir a Ajustes», así que el usuario no tiene botón para reintentar.
     */
    suspend fun reintentarSiFaltabaLaClave(id: Long, configuracion: Configuracion) {
        val error = repositorio.buscar(id)?.error ?: return
        if (error.tipo == TipoFallo.FALTA_CLAVE && configuracion.hayClavePara(error.paso)) reintentar(id)
    }

    /**
     * Cambia una Reunión solo si todavía existe (pudo borrarse mientras se procesaba).
     * Leer, cambiar y guardar pasa sin que otro cambio se meta en el medio.
     */
    private suspend fun actualizar(id: Long, cambio: Reunion.() -> Reunion): Unit = mutex.withLock {
        val reunion = repositorio.buscar(id) ?: return
        repositorio.guardar(reunion.cambio())
    }

    /** Suma [costo] al de la Reunión, si todavía existe. Hay que llamarla con [mutex] tomado. */
    private suspend fun sumarCosto(id: Long, costo: Costo) {
        if (repositorio.buscar(id) == null) return
        repositorio.guardarCosto(id, repositorio.costo(id)?.plus(costo) ?: costo)
    }

    /**
     * Un paso del procesamiento. [hecho] mira si su resultado ya está guardado;
     * [hacer] lo calcula y lo guarda.
     */
    private class Paso(
        val nombre: PasoProcesamiento,
        val estado: EstadoReunion,
        val hecho: suspend (Reunion) -> Boolean,
        val hacer: suspend (Reunion) -> Unit,
    )

    /**
     * Sin el modelo no se transcribe: pide la descarga si no corre, o cuenta por qué falló. Siempre lanza:
     * [TipoFallo.FALTA_EL_MODELO] (la Reunión espera y sigue sola cuando el modelo esté) o [TipoFallo.FALLO_LA_DESCARGA].
     * La descarga fallida no se toca: Ajustes sigue mostrando la causa hasta que alguien reintente ([reintentar]).
     */
    private fun fallarSinElModelo(): Nothing {
        val descarga = descargador.estado.value
        if (descarga is EstadoDeLaDescarga.Fallida) {
            throw FalloDeServicio(TipoFallo.FALLO_LA_DESCARGA, "Falló la descarga del modelo", detalle = descarga.mensaje)
        }
        descargador.pedir()
        throw FalloDeServicio(TipoFallo.FALTA_EL_MODELO, "Falta descargar el modelo")
    }

    /**
     * Transcribe en el teléfono. Sin el modelo no llama a nadie ([fallarSinElModelo]).
     * No gasta Saldo ni suma Costo, y nunca prueba con ElevenLabs.
     */
    private suspend fun transcribirEnElTelefono(reunion: Reunion, ruta: String) {
        if (!almacenDelModelo.estaListo()) fallarSinElModelo()
        val segmentos = transcriptorEnElTelefono.transcribir(ruta) { avanzado(reunion.id, it) }
        // Si la borraron mientras se transcribía, no queda una Transcripción suelta. Si borraron el modelo, la Reunión
        // volvió a Sin transcribir: esta Transcripción tampoco se guarda.
        mutex.withLock {
            val actual = repositorio.buscar(reunion.id)
            if (actual?.estado == EstadoReunion.TRANSCRIBIENDO && actual.enElTelefono) {
                repositorio.guardarTranscripcion(reunion.id, segmentos)
            }
        }
    }

    /** Transcribe con ElevenLabs. Gasta Saldo: suma el uso al Costo y marca si se quedó sin Saldo. */
    private suspend fun transcribirConElevenLabs(reunion: Reunion, ruta: String) {
        val transcrita = try {
            transcriptor.transcribir(ruta) { subido(reunion.id, it) }
        } catch (e: FalloDeServicio) {
            if (e.tipo == TipoFallo.SIN_CREDITOS) consultaDeSaldo?.marcarSinSaldo(true)
            throw e
        }
        consultaDeSaldo?.marcarSinSaldo(false)
        // Si la borraron mientras se transcribía, no queda una Transcripción suelta.
        mutex.withLock {
            sumarCosto(reunion.id, Costo(segundosAudio = transcrita.segundosAudio))
            if (repositorio.buscar(reunion.id) != null) repositorio.guardarTranscripcion(reunion.id, transcrita.segmentos)
        }
    }

    private val pasos = listOf(
        Paso(
            nombre = PasoProcesamiento.UNIR_PEDAZOS,
            estado = EstadoReunion.ESPERANDO_PROCESAMIENTO,
            hecho = { reunion ->
                val ruta = reunion.rutaGrabacion
                repositorio.transcripcion(reunion.id) != null || ruta == null || !grabador.faltaUnir(ruta)
            },
            hacer = { reunion ->
                try {
                    grabador.unir(checkNotNull(reunion.rutaGrabacion))
                } catch (e: Exception) {
                    throw FalloDeServicio(TipoFallo.SIN_GRABACION, "No se pudieron unir los pedazos", e)
                }
            },
        ),
        Paso(
            nombre = PasoProcesamiento.TRANSCRIBIR,
            estado = EstadoReunion.TRANSCRIBIENDO,
            hecho = { repositorio.transcripcion(it.id) != null },
            hacer = { reunion ->
                val ruta = reunion.rutaGrabacion
                    ?: throw FalloDeServicio(TipoFallo.SIN_GRABACION, "La Reunión no tiene Grabación")
                if (reunion.enElTelefono) transcribirEnElTelefono(reunion, ruta) else transcribirConElevenLabs(reunion, ruta)
            },
        ),
        Paso(
            nombre = PasoProcesamiento.RESUMIR,
            estado = EstadoReunion.RESUMIENDO,
            // Sin voz no hay nada que resumir: el paso queda hecho sin pedir el Resumen.
            // Un Resumen guardado en una Reunión que no está lista es el viejo de un Resumen que se está rehaciendo.
            hecho = { repositorio.transcripcion(it.id).isNullOrEmpty() || (repositorio.resumen(it.id) != null && it.estado == EstadoReunion.LISTA) },
            hacer = { reunion ->
                val segmentos = repositorio.transcripcion(reunion.id).orEmpty()
                val conHablantes = !reunion.enElTelefono
                val resumida = try {
                    resumidor.resumir(textoTranscripcion(segmentos, conHablantes = conHablantes), conHablantes)
                } catch (e: FalloDeServicio) {
                    if (e.tipo == TipoFallo.SIN_CREDITOS) marcarAnthropic(true)
                    throw e
                }
                marcarAnthropic(false)
                val resumen = resumida.resumen.conMencionesEn(segmentos)
                mutex.withLock {
                    // Si la borraron mientras se resumía, no queda un Resumen suelto.
                    val actual = repositorio.buscar(reunion.id) ?: return@withLock
                    sumarCosto(
                        reunion.id,
                        Costo(
                            tokensEntrada = resumida.tokensEntrada,
                            tokensSalida = resumida.tokensSalida,
                            tokensEntradaUltimoResumen = resumida.tokensEntrada,
                            tokensSalidaUltimoResumen = resumida.tokensSalida,
                        ),
                    )
                    val viejo = repositorio.resumen(reunion.id)
                    repositorio.guardarResumen(reunion.id, resumen)
                    // El título sugerido no pisa un título que el usuario puso o cambió. Si es el que había sugerido Claude, se actualiza.
                    val titulo = if (actual.titulo == null || actual.titulo == viejo?.titulo) resumen.titulo else actual.titulo
                    // Con el Resumen guardado la Reunión ya está lista: si se corta acá, no se vuelve a pedir.
                    repositorio.guardar(actual.copy(titulo = titulo, estado = EstadoReunion.LISTA, error = null))
                }
            },
        ),
    )

    private suspend fun preguntar(reunion: Reunion) {
        val anteriores = repositorio.observarTodas().first().filter { it.id != reunion.id }
        _porConfirmarTranscripcion.value = PreguntaDeTranscripcion(
            reunion = reunion,
            dolares = Precios.dolaresDeTranscribir(reunion.duracion),
            sePuedeDescartar = reunion.duracion < DURACION_MINIMA,
            marcada = almacenDeForma.ultima() ?: FormaDeTranscripcion.EN_LA_NUBE,
            tiempoEnLaNube = tiempoEsperado(PasoProcesamiento.TRANSCRIBIR, reunion.duracion, anteriores, FormaDeTranscripcion.EN_LA_NUBE),
            tiempoEnElTelefono = tiempoDeTranscribirEnElTelefono(reunion.duracion),
            modeloListo = almacenDelModelo.estaListo(),
            pesoDelModelo = almacenDelModelo.pesoEnBytes(),
        )
    }

    private fun olvidarPregunta(id: Long) {
        _porConfirmarTranscripcion.update { if (it?.reunion?.id == id) null else it }
    }

    private val _porConfirmarTranscripcion = MutableStateFlow<PreguntaDeTranscripcion?>(null)

    /**
     * La Reunión recién grabada o cargada por la que hay que preguntar si se transcribe.
     * Vive en memoria: si la app se cierra sin respuesta, la Reunión queda Sin transcribir.
     */
    val porConfirmarTranscripcion: StateFlow<PreguntaDeTranscripcion?> = _porConfirmarTranscripcion.asStateFlow()

    /**
     * Para llamar al abrir la app. Una Reunión que quedó grabando o en pausa sin Grabación
     * en curso se cortó de golpe (sin batería, o Android cerró la app): se cierra con lo que
     * quedó en disco y queda Sin transcribir, sin preguntar: nadie vio el cierre. Si no quedó audio, se descarta.
     *
     * Lo que ya tenía permiso (esperaba o estaba procesándose) vuelve a la cola.
     * Lo que quedó Sin transcribir no se toca: la app nunca transcribe sin que el usuario lo pida.
     */
    suspend fun recuperarInterrumpidas(): Unit = mutex.withLock {
        for (reunion in repositorio.observarTodas().first()) {
            if (reunion.id == enCurso.value?.id) continue
            when (reunion.estado) {
                EstadoReunion.GRABANDO, EstadoReunion.PAUSADA -> rescatar(reunion)
                in PROCESABLES -> cola.programar(reunion.id, necesitaInternet = necesitaInternet(reunion))
                else -> Unit
            }
        }
    }

    /**
     * Cierra una Reunión cuya Grabación se cortó sin terminar bien, con el audio sano que quedó
     * en disco. Queda Sin transcribir. Si no quedó audio, la borra.
     */
    private suspend fun rescatar(reunion: Reunion) {
        val grabada = grabador.recuperar(reunion.id)
        if (grabada == null) {
            repositorio.borrar(reunion.id)
            return
        }
        repositorio.guardar(
            reunion.copy(
                duracion = grabada.duracion,
                estado = EstadoReunion.SIN_TRANSCRIBIR,
                rutaGrabacion = grabada.ruta,
            ),
        )
    }

    /** La Grabación en curso ya lleva [AVISO_GRABACION_LARGA]: hay que avisar que sigue grabando. */
    fun hayQueAvisarQueSigueGrabando(): Boolean = tiempoGrabado() >= AVISO_GRABACION_LARGA

    /** El nivel de sonido de 0 a 1 para el medidor de Grabando. Cero en pausa o sin Grabación. */
    fun nivelDeSonido(): Float {
        if (enCurso.value?.estado != EstadoReunion.GRABANDO) return 0f
        return grabador.nivel().coerceIn(0f, 1f)
    }

    /** Hace cuánto se guardó el último pedazo de la Grabación en curso. Vacío si todavía no se guardó ninguno. */
    fun guardadoHace(): Duration? {
        if (enCurso.value == null) return null
        val marca = grabador.ultimoGuardado() ?: return null
        return (reloj.marca() - marca).coerceAtLeast(Duration.ZERO)
    }

    /** Cuánto lleva la Grabación en curso. Cero si no se está grabando. */
    fun tiempoGrabado(): Duration {
        if (enCurso.value == null) return Duration.ZERO
        val tramo = marcaTramo?.let { reloj.marca() - it } ?: Duration.ZERO
        return acumulado + tramo
    }

    private val mutex = Mutex()
    /** Tiempo grabado antes del tramo actual (los tramos se separan por pausas). */
    private var acumulado: Duration = Duration.ZERO

    /** Cuándo empezó el tramo que se está grabando. Vacío en pausa. */
    private var marcaTramo: Duration? = null
    private val _enCurso = MutableStateFlow<Reunion?>(null)

    /** La Reunión que se está grabando, o vacío. */
    val enCurso: StateFlow<Reunion?> = _enCurso.asStateFlow()

    companion object {
        /** Cuánto se espera tras la Transcripción antes de leer el Saldo: ElevenLabs tarda hasta 15 s en contarla. */
        private val ESPERA_ANTES_DE_LEER_EL_SALDO: Duration = Duration.ofSeconds(8)

        /** Cada cuánto se recalcula el avance estimado de un paso, en milisegundos. */
        private const val CADA_CUANTO_AVANZA: Long = 500

        /**
         * Cuántas veces seguidas puede fallar el servicio (límite, servidor) antes de mostrar el error.
         * La falta de internet no cuenta.
         */
        const val INTENTOS_AUTOMATICOS = 5

        /** Cuántas veces seguidas puede fallar la Transcripción en el teléfono antes de mostrar el error: 2, la falla y un reintento. */
        const val INTENTOS_EN_EL_TELEFONO = 2

        /** Lo más que pesa un audio que acepta ElevenLabs para transcribir: 3 GB. */
        const val LIMITE_AUDIO_BYTES = 3_000_000_000L

        /** A este tiempo de Grabación la app avisa que sigue grabando, por si se olvidó de terminarla. */
        val AVISO_GRABACION_LARGA: Duration = Duration.ofHours(3)

        /** Una Grabación más corta que esto probablemente se hizo sin querer. */
        private val DURACION_MINIMA: Duration = Duration.ofSeconds(30)

        /** Estados desde los que se puede procesar. Transcribiendo o Resumiendo: la app se cerró a mitad. */
        private val PROCESABLES = setOf(
            EstadoReunion.ESPERANDO_PROCESAMIENTO,
            EstadoReunion.TRANSCRIBIENDO,
            EstadoReunion.RESUMIENDO,
        )
    }
}
