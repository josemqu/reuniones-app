package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.AvanceDeAudios
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.DiaDeMensajes
import app.reuniones.conversaciones.EstadoDeAudio
import app.reuniones.conversaciones.PALABRA_AUTOR
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.PermisoDeTranscribir
import app.reuniones.conversaciones.PersonaDeConversacion
import app.reuniones.conversaciones.falloUnReintento
import app.reuniones.conversaciones.sePuedeResumirSoloLosTextos
import app.reuniones.conversaciones.tareasQueSePierden
import app.reuniones.conversaciones.tienenTexto
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.conversaciones.nombres
import app.reuniones.conversaciones.personas
import app.reuniones.conversaciones.representanteDe
import app.reuniones.conversaciones.visibles
import app.reuniones.reuniones.vocesDe
import app.reuniones.ui.ChipParaElegir
import app.reuniones.ui.NombreHablanteHoja
import app.reuniones.conversaciones.porDia
import app.reuniones.conversaciones.textoVisible
import app.reuniones.reuniones.AccionDeError
import app.reuniones.reuniones.ErrorProcesamiento
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.Resumen
import app.reuniones.reuniones.Tarea
import app.reuniones.reuniones.TipoFallo
import app.reuniones.reuniones.acciones
import app.reuniones.reuniones.mensajesParaCompartir
import app.reuniones.reuniones.textoParaCompartir
import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ALTO_BORDE_RASGADO
import app.reuniones.ui.ARRIBA_DE_PAPEL_SUELTO
import app.reuniones.ui.BordeDelHeader
import app.reuniones.ui.BorrarAudiosDialog
import app.reuniones.ui.BorrarConversacionDialog
import app.reuniones.conversaciones.AvisoDeBorrarAudios
import app.reuniones.ui.reunion.Aviso
import app.reuniones.conversaciones.rehaceElResumen
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.EscuchaDeMenciones
import app.reuniones.ui.Pestanas
import app.reuniones.ui.TituloDialog
import app.reuniones.ui.Trazo
import app.reuniones.ui.VistaDeLaLista
import app.reuniones.ui.avanceDeFranja
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoDias
import app.reuniones.ui.formatoHora
import app.reuniones.ui.lista.Avance
import app.reuniones.ui.lista.ImanDeNumero
import app.reuniones.ui.lista.textoDeAvance
import app.reuniones.ui.lista.textoDeCuentas
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.procesando
import app.reuniones.ui.reunion.PapelDeEstado
import app.reuniones.ui.reunion.PartesDelResumen
import app.reuniones.ui.reunion.compartir
import app.reuniones.ui.reunion.copiar
import app.reuniones.ui.reunion.textosParaCompartir
import app.reuniones.ui.reunion.fondoDeSegmento
import app.reuniones.ui.sangrar
import app.reuniones.ui.theme.Pizarra
import app.reuniones.ui.volumen
import kotlinx.coroutines.launch

private const val PESTANA_RESUMEN = 0
private const val PESTANA_MENSAJES = 1
private val PESTANAS = listOf(R.string.pestana_resumen, R.string.pestana_mensajes)

/**
 * Una Conversación: sus datos y dos pestañas, Resumen y Mensajes.
 * Tocar una Mención del Resumen abre Mensajes en ese mensaje, marcado en amarillo, con «Volver al Resumen».
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversacionScreen(
    conversacion: Conversacion,
    mensajes: List<Mensaje>,
    resumen: Resumen?,
    onVolver: () -> Unit,
    onBorrar: () -> Unit,
    onAjustes: () -> Unit,
    onReintentar: () -> Unit,
    /** La Tarea es la que se ve en ese lugar: si mientras tanto cambió el Resumen, no se marca otra. */
    onMarcarTarea: (indice: Int, tarea: Tarea, hecha: Boolean) -> Unit,
    avance: AvanceDeAudios? = null,
    onCambiarTitulo: (String) -> Unit = {},
    /** Le pone nombre a un Autor: su número, el nombre (vacío, vuelve al de WhatsApp) y si cambia en todos los Autores de esa persona. */
    onNombrarAutor: (autor: Int, nombre: String, todasSusVoces: Boolean) -> Unit = { _, _, _ -> },
    /** Los nombres ya usados en otras Conversaciones y en Reuniones. */
    nombresParaElegir: List<String> = emptyList(),
    /** Las Estadísticas y los avisos de rehacer el Resumen y de transcribir en la nube. */
    complementos: ComplementosDeConversacion = ComplementosDeConversacion(),
    /** El permiso para transcribir los audios que faltan. Vacío (null) si no queda ninguno. */
    permisoDeAudios: PermisoDeTranscribir? = null,
    /** «Transcribir los audios», con la forma que se eligió en la ventana del permiso. */
    onTranscribirAudios: (FormaDeTranscripcion) -> Unit = {},
    /** «Resumir solo los textos»: el Resumen se escribe sin transcribir y la Conversación sigue Sin transcribir. */
    onResumirSoloLosTextos: () -> Unit = {},
    /** Cuánto lleva la descarga del Modelo, si la Conversación la espera. */
    descargaDelModelo: EstadoDelModelo.Descargando? = null,
    /** Lo que se pierde al borrar los audios. Vacío (null) si ahora no se puede: solo cuando la transcripción terminó. */
    avisoDeBorrarAudios: AvisoDeBorrarAudios? = null,
    /** «Borrar los audios», ya confirmado en la ventana. */
    onBorrarAudios: () -> Unit = {},
    /** «Transcribir en la nube» en el error de un fallo en el teléfono. */
) {
    val colores = Pizarra.colores
    var pidiendoPermisoDeAudios by rememberSaveable { mutableStateOf(false) }
    var menuAbierto by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }
    var borrandoAudios by remember { mutableStateOf(false) }
    var editandoTitulo by remember { mutableStateOf(false) }
    var pidiendo by remember { mutableStateOf<PedidoDeAviso?>(null) }
    // Con el Resumen en camino o listo, lo primero es el Resumen. Sin transcribir, lo que hay para leer son los mensajes.
    val paginas = rememberPagerState(
        initialPage = if (conversacion.estado == EstadoReunion.SIN_TRANSCRIBIR && resumen == null) PESTANA_MENSAJES else PESTANA_RESUMEN,
    ) { PESTANAS.size }
    val alcance = rememberCoroutineScope()
    // Cada pestaña guarda su propio desplazamiento.
    val listaResumen = rememberLazyListState()
    val listaMensajes = rememberLazyListState()
    val crecimientoDeSombra = with(LocalDensity.current) { 60.dp.toPx() }
    val conChip = conversacion.estado != EstadoReunion.LISTA
    // La barra de Material mide siempre lo mismo: esta crece con el chip y con la letra del teléfono.
    val altoDeLaBarra = with(LocalDensity.current) { 28.sp.toDp() + 20.sp.toDp() } + if (conChip) 48.dp else 16.dp
    // El mensaje al que llevó una Mención. Sigue marcado hasta volver al Resumen.
    var marcado by remember { mutableStateOf<Int?>(null) }
    // La persona que filtra «Mensajes»: su Autor representante. Si dos personas pasan a ser una, el filtro sigue en la que quedó.
    var filtroElegido by rememberSaveable { mutableStateOf<Int?>(null) }
    val personas = remember(conversacion.autores) { conversacion.autores.personas() }
    val filtro = filtroElegido?.let { conversacion.autores.representanteDe(it) }
    // Con una sola persona no hay nada que filtrar: no hay chips.
    val conChips = personas.size > 1
    val porNumero = remember(mensajes) { mensajes.associateBy { it.numero } }
    // El [marcado] se ve siempre, aunque el filtro lo oculte: una Mención a un mensaje oculto lo muestra igual.
    val visibles = remember(mensajes, conversacion.autores, filtro, marcado) { mensajes.visibles(conversacion.autores, filtro, marcado) }
    val elementos = remember(visibles) { elementosDe(visibles) }
    var nombrando by remember { mutableStateOf<Int?>(null) }
    val audios = LocalReproduccionDeAudios.current?.audios
    val escucha = remember(porNumero, audios, conversacion.autores, filtro, conChips) {
        EscuchaDeMenciones(
            suena = { false },
            onTocar = { mencion ->
                val numero = mencion.numeroDeMensaje
                // La lista como va a quedar con el mensaje marcado: el filtro puede esconderlo hasta ahora.
                val destino = elementosDe(mensajes.visibles(conversacion.autores, filtro, numero))
                val lugar = destino.indexOfFirst { it is Elemento.Uno && it.mensaje.numero == numero }
                if (lugar >= 0) {
                    marcado = numero
                    // Una Mención a un audio lo hace sonar desde el principio.
                    porNumero[numero]?.audio?.ruta?.let { audios?.sonarDesdeElPrincipio(numero, it) }
                    alcance.launch {
                        paginas.animateScrollToPage(PESTANA_MENSAJES)
                        // El día del mensaje queda arriba, para que se vea de qué día es. Los chips van antes de la lista.
                        listaMensajes.scrollToItem((lugar - 1).coerceAtLeast(0) + if (conChips) 1 else 0)
                    }
                }
            },
            // El chip dice la hora del mensaje y lleva a él. Si es un audio, además lo hace sonar.
            etiqueta = { mencion -> porNumero[mencion.numeroDeMensaje]?.let { formatoHora(it.fecha) } },
            icono = { if (porNumero[it.numeroDeMensaje]?.audio?.ruta != null) R.drawable.ic_play else R.drawable.ic_chat },
            accion = { if (porNumero[it.numeroDeMensaje]?.audio?.ruta != null) R.string.mencion_escuchar_audio else R.string.mencion_ver_mensaje },
        )
    }
    // Al volver al Resumen, con el botón o deslizando, el mensaje deja de estar marcado.
    LaunchedEffect(paginas.currentPage) { if (paginas.currentPage == PESTANA_RESUMEN) marcado = null }
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = {
                    // Se toca todo el bloque, no solo el renglón del título, que mide menos de 48 dp.
                    Column(
                        Modifier.clickable(onClickLabel = stringResource(R.string.cambiar_titulo), role = Role.Button) { editandoTitulo = true }
                            .heightIn(min = 48.dp),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            conversacion.titulo,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            formatoDias(conversacion.primerMensaje.toLocalDate(), conversacion.ultimoMensaje.toLocalDate()) + " · " +
                                textoDeCuentas(conversacion.cantidadDeMensajes, conversacion.cantidadDeAudios),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colores.tinta2,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        // En su propio renglón: al lado, no dejaba leer los audios.
                        if (conChip) ChipEstado(conversacion.estado, Modifier.padding(top = 4.dp))
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                actions = {
                    val contexto = LocalContext.current
                    val enMensajes = paginas.currentPage == PESTANA_MENSAJES && visibles.isNotEmpty()
                    // El ícono comparte la pestaña abierta. En «Mensajes», lo que se ve: con el filtro, solo los de esa persona.
                    if (enMensajes) {
                        val titulo = stringResource(R.string.compartir_mensajes)
                        IconButton(onClick = { compartir(contexto, titulo, mensajesParaCompartir(conversacion, visibles)) }) {
                            Icon(Icons.Rounded.Share, contentDescription = titulo)
                        }
                    } else if (resumen != null) {
                        val titulo = stringResource(R.string.compartir_resumen)
                        val textos = textosParaCompartir(R.string.resumen_parte_vacia_conversacion)
                        IconButton(onClick = { compartir(contexto, titulo, textoParaCompartir(conversacion, resumen, textos)) }) {
                            Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.compartir))
                        }
                    }
                    Box {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.mas_opciones))
                        }
                        DropdownMenu(menuAbierto, onDismissRequest = { menuAbierto = false }, containerColor = colores.fondo) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.cambiar_titulo)) },
                                onClick = {
                                    menuAbierto = false
                                    editandoTitulo = true
                                },
                            )
                            if (enMensajes) DropdownMenuItem(
                                text = { Text(stringResource(R.string.copiar_mensajes)) },
                                onClick = {
                                    menuAbierto = false
                                    copiar(contexto, mensajesParaCompartir(conversacion, visibles))
                                },
                            )
                            OpcionesDeRehacer(complementos) {
                                menuAbierto = false
                                pidiendo = it
                            }
                            if (avisoDeBorrarAudios != null) DropdownMenuItem(
                                text = { Text(stringResource(R.string.borrar_audios)) },
                                onClick = {
                                    menuAbierto = false
                                    borrandoAudios = true
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.borrar_conversacion)) },
                                onClick = {
                                    menuAbierto = false
                                    borrando = true
                                },
                            )
                        }
                    }
                },
                expandedHeight = altoDeLaBarra,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Box(Modifier.padding(horizontal = 20.dp)) {
                Pestanas(PESTANAS, paginas.currentPage, { paginas.currentPage + paginas.currentPageOffsetFraction }) {
                    alcance.launch { paginas.animateScrollToPage(it) }
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HorizontalPager(paginas, Modifier.fillMaxSize(), verticalAlignment = Alignment.Top, key = { it }) { pagina ->
                    if (pagina == PESTANA_RESUMEN) {
                        PaginaResumen(
                            listaResumen, conversacion, avance, resumen, escucha, onAjustes, onReintentar, onMarcarTarea,
                            complementos = complementos,
                            onPedir = { pidiendo = it },
                            hayTextos = mensajes.tienenTexto(),
                            onTranscribirAudios = { pidiendoPermisoDeAudios = true },
                            onResumirSoloLosTextos = onResumirSoloLosTextos,
                            resumirSoloLosTextosTrasError = when {
                                !conversacion.sePuedeResumirSoloLosTextos(mensajes) -> null
                                resumen == null -> onResumirSoloLosTextos
                                // Reemplaza un Resumen: antes, el aviso con las Tareas que se pierden y el precio.
                                else -> ({ pidiendo = PedidoDeAviso.REHACER })
                            },
                            descargaDelModelo = descargaDelModelo,
                        )
                    } else {
                        PaginaMensajes(
                            elementos, conversacion.autores, personas.takeIf { conChips }, filtro, marcado, listaMensajes,
                            onFiltrar = {
                                filtroElegido = it
                                alcance.launch { listaMensajes.scrollToItem(0) }
                            },
                            onNombrar = { nombrando = it },
                        )
                    }
                }
                val lista = if (paginas.currentPage == PESTANA_RESUMEN) listaResumen else listaMensajes
                BordeDelHeader(
                    desplazado = { if (lista.firstVisibleItemIndex > 0) 1f else (lista.firstVisibleItemScrollOffset / crecimientoDeSombra).coerceIn(0f, 1f) },
                )
                if (marcado != null && paginas.currentPage == PESTANA_MENSAJES) {
                    Button(
                        onClick = {
                            marcado = null
                            alcance.launch { paginas.animateScrollToPage(PESTANA_RESUMEN) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = colores.fondo),
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp)
                            .volumen(ButtonDefaults.shape, colores.tinta, enTinta = true, altura = 3.dp).heightIn(min = 48.dp),
                    ) { Text(stringResource(R.string.volver_al_resumen), style = MaterialTheme.typography.labelLarge) }
                }
            }
        }
    }
    if (pidiendoPermisoDeAudios && permisoDeAudios != null && conversacion.estado == EstadoReunion.SIN_TRANSCRIBIR) {
        TranscribirAudiosHoja(
            permiso = permisoDeAudios,
            reemplazaElResumen = resumen != null,
            tareasQueSePierden = resumen.tareasQueSePierden(),
            onTranscribir = {
                pidiendoPermisoDeAudios = false
                onTranscribirAudios(it)
            },
            onCancelar = { pidiendoPermisoDeAudios = false },
        )
    }
    if (editandoTitulo) {
        TituloDialog(
            actual = conversacion.titulo,
            onGuardar = {
                editandoTitulo = false
                onCambiarTitulo(it)
            },
            onCancelar = { editandoTitulo = false },
        )
    }
    nombrando?.let { numero ->
        val autor = conversacion.autores.firstOrNull { it.numero == numero }
        if (autor != null) {
            val suyos = mensajes.filter { it.autor == numero }
            val puestos = conversacion.autores.mapNotNull { a -> a.nombrePuesto?.let { a.numero to it } }.toMap()
            val representante = conversacion.autores.representanteDe(numero)
            NombreHablanteHoja(
                hablante = numero,
                nombres = puestos,
                ejemplo = suyos.firstOrNull()?.textoVisible()?.let { if (it.length > 60) it.take(60).trimEnd() + "…" else it }.orEmpty(),
                frases = suyos.size,
                opciones = nombresParaElegir,
                voces = vocesDe(numero, conversacion.autores.nombres()).size,
                onGuardar = { nombre, todasSusVoces ->
                    nombrando = null
                    onNombrarAutor(numero, nombre, todasSusVoces)
                },
                onCancelar = { nombrando = null },
                nombreDelNumero = stringResource(R.string.autor_y_whatsapp, numero, autor.nombreDeWhatsApp),
                iman = { ImanDeNumero(representante, autor.nombre.trim().firstOrNull()?.uppercase().orEmpty(), tamano = 26.dp) },
                seVeEn = stringResource(R.string.nombre_autor_se_ve_en),
            )
        }
    }
    AvisosDeRehacer(complementos, pidiendo) { pidiendo = null }
    // Si mientras tanto ya no se puede (empezó otro trabajo), la ventana se cierra sola.
    if (borrandoAudios && avisoDeBorrarAudios != null) BorrarAudiosDialog(
        aviso = avisoDeBorrarAudios,
        onBorrar = {
            borrandoAudios = false
            onBorrarAudios()
        },
        onCancelar = { borrandoAudios = false },
    )
    if (borrando) BorrarConversacionDialog(
        onBorrar = {
            borrando = false
            onBorrar()
        },
        onCancelar = { borrando = false },
    )
}

/** Lo que muestra la pestaña Resumen según cómo va la Conversación. */
@Composable
private fun PaginaResumen(
    lista: LazyListState,
    conversacion: Conversacion,
    avance: AvanceDeAudios?,
    resumen: Resumen?,
    escucha: EscuchaDeMenciones,
    onAjustes: () -> Unit,
    onReintentar: () -> Unit,
    onMarcarTarea: (Int, Tarea, Boolean) -> Unit,
    complementos: ComplementosDeConversacion,
    onPedir: (PedidoDeAviso) -> Unit,
    hayTextos: Boolean,
    onTranscribirAudios: () -> Unit,
    onResumirSoloLosTextos: () -> Unit,
    /** Lo mismo desde un error, si no se pudo transcribir ningún audio. Vacío (null) si ahora no se puede. */
    resumirSoloLosTextosTrasError: (() -> Unit)?,
    descargaDelModelo: EstadoDelModelo.Descargando?,
) {
    val vista = remember { VistaDeLaLista() }
    val nombres = remember(conversacion.autores) { conversacion.autores.associate { it.numero to it.nombre } }
    val error = conversacion.error
    val estado = conversacion.estado
    // Los papeles de estado salen de abajo del header; el Resumen también, si no hay nada antes.
    val muestraError = error != null && (estado == EstadoReunion.CON_ERROR || conversacion.falloUnReintento)
    val ofreceRehacer = LocalReintentoDeAudios.current?.ofrecerRehacer == true && resumen != null && complementos.avisoDeRehacer != null
    val empiezaConPapel = estado != EstadoReunion.CON_ERROR && !muestraError && !ofreceRehacer
    LazyColumn(
        Modifier.fillMaxSize().onPlaced { vista.coordenadas = it },
        state = lista,
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = if (empiezaConPapel) 0.dp else ALTO_BORDE_RASGADO + 4.dp,
            bottom = 16.dp,
        ),
    ) {
        when {
            muestraError -> {
                item {
                    ConError(
                        checkNotNull(error), onAjustes, onReintentar,
                        onResumirSoloLosTextos = resumirSoloLosTextosTrasError,
                        onTranscribirEnLaNube = { onPedir(PedidoDeAviso.TRANSCRIBIR_EN_LA_NUBE) }.takeIf { complementos.avisoDeTranscribirEnLaNube != null },
                    )
                }
                // Si falló un Resumen nuevo, o un audio que se reintentó, el viejo sigue ahí.
                if (resumen != null) item {
                    Spacer(Modifier.height(20.dp))
                    Partes(vista, resumen, nombres, escucha, onMarcarTarea, primeroRasgado = true)
                }
            }
            // Sin Resumen: las dos salidas. Con un Resumen de solo textos: el Resumen, con el aviso de que faltan los audios.
            estado == EstadoReunion.SIN_TRANSCRIBIR && resumen == null -> item {
                SalidasDeSinTranscribir(hayTextos, onTranscribirAudios, onResumirSoloLosTextos)
            }
            estado == EstadoReunion.SIN_TRANSCRIBIR && resumen != null -> {
                item { AvisoDeResumenDeSoloTextos(onTranscribirAudios) }
                item {
                    Spacer(Modifier.height(20.dp))
                    Partes(vista, resumen, nombres, escucha, onMarcarTarea, primeroRasgado = true)
                }
            }
            // Un Resumen nuevo en camino: el viejo se queda hasta que llega.
            conversacion.rehaceElResumen(resumen) && descargaDelModelo == null -> {
                item {
                    Aviso(R.drawable.ic_info, stringResource(R.string.rehaciendo_resumen), brillo = true)
                    Spacer(Modifier.height(8.dp))
                }
                item { Partes(vista, checkNotNull(resumen), nombres, escucha, onMarcarTarea, primeroRasgado = true) }
            }
            estado.procesando() -> item { Procesando(conversacion, avance, descargaDelModelo) }
            resumen == null -> item {
                PapelDeEstado(bajoElHeader = true) {
                    Text(stringResource(R.string.conversacion_sin_texto), style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta)
                }
            }
            else -> {
                // Solo si hace falta: un ítem vacío arriba de todo deja el aviso escondido cuando aparece.
                if (ofreceRehacer) item { AvisoDeRehacerResumen { onPedir(PedidoDeAviso.REHACER) } }
                item { Partes(vista, resumen, nombres, escucha, onMarcarTarea, primeroRasgado = ofreceRehacer) }
            }
        }
        item { SeccionEstadisticasDeConversacion(complementos.estadisticas) }
    }
}

@Composable
private fun Partes(
    vista: VistaDeLaLista,
    resumen: Resumen,
    nombres: Map<Int, String>,
    escucha: EscuchaDeMenciones,
    onMarcarTarea: (Int, Tarea, Boolean) -> Unit,
    primeroRasgado: Boolean,
) = PartesDelResumen(
    vista, resumen, nombres,
    onMarcarTarea = onMarcarTarea,
    escucha = escucha,
    primeroRasgado = primeroRasgado,
    palabra = PALABRA_AUTOR,
    textoVacio = R.string.resumen_parte_vacia_conversacion,
)

/** «Preparando tu Resumen»: el estado de la Conversación, una sola barra y que se puede cerrar la app. */
@Composable
private fun Procesando(conversacion: Conversacion, avance: AvanceDeAudios?, descargaDelModelo: EstadoDelModelo.Descargando?) {
    val colores = Pizarra.colores
    PapelDeEstado(bajoElHeader = true) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Trazo(colores.tareas, ancho = 34.dp, alto = 10.dp)
            Text(
                stringResource(R.string.procesando_titulo),
                style = MaterialTheme.typography.titleLarge,
                color = colores.tareas,
                modifier = Modifier.semantics { heading() },
            )
        }
        Spacer(Modifier.height(16.dp))
        ChipEstado(conversacion.estado, detalle = avance?.let { textoDeAvance(it) })
        // Esperando que se baje el Modelo: dice cuánto lleva, y la Transcripción empieza sola al terminar.
        if (descargaDelModelo != null) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.paso_descargando_modelo) + " · " + stringResource(R.string.modelo_avance, (descargaDelModelo.fraccion * 100).toInt()),
                style = MaterialTheme.typography.titleMedium,
                color = colores.tinta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(
                stringResource(if (descargaDelModelo.esperandoWifi) R.string.paso_descargando_modelo_wifi else R.string.paso_descargando_modelo_texto),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
            )
        }
        Spacer(Modifier.height(12.dp))
        Avance(quieto = conversacion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO, Modifier.fillMaxWidth(), avance?.fraccion ?: descargaDelModelo?.fraccion)
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Icon(painterResource(R.drawable.ic_info), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(24.dp))
            Text(stringResource(R.string.conversacion_procesando_aviso), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
    }
}

/** La caja de error con la acción útil: Ir a Ajustes y/o Reintentar. Si no se pudo ningún audio, también «Resumir solo los textos». */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConError(
    error: ErrorProcesamiento,
    onAjustes: () -> Unit,
    onReintentar: () -> Unit,
    onTranscribirEnLaNube: (() -> Unit)? = null,
    onResumirSoloLosTextos: (() -> Unit)? = null,
) {
    val colores = Pizarra.colores
    val deClave = error.esDeClave()
    val acciones = error.acciones()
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
            Text(detalleError(error), style = MaterialTheme.typography.titleMedium, color = colores.pendientes)
            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(
                    when (error.tipo) {
                        TipoFallo.RESUMEN_CORTADO -> R.string.error_resumen_cortado_texto
                        TipoFallo.FALTA_CLAVE -> R.string.error_falta_clave_texto_conversacion
                        TipoFallo.SIN_CREDITOS, TipoFallo.SIN_PERMISO -> R.string.error_arreglado_texto
                        TipoFallo.CLAVE_INVALIDA -> R.string.error_revisar_clave_texto
                        else -> when {
                            AccionDeError.TRANSCRIBIR_EN_LA_NUBE in acciones && onTranscribirEnLaNube != null -> R.string.error_en_el_telefono_texto
                            onResumirSoloLosTextos != null -> R.string.error_solo_textos_texto
                            else -> R.string.error_reintentar_texto
                        }
                    },
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta,
            )
            if (acciones.isNotEmpty() || onResumirSoloLosTextos != null) {
                Spacer(Modifier.height(12.dp))
                // Con letra grande, el segundo botón pasa abajo.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    acciones.filter { it != AccionDeError.TRANSCRIBIR_EN_LA_NUBE || onTranscribirEnLaNube != null }.forEachIndexed { indice, accion ->
                        val (texto, alTocar) = when (accion) {
                            AccionDeError.IR_A_AJUSTES -> stringResource(R.string.ir_a_ajustes) to onAjustes
                            AccionDeError.TRANSCRIBIR_EN_LA_NUBE -> stringResource(R.string.transcribir_en_la_nube) to checkNotNull(onTranscribirEnLaNube)
                            else -> stringResource(R.string.reintentar) to onReintentar
                        }
                        if (indice == 0) BotonDeTinta(texto, alTocar) else BotonPlano(texto, alTocar)
                    }
                    if (onResumirSoloLosTextos != null) BotonPlano(stringResource(R.string.resumir_solo_los_textos), onResumirSoloLosTextos)
                }
            }
        }
    }
}

/** Una línea de la lista de mensajes: el encabezado de un día o un mensaje. */
private sealed interface Elemento {
    data class Dia(val dia: java.time.LocalDate) : Elemento
    data class Uno(val mensaje: Mensaje) : Elemento
}

private fun elementosDe(mensajes: List<Mensaje>): List<Elemento> =
    mensajes.porDia().flatMap { (dia, delDia) -> listOf<Elemento>(Elemento.Dia(dia)) + delDia.map { Elemento.Uno(it) } }

/**
 * Los mensajes en el orden del chat, separados por día. El [marcado] va en amarillo.
 * [personas] son los chips para filtrar (null si hay una sola); [filtro] es el Autor que representa a la persona elegida.
 */
@Composable
private fun PaginaMensajes(
    elementos: List<Elemento>,
    autores: List<Autor>,
    personas: List<PersonaDeConversacion>?,
    filtro: Int?,
    marcado: Int?,
    lista: LazyListState,
    onFiltrar: (Int?) -> Unit,
    onNombrar: (Int) -> Unit,
) {
    val porNumero = remember(autores) { autores.associateBy { it.numero } }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lista,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = ALTO_BORDE_RASGADO + 4.dp, bottom = if (marcado != null) 88.dp else 16.dp),
    ) {
        if (personas != null) item(key = "filtro") { FiltroDeAutores(personas, filtro, onFiltrar) }
        items(elementos.size, key = { i ->
            when (val e = elementos[i]) {
                is Elemento.Dia -> "d-" + e.dia
                is Elemento.Uno -> "m-" + e.mensaje.numero
            }
        }) { i ->
            when (val e = elementos[i]) {
                is Elemento.Dia -> Text(
                    formatoDia(e.dia),
                    style = MaterialTheme.typography.labelMedium,
                    color = Pizarra.colores.tinta2,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
                )
                is Elemento.Uno -> porNumero[e.mensaje.autor]?.let {
                    FilaMensaje(e.mensaje, it, representante = autores.representanteDe(it.numero), resaltado = e.mensaje.numero == marcado, onNombrar = { onNombrar(it.numero) })
                }
            }
        }
    }
}

/** Un chip por persona, y «Todos». Elegir uno deja solo los mensajes de esa persona. */
@Composable
private fun FiltroDeAutores(personas: List<PersonaDeConversacion>, elegida: Int?, onElegir: (Int?) -> Unit) {
    // De borde a borde: un chip que no entra se corta en el borde de la pantalla, no antes.
    LazyRow(
        Modifier.sangrar(20.dp).fillMaxWidth().selectableGroup().padding(bottom = 4.dp),
        contentPadding = PaddingValues(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "todos") { ChipParaElegir(stringResource(R.string.transcripcion_todos), elegida == null, onClick = { onElegir(null) }) }
        items(personas, key = { it.autor }) { persona ->
            ChipParaElegir(persona.nombre, elegida == persona.autor, onClick = { onElegir(persona.autor) }) {
                ImanDeNumero(persona.autor, persona.nombre.trim().firstOrNull()?.uppercase().orEmpty(), tamano = 20.dp)
            }
        }
    }
}

/**
 * Un mensaje: el imán de su Autor, su nombre, la hora, el texto y, si es un audio, su reproductor. TalkBack lee entero el mensaje;
 * el reproductor, aparte, para que se pueda tocar. Tocar el nombre o el texto abre el nombre del Autor.
 * [representante] es el Autor que representa a su persona: da el color, igual para los Autores con el mismo nombre.
 */
@Composable
private fun FilaMensaje(mensaje: Mensaje, autor: Autor, representante: Int, resaltado: Boolean, onNombrar: () -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier.fillMaxWidth().background(fondoDeSegmento(resaltado)).padding(vertical = 8.dp).semantics(mergeDescendants = mensaje.audio?.ruta == null) {},
    ) {
        ImanDeNumero(representante, autor.nombre.trim().firstOrNull()?.uppercase().orEmpty(), tamano = 26.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Column(
                Modifier
                    .clickable(onClickLabel = stringResource(R.string.cambiar_nombre_de, autor.nombre), role = Role.Button, onClick = onNombrar)
                    .semantics(mergeDescendants = true) {},
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // El nombre pasa de renglón antes que la hora, que va siempre entera.
                    Text(autor.nombre, style = MaterialTheme.typography.labelLarge, color = colores.tinta, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Text(formatoHora(mensaje.fecha), style = MaterialTheme.typography.labelMedium, color = colores.tinta2, maxLines = 1, softWrap = false)
                }
                Spacer(Modifier.height(2.dp))
                Text(mensaje.textoVisible(), style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
            }
            mensaje.audio?.let { audio ->
                AudioDeMensaje(mensaje.numero, audio)
                audio.transcripcion?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = colores.tinta, modifier = Modifier.padding(top = 2.dp)) }
                if (audio.estado == EstadoDeAudio.PENDIENTE) ReintentandoAudio()
                // Sin archivo (se borraron los audios) no hay nada que reintentar.
                if (audio.estado == EstadoDeAudio.FALLO && audio.ruta != null) ReintentarAudio(mensaje.numero, autor.nombre)
            }
        }
    }
}
