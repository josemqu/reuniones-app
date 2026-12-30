package app.reuniones.ui.reunion

import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ARRIBA_DE_PAPEL_SUELTO
import app.reuniones.ui.avanceDeFranja
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.avanceDelTachado
import app.reuniones.ui.CasillaDeFila
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import app.reuniones.reuniones.AvanceDePaso
import app.reuniones.ui.EstadoRotativo
import app.reuniones.ui.faseDeEstado
import app.reuniones.ui.mensajesDe
import app.reuniones.reuniones.indiceSonandoEn
import app.reuniones.ui.Vineta
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import app.reuniones.ui.Trazo
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.TextButton
import app.reuniones.reuniones.conNombres
import app.reuniones.reuniones.TextosParaCompartir
import app.reuniones.reuniones.textoParaCompartir
import app.reuniones.ui.NombreHablanteHoja
import app.reuniones.ui.Iman
import app.reuniones.ui.formatoDolares
import app.reuniones.reuniones.cabeceraTranscripcion
import app.reuniones.reuniones.Persona
import app.reuniones.reuniones.personaDe
import app.reuniones.reuniones.personasDe
import app.reuniones.reuniones.vocesDe
import app.reuniones.ui.ChipParaElegir
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.selection.selectableGroup
import app.reuniones.reuniones.hablanteDeResponsable
import app.reuniones.reuniones.tituloPropuesto
import androidx.compose.ui.text.style.TextAlign
import app.reuniones.ui.TituloDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.reuniones.ui.BorrarGrabacionDialog
import app.reuniones.ui.RehacerResumenDialog
import app.reuniones.ui.TranscribirEnLaNubeDialog
import app.reuniones.ui.BorrarReunionDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.Estadisticas
import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.enElTelefono
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.rehaceElResumen
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Segmento
import app.reuniones.reuniones.inicioEnMs
import app.reuniones.reuniones.Tarea
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.brillo
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.procesando
import app.reuniones.ui.servicio
import app.reuniones.ui.tituloError
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import app.reuniones.reuniones.AccionDeError
import app.reuniones.reuniones.EstadoPaso
import app.reuniones.reuniones.PasoVisible
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.acciones
import app.reuniones.reuniones.cantidadHablantes
import app.reuniones.reuniones.pasosDeProcesamiento
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import app.reuniones.ui.formatoDia
import app.reuniones.ui.EscuchaDeMenciones
import app.reuniones.ui.TextoConMencion
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.ALTO_BORDE_RASGADO
import app.reuniones.ui.BordeDelHeader
import app.reuniones.ui.Papel
import app.reuniones.ui.PapelesApilados
import app.reuniones.ui.VistaDeLaLista
import app.reuniones.ui.hundir
import app.reuniones.ui.planoConSombra
import app.reuniones.ui.volumen
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.layout.onPlaced
import app.reuniones.ui.sangrar
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Una Reunión terminada: sus datos, cómo va el procesamiento (o el error con Reintentar),
 * el Resumen arriba, la Transcripción separada por Hablante abajo y el reproductor de la Grabación.
 * [transcripcion] es null mientras no se transcribió; [resumen], mientras no se resumió.
 * [nombres] son los nombres de los Hablantes: se aplican al mostrar, lo guardado no cambia.
 * [nombresParaElegir] son los nombres ya usados, para elegir al nombrar un Hablante.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReunionScreen(
    reunion: Reunion,
    transcripcion: List<Segmento>?,
    resumen: Resumen?,
    nombres: Map<Int, String> = emptyMap(),
    nombresParaElegir: List<String> = emptyList(),
    estadisticas: Estadisticas = Estadisticas(),
    /** Cuánto avanzó el paso que se está haciendo. Vacío si no se está haciendo ninguno. */
    avance: AvanceDePaso? = null,
    /** Cuánto lleva la descarga del modelo, si la Reunión espera que termine para transcribirse en el teléfono. */
    descargaDelModelo: EstadoDelModelo.Descargando? = null,
    onVolver: () -> Unit,
    onCambiarTitulo: (String) -> Unit = {},
    onNombrarHablante: (hablante: Int, nombre: String, todasSusVoces: Boolean) -> Unit = { _, _, _ -> },
    onAjustes: () -> Unit = {},
    onReintentar: () -> Unit = {},
    /** El botón «Transcribir» de una Reunión Sin transcribir. */
    onTranscribir: () -> Unit = {},
    /** Qué se pierde al rehacer el Resumen. Vacío si no se puede rehacer ahora. */
    avisoDeRehacer: AvisoDeRehacer? = null,
    onRehacerResumen: () -> Unit = {},
    /** Qué se pierde y cuánto cuesta rehacer en la nube. Vacío si no se puede: la Reunión no se transcribió en el teléfono. */
    avisoDeTranscribirEnLaNube: AvisoDeTranscribirEnLaNube? = null,
    onTranscribirEnLaNube: () -> Unit = {},
    onBorrarGrabacion: () -> Unit = {},
    onBorrarReunion: () -> Unit = {},
    onMarcarTarea: (indice: Int, tarea: Tarea, hecha: Boolean) -> Unit,
    reproduccion: Reproduccion,
    mencionInicial: Mencion? = null,
    onMencionAtendida: () -> Unit = {},
) {
    val colores = Pizarra.colores
    var menuAbierto by remember { mutableStateOf(false) }
    var confirmar by remember { mutableStateOf<Borrado?>(null) }
    var rehaciendo by remember { mutableStateOf(false) }
    var pasandoALaNube by remember { mutableStateOf(false) }
    var editandoTitulo by remember { mutableStateOf(false) }
    var nombrando by remember { mutableStateOf<Int?>(null) }
    // La persona elegida en el filtro de la Transcripción (su Hablante representante). Null: todos.
    var filtro by remember { mutableStateOf<Int?>(null) }
    val hayTranscripcion = !transcripcion.isNullOrEmpty()
    // Una página por pestaña: tocar la pestaña o deslizar a los lados mueve la misma página.
    val paginas = rememberPagerState(initialPage = PESTANA_RESUMEN) { if (hayTranscripcion) 2 else 1 }
    val pestana = paginas.currentPage
    val alcance = rememberCoroutineScope()
    // Estado del audio, que informa el reproductor: la Transcripción lo sigue mientras suena.
    val sonando = reproduccion.sonando
    val posicionMs = reproduccion.posicion
    // Si se borra la Grabación, el audio se corta.
    LaunchedEffect(reunion.rutaGrabacion) { if (reunion.rutaGrabacion == null) reproduccion.soltar() }
    var siguiendo by remember { mutableStateOf(true) }
    // La frase a la que llevó una Mención sin Grabación: queda resaltada.
    var mencionada by remember { mutableStateOf<Int?>(null) }
    // Cada pestaña guarda su propio desplazamiento.
    val listaResumen = rememberLazyListState()
    val listaTranscripcion = rememberLazyListState()
    val crecimientoDeSombra = with(LocalDensity.current) { 60.dp.toPx() }
    val segmentoSonando = if (sonando && hayTranscripcion) transcripcion?.indiceSonandoEn(Duration.ofMillis(posicionMs.toLong())) else null
    val enTranscripcion = hayTranscripcion && pestana == PESTANA_TRANSCRIPCION
    // Si el usuario mueve la lista con el dedo, deja de seguir al audio.
    val dejarDeSeguir = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput) siguiendo = false
                return Offset.Zero
            }
        }
    }
    // Sin Transcripción todavía hace falta el audio, así que no se ofrece borrarlo.
    val puedeBorrarGrabacion = reunion.rutaGrabacion != null && transcripcion != null
    // Con Transcripción pero sin audio, la Grabación se borró: el reproductor no está y se avisa.
    val avisoGrabacionBorrada = reunion.rutaGrabacion == null && transcripcion != null
    // El filtro por persona aparece si hablan dos o más. Si la persona elegida ya no está (se renombró), vuelve a todos.
    val personas = remember(transcripcion, nombres) { personasDe(transcripcion.orEmpty(), nombres) }
    val conFiltro = personas.size >= 2
    val filtroActivo = filtro?.takeIf { f -> conFiltro && personas.any { it.hablante == f } }
    // Los Segmentos que se ven, con su lugar en la Transcripción entera (el que usa el audio).
    val visibles = remember(transcripcion, nombres, filtroActivo) {
        transcripcion.orEmpty().withIndex().filter { filtroActivo == null || personaDe(it.value.hablante, nombres) == filtroActivo }
    }
    // Antes de los Segmentos van el aviso de Grabación borrada (si está), la cabecera y el filtro (si está).
    val primerSegmento = (if (avisoGrabacionBorrada) 2 else 1) + (if (conFiltro) 1 else 0)
    // Con filtro, la lista va al último Segmento visible que ya sonó.
    // Sin filtro (una Mención lo quita), los Segmentos empiezan después del aviso y la cabecera.
    val primerSegmentoSinFiltro = if (avisoGrabacionBorrada) 2 else 1
    // Con Grabación y reproductor, la Mención suena; si no, lleva a su frase en la Transcripción.
    val conAudio = reunion.rutaGrabacion != null && reproduccion.reproductor != null
    // Tocar una Mención: con audio, suena desde ahí; sin él, lleva a su frase en la Transcripción, resaltada.
    val tocarMencion: (Mencion) -> Unit = { m ->
        if (conAudio) {
            if (m.suenaEn(Duration.ofMillis(posicionMs.toLong()), sonando, transcripcion.orEmpty())) {
                reproduccion.alternar()
            } else {
                reproduccion.sonarDesde(m.inicioAudio.toMillis().toInt())
            }
        } else {
            m.indiceEn(transcripcion.orEmpty())?.let { i ->
                filtro = null
                mencionada = i
                siguiendo = false
                alcance.launch {
                    paginas.animateScrollToPage(PESTANA_TRANSCRIPCION)
                    listaTranscripcion.scrollToItem(primerSegmentoSinFiltro + i)
                }
            }
        }
    }
    // Si se abrió desde una Mención, se la atiende apenas la Reunión está lista (Transcripción y, si hay, reproductor).
    val listaParaMencion = transcripcion != null && (reunion.rutaGrabacion == null || reproduccion.reproductor != null)
    LaunchedEffect(mencionInicial, listaParaMencion) {
        if (mencionInicial != null && listaParaMencion) {
            if (reunion.rutaGrabacion != null) reproduccion.sonarDesde(mencionInicial.inicioAudio.toMillis().toInt()) else tocarMencion(mencionInicial)
            onMencionAtendida()
        }
    }
    val filaSonando = segmentoSonando?.let { s -> visibles.indexOfLast { it.index <= s }.takeIf { it >= 0 } }
    LaunchedEffect(filaSonando, siguiendo, enTranscripcion) {
        if (enTranscripcion && siguiendo && filaSonando != null) listaTranscripcion.animateScrollToItem(primerSegmento + filaSonando)
    }
    // El Resumen es lo primero de su pestaña: no hay aviso, error ni pasos antes.
    val empiezaConPapeles = resumen != null && hayTranscripcion && !avisoGrabacionBorrada && !reunion.rehaceElResumen(resumen) &&
        reunion.estado != EstadoReunion.CON_ERROR && reunion.estado != EstadoReunion.SIN_TRANSCRIBIR && !reunion.estado.procesando()
    // Procesando o sin transcribir, lo primero también es un papel.
    val empiezaConEstado = !avisoGrabacionBorrada && !reunion.rehaceElResumen(resumen) &&
        (reunion.estado == EstadoReunion.SIN_TRANSCRIBIR || reunion.estado.procesando())
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            reunion.titulo?.let { conNombres(it, nombres) } ?: stringResource(R.string.reunion_sin_titulo),
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.clickable { editandoTitulo = true },
                        )
                        // Fecha, duración y costo: siempre visibles bajo el título.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val costo = estadisticas.totalDolares?.let { formatoDolares(it) }
                            Text(
                                listOfNotNull(
                                    stringResource(
                                        R.string.reunion_meta,
                                        formatoDia(reunion.inicio),
                                        formatoHora(reunion.inicio),
                                        formatoDuracion(reunion.duracion),
                                    ),
                                    costo,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colores.tinta2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            ChipEstado(reunion.estado, Modifier.padding(start = 8.dp), brillo = reunion.rehaceElResumen(resumen))
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                actions = {
                    if (resumen != null) {
                        val contexto = LocalContext.current
                        val titulo = stringResource(R.string.compartir_resumen)
                        val textos = textosParaCompartir()
                        IconButton(onClick = { compartir(contexto, titulo, textoParaCompartir(reunion, resumen, textos, nombres)) }) {
                            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.compartir))
                        }
                    }
                    Box {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.mas_opciones))
                        }
                        DropdownMenu(
                            expanded = menuAbierto,
                            onDismissRequest = { menuAbierto = false },
                            containerColor = colores.fondo,
                        ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cambiar_titulo)) },
                                onClick = {
                                    menuAbierto = false
                                    editandoTitulo = true
                                },
                            )
                            if (avisoDeRehacer != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.rehacer_resumen)) },
                                    onClick = {
                                        menuAbierto = false
                                        rehaciendo = true
                                    },
                                )
                            }
                            if (avisoDeTranscribirEnLaNube != null) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.transcribir_en_la_nube)) },
                                    onClick = {
                                        menuAbierto = false
                                        pasandoALaNube = true
                                    },
                                )
                            }
                            if (puedeBorrarGrabacion) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.borrar_grabacion)) },
                                    onClick = {
                                        menuAbierto = false
                                        confirmar = Borrado.GRABACION
                                    },
                                )
                            }
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.borrar_reunion)) },
                                onClick = {
                                    menuAbierto = false
                                    confirmar = Borrado.REUNION
                                },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        bottomBar = {
            reunion.rutaGrabacion?.let {
                Reproductor(reproduccion, it)
            }
        },
    ) { padding ->
      val volverAlAudio = enTranscripcion && sonando && !siguiendo && segmentoSonando != null
      Box(Modifier.fillMaxSize().padding(padding)) {
        Column(Modifier.fillMaxSize()) {
        // Las pestañas quedan fuera de las listas: fijas arriba mientras el contenido se desplaza.
        if (hayTranscripcion) Box(Modifier.padding(horizontal = 20.dp)) {
            Pestanas(pestana, { paginas.currentPage + paginas.currentPageOffsetFraction }) { alcance.launch { paginas.animateScrollToPage(it) } }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        // Deslizar a los lados cambia de pestaña. El reproductor está fuera, en la barra de abajo,
        // así que su barra de avance no compite con este gesto.
        HorizontalPager(
            state = paginas,
            modifier = Modifier.fillMaxSize(),
            userScrollEnabled = hayTranscripcion,
            verticalAlignment = Alignment.Top,
            key = { it },
        ) { pagina ->
        val enPaginaTranscripcion = hayTranscripcion && pagina == PESTANA_TRANSCRIPCION
        val vista = remember { VistaDeLaLista() }
        LazyColumn(
            Modifier.fillMaxSize().onPlaced { vista.coordenadas = it }.then(if (enPaginaTranscripcion) Modifier.nestedScroll(dejarDeSeguir) else Modifier),
            state = if (enPaginaTranscripcion) listaTranscripcion else listaResumen,
            // Abajo, 16 dp antes del reproductor o de la barra de gestos. Si está «Volver al audio», también
            // su lugar, para que no tape el último Segmento.
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                // El primer papel sale de abajo del borde rasgado del header; lo demás empieza después de él.
                top = if (!enPaginaTranscripcion && (empiezaConPapeles || empiezaConEstado)) 0.dp else ALTO_BORDE_RASGADO + 4.dp,
                bottom = if (volverAlAudio && pagina == PESTANA_TRANSCRIPCION) 88.dp else 16.dp,
            ),
        ) {
            if (avisoGrabacionBorrada) item {
                Aviso(R.drawable.ic_info, stringResource(R.string.grabacion_borrada_aviso))
                Spacer(Modifier.height(16.dp))
            }
            // Con filtro, los chips ya dicen quiénes hablan: la cabecera queda vacía, pero conserva su lugar en la cuenta de ítems.
            if (enPaginaTranscripcion) item {
                if (!conFiltro) CabeceraDeTranscripcion(transcripcion.orEmpty(), nombres, conHablantes = !reunion.enElTelefono)
            }
            if (enPaginaTranscripcion && conFiltro) item {
                FiltroDePersonas(personas, nombres, filtroActivo) { elegida ->
                    filtro = elegida
                    // Sin seguir al audio, la lista muestra desde el primer Segmento de la persona.
                    if (!siguiendo) alcance.launch { listaTranscripcion.scrollToItem(primerSegmento - 1) }
                }
            }
            val error = reunion.error
            if (!enPaginaTranscripcion) when {
                reunion.estado == EstadoReunion.CON_ERROR && error != null -> {
                    item { ConError(reunion, error, transcripcion, onAjustes, onReintentar, onTranscribirEnLaNube = { pasandoALaNube = true }) }
                    // Si falló un Resumen nuevo, el viejo sigue ahí.
                    if (resumen != null) item {
                        Spacer(Modifier.height(20.dp))
                        PartesDelResumen(vista, resumen, nombres, onMarcarTarea, primeroRasgado = true)
                    }
                }
                reunion.rehaceElResumen(resumen) -> {
                    item {
                        Aviso(R.drawable.ic_info, stringResource(R.string.rehaciendo_resumen), brillo = true)
                        Spacer(Modifier.height(8.dp))
                    }
                    item { PartesDelResumen(vista, checkNotNull(resumen), nombres, onMarcarTarea, primeroRasgado = true) }
                }
                reunion.estado == EstadoReunion.SIN_TRANSCRIBIR -> item { SinTranscribir(onTranscribir, bajoElHeader = empiezaConEstado) }
                reunion.estado.procesando() -> item { Procesando(reunion, transcripcion, avance, descargaDelModelo, bajoElHeader = empiezaConEstado) }
                transcripcion == null -> item { TextoSuelto(stringResource(R.string.reunion_sin_procesar)) }
                transcripcion.isEmpty() -> item { Aviso(R.drawable.ic_mic_off, stringResource(R.string.transcripcion_vacia)) }
                resumen != null -> item {
                    // Con Grabación, el chip se ve siempre; suena si el reproductor está listo. Sin ella, lleva a la frase en la Transcripción.
                    val escucha = EscuchaDeMenciones(
                        suena = { m -> conAudio && m.suenaEn(Duration.ofMillis(posicionMs.toLong()), sonando, transcripcion) },
                        onTocar = tocarMencion,
                        conAudio = conAudio,
                    )
                    PartesDelResumen(vista, resumen, nombres, onMarcarTarea, escucha, primeroRasgado = !empiezaConPapeles)
                }
            }
            // La Transcripción tiene su pestaña, también mientras se resume o si falló el Resumen.
            if (transcripcion != null && enPaginaTranscripcion) {
                items(visibles, key = { it.index }) { (i, segmento) ->
                    FilaSegmento(
                        segmento,
                        nombres,
                        sinHablantes = reunion.enElTelefono,
                        resaltado = i == segmentoSonando || i == mencionada,
                        onNombrar = { nombrando = segmento.hablante },
                        onEscuchar = {
                            // El audio salta al Segmento y la lista vuelve a seguirlo.
                            siguiendo = true
                            mencionada = null
                            reproduccion.sonarDesde(segmento.inicioEnMs())
                        },
                    )
                }
            }
            // Estadísticas queda plegada al final, en las dos pestañas.
            item { SeccionEstadisticas(estadisticas) }
        }
        }
        // El header termina como una hoja cortada. Su sombra crece en los primeros 60 dp de desplazamiento.
        BordeDelHeader(
            desplazado = {
                val lista = if (paginas.currentPage == PESTANA_TRANSCRIPCION) listaTranscripcion else listaResumen
                if (lista.firstVisibleItemIndex > 0) 1f else (lista.firstVisibleItemScrollOffset / crecimientoDeSombra).coerceIn(0f, 1f)
            },
        )
        }
        }
        if (volverAlAudio) {
            Button(
                onClick = { siguiendo = true },
                colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = colores.fondo),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                    .volumen(ButtonDefaults.shape, colores.tinta, enTinta = true, altura = 3.dp).heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.volver_al_audio), style = MaterialTheme.typography.labelLarge) }
        }
      }
    }

    if (editandoTitulo) {
        TituloDialog(
            actual = reunion.titulo ?: tituloPropuesto(reunion),
            onGuardar = {
                editandoTitulo = false
                onCambiarTitulo(it)
            },
            onCancelar = { editandoTitulo = false },
        )
    }
    nombrando?.let { hablante ->
        val suyos = transcripcion.orEmpty().filter { it.hablante == hablante }
        NombreHablanteHoja(
            hablante = hablante,
            nombres = nombres,
            ejemplo = suyos.firstOrNull()?.texto?.let { if (it.length > 60) it.take(60).trimEnd() + "…" else it }.orEmpty(),
            frases = suyos.size,
            opciones = nombresParaElegir,
            voces = vocesDe(hablante, nombres).size,
            onGuardar = { nombre, todasSusVoces ->
                nombrando = null
                onNombrarHablante(hablante, nombre, todasSusVoces)
            },
            onCancelar = { nombrando = null },
        )
    }

    if (rehaciendo && avisoDeRehacer != null) RehacerResumenDialog(
        aviso = avisoDeRehacer,
        onRehacer = {
            rehaciendo = false
            onRehacerResumen()
        },
        onCancelar = { rehaciendo = false },
    )

    if (pasandoALaNube && avisoDeTranscribirEnLaNube != null) TranscribirEnLaNubeDialog(
        aviso = avisoDeTranscribirEnLaNube,
        onTranscribir = {
            pasandoALaNube = false
            onTranscribirEnLaNube()
        },
        onCancelar = { pasandoALaNube = false },
    )

    when (confirmar) {
        Borrado.GRABACION -> BorrarGrabacionDialog(
            onBorrar = {
                confirmar = null
                onBorrarGrabacion()
            },
            onCancelar = { confirmar = null },
        )
        Borrado.REUNION -> BorrarReunionDialog(
            onBorrar = {
                confirmar = null
                onBorrarReunion()
            },
            onCancelar = { confirmar = null },
        )
        null -> Unit
    }
}

/** Qué pidió borrar el usuario, mientras se espera que lo confirme. */
private enum class Borrado { GRABACION, REUNION }

/** Abre el menú de compartir de Android con el [texto] plano. */
private fun compartir(contexto: Context, titulo: String, texto: String) {
    val envio = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, texto)
    }
    contexto.startActivity(Intent.createChooser(envio, titulo))
}

@Composable
private fun TextoSuelto(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta2)
}

/** Los tres pasos del procesamiento: hechos con círculo relleno, el que corre con anillo, pendientes vacíos. */
@Composable
private fun Pasos(reunion: Reunion, transcripcion: List<Segmento>?, avance: AvanceDePaso? = null, descarga: EstadoDelModelo.Descargando? = null) {
    val error = reunion.error.takeIf { reunion.estado == EstadoReunion.CON_ERROR }
    val pasos = pasosDeProcesamiento(reunion.estado, error, transcrita = transcripcion != null)
    val esperando = reunion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO
    val primeroPendiente = pasos.indexOfFirst { it.estado == EstadoPaso.PENDIENTE }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        pasos.forEachIndexed { indice, p ->
            val esperaAqui = esperando && indice == primeroPendiente
            val (titulo, texto) = when (p.paso) {
                PasoVisible.GRABACION -> if (p.estado == EstadoPaso.FALLO && error != null) {
                    tituloError(error) to detalleError(error)
                } else {
                    stringResource(R.string.paso_grabacion_guardada) to
                        stringResource(R.string.paso_grabacion_guardada_texto, formatoDuracion(reunion.duracion))
                }
                PasoVisible.TRANSCRIPCION -> when {
                    p.estado == EstadoPaso.HECHO -> stringResource(R.string.paso_transcripcion_lista) to
                        if (reunion.enElTelefono) "" else textoHablantes(transcripcion?.let(::cantidadHablantes) ?: 0)
                    p.estado == EstadoPaso.FALLO && error != null -> tituloError(error) to detalleError(error)
                    esperaAqui && descarga != null -> stringResource(R.string.paso_descargando_modelo) to
                        stringResource(if (descarga.esperandoWifi) R.string.paso_descargando_modelo_wifi else R.string.paso_descargando_modelo_texto)
                    esperaAqui -> stringResource(R.string.paso_esperando_internet) to
                        stringResource(R.string.paso_esperando_internet_texto)
                    else -> stringResource(R.string.paso_transcribiendo) to stringResource(R.string.paso_transcribiendo_texto)
                }
                PasoVisible.RESUMEN -> when {
                    p.estado == EstadoPaso.HECHO -> stringResource(R.string.paso_resumen_listo) to
                        stringResource(R.string.paso_resumiendo_texto)
                    p.estado == EstadoPaso.FALLO && error != null -> tituloError(error) to detalleError(error)
                    esperaAqui -> stringResource(R.string.paso_esperando_internet) to
                        stringResource(R.string.paso_esperando_internet_resumen)
                    else -> stringResource(R.string.paso_resumiendo) to stringResource(R.string.paso_resumiendo_texto)
                }
            }
            // El avance es del paso que corre ahora: Transcribir o Resumir.
            val fraccion = avance?.takeIf {
                p.estado == EstadoPaso.EN_CURSO && when (p.paso) {
                    PasoVisible.TRANSCRIPCION -> it.paso == PasoProcesamiento.TRANSCRIBIR
                    PasoVisible.RESUMEN -> it.paso == PasoProcesamiento.RESUMIR
                    PasoVisible.GRABACION -> false
                }
            }?.fraccion ?: descarga?.fraccion?.takeIf { esperaAqui && p.paso == PasoVisible.TRANSCRIPCION }
            val rotativos = if (p.estado == EstadoPaso.EN_CURSO && !esperaAqui) {
                when (p.paso) {
                    PasoVisible.TRANSCRIPCION -> faseDeEstado(PasoProcesamiento.TRANSCRIBIR, avance)
                    PasoVisible.RESUMEN -> faseDeEstado(PasoProcesamiento.RESUMIR, avance)
                    PasoVisible.GRABACION -> null
                }?.let(::mensajesDe)
            } else {
                null
            }
            val bajandoElModelo = esperaAqui && descarga != null && p.paso == PasoVisible.TRANSCRIPCION
            Paso(if (bajandoElModelo) EstadoPaso.EN_CURSO else p.estado, titulo, texto, fraccion, rotativos)
        }
    }
}

/** "4 Hablantes", "1 Hablante" o nada si no se oyó a nadie. */
@Composable
private fun textoHablantes(cantidad: Int): String = when (cantidad) {
    0 -> ""
    1 -> stringResource(R.string.un_hablante)
    else -> stringResource(R.string.n_hablantes, cantidad)
}

/** Pasos y la nota con ícono. [transcrita]: ya hay Transcripción guardada. */
@Composable
private fun Procesando(reunion: Reunion, transcripcion: List<Segmento>?, avance: AvanceDePaso?, descarga: EstadoDelModelo.Descargando?, bajoElHeader: Boolean) {
    val colores = Pizarra.colores
    Column {
        PapelDeEstado(bajoElHeader) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Trazo(colores.tareas, ancho = 34.dp, alto = 10.dp)
                Text(
                    stringResource(R.string.procesando_titulo),
                    style = MaterialTheme.typography.titleLarge,
                    color = colores.tareas,
                    modifier = Modifier.semantics { heading() },
                )
            }
            Spacer(Modifier.height(20.dp))
            Pasos(reunion, transcripcion, avance, descarga)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.procesando_aviso), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** Un papel azul que termina rasgado. Arriba sale de abajo del header; si hay un aviso antes, también está rasgado. */
@Composable
private fun PapelDeEstado(bajoElHeader: Boolean, contenido: @Composable () -> Unit) {
    Column(
        Modifier.sangrar(20.dp).fillMaxWidth()
            .papelSuelto(Pizarra.colores.fondoTareas, semilla = 52, rasgadoArriba = !bajoElHeader, pintado = avanceDeFranja(0))
            .padding(start = 20.dp, end = 20.dp, top = ALTO_BORDE_RASGADO + 20.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 16.dp),
    ) { contenido() }
}

/** Una Reunión Sin transcribir: cuánto cuesta transcribirla y el botón para pedirlo. No pregunta de nuevo. */
@Composable
private fun SinTranscribir(onTranscribir: () -> Unit, bajoElHeader: Boolean) {
    val colores = Pizarra.colores
    PapelDeEstado(bajoElHeader) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colores.tareas, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.sin_transcribir_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
        }
        Spacer(Modifier.height(16.dp))
        BotonDeTinta(stringResource(R.string.transcribir), onTranscribir)
    }
}

/** Las cuatro partes del Resumen, en el orden del texto compartido: un papel rasgado por parte, apilados. Una parte vacía lo dice. */
@Composable
private fun PartesDelResumen(
    vista: VistaDeLaLista,
    guardado: Resumen,
    nombres: Map<Int, String>,
    onMarcarTarea: (Int, Tarea, Boolean) -> Unit,
    escucha: EscuchaDeMenciones? = null,
    primeroRasgado: Boolean,
) {
    val resumen = guardado.conNombres(nombres)
    val colores = Pizarra.colores
    PapelesApilados(
        vista,
        listOf(
            parte(0, stringResource(R.string.resumen_temas), colores.temas, colores.fondoTemas, resumen.temas.size) {
                resumen.temas.forEachIndexed { i, tema -> FilaDePunto(i, tema, tinta = colores.temas) }
            },
            parte(1, stringResource(R.string.resumen_decisiones), colores.decisiones, colores.fondoDecisiones, resumen.decisiones.size) {
                // Cada parte empieza por otra viñeta, para que no se repita el mismo orden.
                resumen.decisiones.forEachIndexed { i, punto -> FilaDePunto(i + 2, punto.texto, punto.mencion, colores.decisiones, escucha) }
            },
            parte(2, stringResource(R.string.resumen_tareas), colores.tareas, colores.fondoTareas, resumen.tareas.size) {
                // El imán sale del responsable guardado ("Hablante 2"); el texto, con su nombre.
                guardado.tareas.zip(resumen.tareas).forEachIndexed { i, (original, conNombre) ->
                    FilaTarea(i, original, conNombre, nombres, escucha) { onMarcarTarea(i, original, it) }
                }
            },
            parte(3, stringResource(R.string.resumen_pendientes), colores.pendientes, colores.fondoPendientes, resumen.pendientes.size) {
                resumen.pendientes.forEachIndexed { i, punto -> FilaDePunto(i + 4, punto.texto, punto.mencion, colores.pendientes, escucha) }
            },
        ),
        Modifier.sangrar(20.dp),
        primeroRasgado,
    )
}

/** Una parte del Resumen en su papel. Título con su trazo y la cuenta a la derecha; abajo, su contenido o que no hay nada. */
private fun parte(orden: Int, nombre: String, tinta: Color, fondo: Color, cuenta: Int, contenido: @Composable () -> Unit) = Papel(
    color = fondo,
    titulo = {
        // El primero deja lugar al borde rasgado del header, que cuelga sobre él.
        Row(
            Modifier.padding(start = 20.dp, end = 20.dp, top = if (orden == 0) 34.dp else 12.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Trazo(tinta, ancho = 34.dp, alto = 10.dp)
            Spacer(Modifier.width(12.dp))
            Text(
                nombre,
                style = MaterialTheme.typography.titleLarge,
                color = tinta,
                modifier = Modifier.weight(1f),
            )
            Text(cuenta.toString(), style = MaterialTheme.typography.labelLarge, color = tinta)
        }
    },
    cuerpo = {
        // Abajo queda lugar para el borde del papel siguiente.
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 34.dp)) {
            if (cuenta == 0) {
                Text(
                    stringResource(R.string.resumen_parte_vacia, nombre),
                    style = MaterialTheme.typography.bodyLarge,
                    color = Pizarra.colores.tinta2,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
            } else {
                contenido()
            }
        }
    },
)

/** Un Tema, una Decisión o un Pendiente: su viñeta con la [tinta] de la parte, el texto y, si tiene Mención, su chip al final de la última línea. */
@Composable
private fun FilaDePunto(orden: Int, texto: String, mencion: Mencion? = null, tinta: Color, escucha: EscuchaDeMenciones? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        // Centrada con las minúsculas del primer renglón, también con letra grande.
        val sobreLaBase = with(LocalDensity.current) { 4.5.sp.roundToPx() }
        Vineta(tinta, orden, Modifier.alignBy { it.measuredHeight / 2 + sobreLaBase })
        TextoConMencion(
            texto, mencion, tinta, escucha,
            estilo = MaterialTheme.typography.bodyLarge,
            color = Pizarra.colores.tinta,
            modifier = Modifier.weight(1f).alignByBaseline().padding(vertical = 8.dp),
        )
    }
}

/**
 * Una Tarea: casilla, imán del responsable (solo si se dijo), "Carlos · el viernes" y, debajo, la descripción.
 * Hecha, va tachada. [original] es la Tarea guardada, con "Hablante N"; [tarea], la misma con los nombres puestos.
 */
@Composable
private fun FilaTarea(orden: Int, original: Tarea, tarea: Tarea, nombres: Map<Int, String>, escucha: EscuchaDeMenciones?, onCambio: (Boolean) -> Unit) {
    val colores = Pizarra.colores
    val tachado by avanceDelTachado(tarea.hecha)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        CasillaDeFila(tarea.hecha, colores.tareas, orden = orden, onCambio = onCambio)
        val numero = hablanteDeResponsable(original.responsable)
        if (tarea.responsable != null) {
            Box(Modifier.padding(top = 12.dp, end = 10.dp)) {
                if (numero != null) {
                    Iman(numero, nombres)
                } else {
                    Box(Modifier.size(26.dp).planoConSombra(CircleShape, colores.tareas), contentAlignment = Alignment.Center) {
                        Text(tarea.responsable.first().uppercase(), style = MaterialTheme.typography.labelMedium, color = colores.inicialIman)
                    }
                }
            }
        }
        val detalle = listOfNotNull(tarea.responsable, tarea.fecha).joinToString(" · ")
        // El primer renglón, sea el detalle o la descripción, va centrado con la casilla y el imán.
        Column(Modifier.weight(1f).padding(top = if (detalle.isNotEmpty()) 15.dp else 12.dp, bottom = 12.dp)) {
            // Quién y cuándo van arriba, al lado del imán: abajo quedaban sueltos bajo el chip de la hora.
            if (detalle.isNotEmpty()) {
                Text(detalle, style = MaterialTheme.typography.labelMedium, color = colores.tinta2)
                Spacer(Modifier.height(4.dp))
            }
            TextoConMencion(
                tarea.descripcion, original.mencion, colores.tareas, escucha,
                estilo = MaterialTheme.typography.bodyLarge,
                color = if (tarea.hecha) colores.tinta2 else colores.tinta,
                tachado = tachado,
            )
        }
    }
}

/** Un aviso con ícono, en el lugar del contenido que falta. */
@Composable
private fun Aviso(icono: Int, texto: String, brillo: Boolean = false) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icono), contentDescription = null, tint = colores.tinta2)
        Spacer(Modifier.width(12.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2, modifier = Modifier.brillo(brillo))
    }
}

/** Arriba de la Transcripción: "Todos" y un chip por persona. Elegir una deja ver solo lo que dijo. */
@Composable
private fun FiltroDePersonas(personas: List<Persona>, nombres: Map<Int, String>, elegida: Int?, onElegir: (Int?) -> Unit) {
    // De borde a borde: un chip que no entra se corta en el borde de la pantalla, no antes.
    LazyRow(
        Modifier.sangrar(20.dp).fillMaxWidth().selectableGroup().padding(bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "todos") { ChipParaElegir(stringResource(R.string.transcripcion_todos), elegida == null, onClick = { onElegir(null) }) }
        items(personas, key = { it.hablante }) { persona ->
            ChipParaElegir(persona.nombre, elegida == persona.hablante, onClick = { onElegir(persona.hablante) }) {
                Iman(persona.hablante, nombres, tamano = 20.dp)
            }
        }
    }
}

/** La línea sobre la Transcripción: "12:40 – 15:10" y quiénes hablan. */
@Composable
private fun CabeceraDeTranscripcion(transcripcion: List<Segmento>, nombres: Map<Int, String>, conHablantes: Boolean) {
    val cabecera = cabeceraTranscripcion(transcripcion, nombres) ?: return
    val colores = Pizarra.colores
    Row(
        Modifier.fillMaxWidth().background(colores.riel, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            formatoDuracion(cabecera.desde) + " – " + formatoDuracion(cabecera.hasta),
            style = MaterialTheme.typography.labelMedium,
            color = colores.tinta2,
        )
        if (conHablantes) {
            Spacer(Modifier.width(12.dp))
            Text(cabecera.hablantes.joinToString(", "), style = MaterialTheme.typography.labelMedium, color = colores.tinta, textAlign = TextAlign.End)
        }
    }
    Spacer(Modifier.height(8.dp))
}

private val TIPOS_REVISAR_CLAVE = setOf(TipoFallo.FALTA_CLAVE, TipoFallo.CLAVE_INVALIDA)

/** Los pasos, con el que falló, y la caja de error con la acción útil: Ir a Ajustes y/o Reintentar. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConError(
    reunion: Reunion,
    error: ErrorProcesamiento,
    transcripcion: List<Segmento>?,
    onAjustes: () -> Unit,
    onReintentar: () -> Unit,
    onTranscribirEnLaNube: () -> Unit,
) {
    val colores = Pizarra.colores
    val deClave = error.esDeClave()
    val acciones = error.acciones()
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Pasos(reunion, transcripcion)
        Row(
            Modifier.sangrar(20.dp).fillMaxWidth()
                .papelSuelto(MaterialTheme.colorScheme.errorContainer, semilla = 54, pintado = avanceDeFranja(0))
                .padding(start = 20.dp, end = 20.dp, top = ARRIBA_DE_PAPEL_SUELTO + 20.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painterResource(if (deClave) R.drawable.ic_key_off else R.drawable.ic_error),
                contentDescription = null,
                tint = colores.pendientes,
                modifier = Modifier.size(24.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    if (deClave && error.tipo in TIPOS_REVISAR_CLAVE) stringResource(R.string.error_revisar_clave, error.paso.servicio()) else detalleError(error),
                    style = MaterialTheme.typography.titleMedium,
                    color = colores.pendientes,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(
                        when {
                            AccionDeError.REINTENTAR !in acciones && !deClave -> R.string.error_audio_muy_grande_texto
                            error.tipo == TipoFallo.FALTA_CLAVE -> R.string.error_falta_clave_texto
                            AccionDeError.TRANSCRIBIR_EN_LA_NUBE in acciones -> R.string.error_en_el_telefono_texto
                            error.paso == PasoProcesamiento.RESUMIR -> R.string.error_reintentar_resumen_texto
                            error.tipo == TipoFallo.SIN_CREDITOS || error.tipo == TipoFallo.SIN_PERMISO -> R.string.error_arreglado_texto
                            deClave -> R.string.error_revisar_clave_texto
                            else -> R.string.error_reintentar_texto
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta,
                )
                if (acciones.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    // Con letra grande, el segundo botón pasa abajo.
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        acciones.forEachIndexed { indice, accion ->
                            val (texto, alTocar) = when (accion) {
                                AccionDeError.IR_A_AJUSTES -> stringResource(R.string.ir_a_ajustes) to onAjustes
                                AccionDeError.REINTENTAR -> stringResource(R.string.reintentar) to onReintentar
                                AccionDeError.TRANSCRIBIR_EN_LA_NUBE -> stringResource(R.string.transcribir_en_la_nube) to onTranscribirEnLaNube
                            }
                            if (indice == 0) BotonDeTinta(texto, alTocar) else BotonPlano(texto, alTocar)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Marcador de paso, círculo de 32 dp con borde de 2 dp: hecho = relleno con tilde; en curso = anillo de progreso;
 * pendiente = vacío; fallo = relleno rojo.
 * [fraccion]: cuánto se estima que avanzó el paso en curso, de 0 a 1. Sin dato, el anillo muestra un cuarto fijo.
 */
@Composable
private fun Paso(estado: EstadoPaso, titulo: String, texto: String, fraccion: Float? = null, mensajes: List<String>? = null) {
    val colores = Pizarra.colores
    // Entre dos avisos (cada medio segundo) el anillo crece parejo, sin saltos.
    val barrido by animateFloatAsState(
        targetValue = (fraccion ?: 0.25f) * 360f,
        animationSpec = tween(durationMillis = 500, easing = LinearEasing),
        label = "avance del paso",
    )
    val porcentaje = fraccion?.let { (it * 100).toInt() }
    val descripcionAvance = porcentaje?.let { stringResource(R.string.paso_avance, it) }
    val tintaTitulo = when (estado) {
        EstadoPaso.FALLO -> colores.pendientes
        EstadoPaso.PENDIENTE -> colores.tinta2
        else -> colores.tinta
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).graphicsLayer {
                alpha = if (estado == EstadoPaso.PENDIENTE) 0.55f else 1f
                // Sin capa aparte, que cortaría la sombra.
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
                .then(if (estado == EstadoPaso.FALLO) Modifier.planoConSombra(CircleShape, colores.pendientes) else Modifier.volumen(CircleShape, colores.riel)),
            contentAlignment = Alignment.Center,
        ) {
            when (estado) {
                EstadoPaso.HECHO -> Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colores.decisiones, modifier = Modifier.size(22.dp))
                EstadoPaso.FALLO -> Icon(painterResource(R.drawable.ic_priority_high), contentDescription = null, tint = colores.sobrePendientes, modifier = Modifier.size(22.dp))
                EstadoPaso.EN_CURSO -> Canvas(
                    Modifier.size(24.dp).then(
                        if (fraccion != null && descripcionAvance != null) {
                            Modifier.semantics {
                                progressBarRangeInfo = ProgressBarRangeInfo(fraccion, 0f..1f)
                                stateDescription = descripcionAvance
                            }
                        } else {
                            Modifier
                        },
                    ),
                ) {
                    val trazo = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    val lado = size.width - trazo.width
                    val esquina = Offset(trazo.width / 2, trazo.width / 2)
                    drawArc(colores.divisor, 0f, 360f, false, esquina, Size(lado, lado), style = trazo)
                    drawArc(colores.tinta, -90f, barrido, false, esquina, Size(lado, lado), style = trazo)
                }
                EstadoPaso.PENDIENTE -> Unit
            }
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = tintaTitulo)
            if (mensajes != null && estado == EstadoPaso.EN_CURSO) {
                EstadoRotativo(mensajes)
            } else if (texto.isNotEmpty()) {
                Text(texto, style = MaterialTheme.typography.bodyMedium, color = if (estado == EstadoPaso.FALLO) colores.pendientes else colores.tinta2)
            }
        }
    }
}

/**
 * Un segmento: imán del Hablante con su inicial, su nombre (o "Hablante N"), "Ponerle nombre"
 * solo si todavía no tiene, la hora y el texto.
 */
@Composable
private fun FilaSegmento(
    segmento: Segmento,
    nombres: Map<Int, String>,
    sinHablantes: Boolean,
    resaltado: Boolean,
    onNombrar: () -> Unit,
    onEscuchar: () -> Unit,
) {
    val colores = Pizarra.colores
    val nombre = nombres[segmento.hablante]
    val textoCambiar = stringResource(R.string.cambiar_nombre) + ": " + nombre.orEmpty()
    if (sinHablantes) {
        FilaSegmentoSinHablante(segmento, resaltado, onEscuchar)
        return
    }
    Row(
        Modifier
            .sangrar(20.dp)
            .fillMaxWidth()
            .background(fondoDeSegmento(resaltado))
            .semantics { selected = resaltado }
            .clickable(onClickLabel = stringResource(R.string.escuchar_desde_aqui), role = Role.Button, onClick = onEscuchar)
            .heightIn(min = 48.dp)
            .padding(top = 2.dp, bottom = 10.dp, start = 20.dp, end = 20.dp),
    ) {
        // Centrado con la fila del nombre, que mide 48 dp por su área táctil.
        Iman(segmento.hablante, nombres, Modifier.padding(top = 11.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // El nombre se achica o pasa de renglón antes que la hora, que va siempre entera.
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    if (nombre != null) {
                        // Tocar el nombre lo cambia. Al guardar, cambia en toda la Reunión.
                        TextButton(
                            onClick = onNombrar,
                            modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = textoCambiar },
                            contentPadding = PaddingValues(horizontal = 4.dp),
                        ) {
                            Text(nombre, style = MaterialTheme.typography.labelLarge, color = colores.tinta)
                            Spacer(Modifier.width(4.dp))
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp), tint = colores.tinta2)
                        }
                    } else {
                        Text(
                            stringResource(R.string.hablante, segmento.hablante),
                            style = MaterialTheme.typography.labelLarge,
                            color = colores.tinta,
                        )
                    }
                    if (nombre == null) {
                        TextButton(onClick = onNombrar, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp), tint = colores.tareas)
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.ponerle_nombre), style = MaterialTheme.typography.labelMedium, color = colores.tareas)
                        }
                    }
                }
                Text(
                    formatoDuracion(segmento.inicio),
                    style = MaterialTheme.typography.labelMedium,
                    color = colores.tinta2,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(segmento.texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
        }
    }
}

/** La frase que suena va en amarillo, de borde a borde, como marcada con resaltador. El color pasa de una a otra con suavidad. */
@Composable
private fun fondoDeSegmento(resaltado: Boolean): Color {
    val amarillo = Pizarra.colores.fondoTemas
    return animateColorAsState(if (resaltado) amarillo else amarillo.copy(alpha = 0f), tween(300), label = "resaltado").value
}

/** Un segmento de una Transcripción en el teléfono: una sola voz, sin rótulo de Hablante ni forma de ponerle nombre. Solo la hora y el texto. */
@Composable
private fun FilaSegmentoSinHablante(segmento: Segmento, resaltado: Boolean, onEscuchar: () -> Unit) {
    val colores = Pizarra.colores
    Column(
        Modifier
            .sangrar(20.dp)
            .fillMaxWidth()
            .background(fondoDeSegmento(resaltado))
            .semantics { selected = resaltado }
            .clickable(onClickLabel = stringResource(R.string.escuchar_desde_aqui), role = Role.Button, onClick = onEscuchar)
            .heightIn(min = 48.dp)
            .padding(vertical = 10.dp, horizontal = 20.dp),
    ) {
        Text(formatoDuracion(segmento.inicio), style = MaterialTheme.typography.labelMedium, color = colores.tinta2)
        Spacer(Modifier.height(2.dp))
        Text(segmento.texto, style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
    }
}

private const val PESTANA_RESUMEN = 0
private const val PESTANA_TRANSCRIPCION = 1

/**
 * Pestañas Resumen / Transcripción: áreas de 52 dp, sin divisor. El trazo de 64×7 dp marca la activa
 * y acompaña al dedo mientras se desliza la página. [posicion] va de 0 a 1 entre las dos pestañas.
 */
@Composable
private fun Pestanas(seleccionada: Int, posicion: () -> Float, onElegir: (Int) -> Unit) {
    val colores = Pizarra.colores
    val titulos = listOf(R.string.pestana_resumen, R.string.transcripcion_titulo)
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().selectableGroup()) {
            titulos.forEachIndexed { i, titulo ->
                val activa = i == seleccionada
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .selectable(selected = activa, role = Role.Tab, onClick = { onElegir(i) })
                        .padding(bottom = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(titulo),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (activa) colores.tinta else colores.tinta2,
                    )
                }
            }
        }
        // Mide lo mismo que una pestaña: correrlo su propio ancho lo lleva a la siguiente.
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(1f / titulos.size)
                .graphicsLayer { translationX = size.width * posicion() }
                .padding(bottom = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Trazo(colores.tinta, ancho = 64.dp, alto = 7.dp)
        }
    }
}

/** Reproductor fijo abajo: Reproducir o Pausar, barra de avance y "12:40 / 47:12". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Reproductor(reproduccion: Reproduccion, ruta: String) {
    val colores = Pizarra.colores
    // Abre la Grabación si no estaba abierta. Al volver de Ajustes sigue la misma, donde iba.
    remember(ruta) { reproduccion.abrir(ruta) }
    val reproductor = reproduccion.reproductor
    val sonando = reproduccion.sonando
    val posicion = reproduccion.posicion
    val total = reproduccion.total
    LaunchedEffect(sonando) {
        while (sonando) {
            reproduccion.actualizarPosicion()
            delay(250)
        }
    }

    Column(Modifier.fillMaxWidth().background(colores.riel).navigationBarsPadding()) {
        HorizontalDivider(color = colores.divisor)
        if (reproductor == null) {
            Text(
                stringResource(R.string.reproductor_error),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            )
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val fuente = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .size(48.dp)
                    .hundir(fuente)
                    .volumen(CircleShape, colores.tinta, enTinta = true, altura = 3.dp)
                    .clip(CircleShape)
                    .clickable(fuente, ripple(), role = Role.Button, onClickLabel = stringResource(if (sonando) R.string.pausar else R.string.reproducir)) {
                        reproduccion.alternar()
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (sonando) R.drawable.ic_pause else R.drawable.ic_play),
                    contentDescription = stringResource(if (sonando) R.string.pausar else R.string.reproducir),
                    tint = colores.fondo,
                )
            }
            Spacer(Modifier.width(12.dp))
            // Barra de 4 dp con pulgar redondo de 16 dp.
            Slider(
                value = if (total > 0) posicion.toFloat() / total else 0f,
                onValueChange = { fraccion -> reproduccion.ir((fraccion * total).toInt()) },
                thumb = { Box(Modifier.size(16.dp).background(colores.tinta, CircleShape)) },
                track = { estado ->
                    Box(Modifier.fillMaxWidth().height(4.dp).background(colores.divisor, RoundedCornerShape(2.dp))) {
                        Box(
                            Modifier
                                .fillMaxWidth(estado.value.coerceIn(0f, 1f))
                                .height(4.dp)
                                .background(colores.tinta, RoundedCornerShape(2.dp)),
                        )
                    }
                },
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                stringResource(
                    R.string.reproductor_tiempo,
                    formatoDuracion(Duration.ofMillis(posicion.toLong())),
                    formatoDuracion(Duration.ofMillis(total.toLong())),
                ),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
            )
        }
    }
}

/** Los textos fijos del Resumen compartido, desde strings.xml. */
@Composable
private fun textosParaCompartir(): TextosParaCompartir {
    val vacia = stringResource(R.string.compartir_parte_vacia)
    return TextosParaCompartir(
        sinTitulo = stringResource(R.string.reunion_sin_titulo),
        temas = stringResource(R.string.resumen_temas),
        decisiones = stringResource(R.string.resumen_decisiones),
        tareas = stringResource(R.string.resumen_tareas),
        pendientes = stringResource(R.string.resumen_pendientes),
        parteVacia = { parte -> vacia.format(parte) },
    )
}
