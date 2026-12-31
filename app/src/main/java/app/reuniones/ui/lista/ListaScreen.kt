package app.reuniones.ui.lista

import app.reuniones.ui.giroDeFlecha
import app.reuniones.ui.Desplegable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.text.style.TextAlign
import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ARRIBA_DE_PAPEL_SUELTO
import app.reuniones.ui.avanceDeFranja
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.BotonGrabar
import androidx.compose.material3.FabPosition
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import app.reuniones.ui.BarraDeVidrio
import app.reuniones.ui.detrasDelVidrio
import app.reuniones.ui.rememberFondoDeVidrio
import app.reuniones.ui.BordeDelHeader
import app.reuniones.ui.ALTO_BORDE_RASGADO
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.Conversacion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.FilaDeLista
import app.reuniones.reuniones.FilaDeReunion
import app.reuniones.reuniones.GrupoDeFecha
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.AvisoDeSaldo
import app.reuniones.ui.textoDeAvisoDeSaldoBajo
import app.reuniones.ui.textoDeAvisoSinSaldo
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.TareaAbierta
import app.reuniones.reuniones.agruparPorFecha
import app.reuniones.reuniones.buscar
import app.reuniones.ui.Garabato
import app.reuniones.ui.Trazo
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListaScreen(
    filas: List<FilaDeLista>,
    tareasAbiertas: List<TareaAbierta> = emptyList(),
    tiempoGrabado: Duration = Duration.ZERO,
    /** Las líneas de aviso de Saldo arriba de la Lista: una por aviso. */
    avisosDeSaldo: List<AvisoDeSaldo> = emptyList(),
    onAjustes: () -> Unit = {},
    onGrabar: () -> Unit = {},
    onCargar: () -> Unit = {},
    onAbrir: (Reunion) -> Unit = {},
    onAbrirConversacion: (Conversacion) -> Unit = {},
    onAbrirMencion: (Reunion, Mencion) -> Unit = { reunion, _ -> onAbrir(reunion) },
    onReintentar: (Reunion) -> Unit = {},
    onMarcarTarea: (TareaAbierta) -> Unit,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colores = Pizarra.colores
    var busqueda by rememberSaveable { mutableStateOf("") }
    var verTodasLasTareas by rememberSaveable { mutableStateOf(false) }
    val buscando = busqueda.isNotBlank()
    val encontradas = remember(filas, busqueda) { filas.buscar(busqueda) }
    val grupos = remember(encontradas) { encontradas.agruparPorFecha(Instant.now(), ZoneId.systemDefault()) }
    // Lo que el usuario abrió o plegó a mano. Sin tocar, todos están abiertos.
    var plegado by rememberSaveable(stateSaver = GruposTocados) { mutableStateOf(emptyMap<String, Boolean>()) }

    val lista = rememberLazyListState()
    val vidrio = rememberFondoDeVidrio()
    val crecimientoDeSombra = with(LocalDensity.current) { 60.dp.toPx() }

    Scaffold(
        containerColor = colores.fondo,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.lista_titulo), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = onAjustes, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.ajustes))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
        floatingActionButtonPosition = FabPosition.Center,
        floatingActionButton = {
            BarraDeVidrio(
                vidrio,
                Modifier.padding(horizontal = 16.dp),
                // También cambia al abrir o plegar un grupo, sin desplazar.
                alMoverse = { lista.layoutInfo },
            ) {
                // Menos fuerte que Grabar: grabar sigue siendo lo principal. Con letra grande, su texto pasa a dos renglones.
                Row(
                    Modifier.weight(1f, fill = false).clip(RoundedCornerShape(26.dp)).clickable(role = Role.Button, onClick = onCargar)
                        .heightIn(min = 52.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, tint = colores.tinta, modifier = Modifier.size(20.dp))
                    Text(stringResource(R.string.cargar_audio), style = MaterialTheme.typography.labelLarge, color = colores.tinta)
                }
                BotonGrabar(onGrabar)
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
        avisosDeSaldo.forEach { AvisoDeSaldoEnLista(it, onAjustes) }
        Box(Modifier.weight(1f).fillMaxWidth()) {
        if (filas.isEmpty() && tareasAbiertas.isEmpty()) {
            ListaVacia(Modifier.detrasDelVidrio(vidrio))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().detrasDelVidrio(vidrio),
                state = lista,
                // Arriba, lugar para el borde rasgado del header; abajo, para que la barra no tape la última fila.
                contentPadding = androidx.compose.foundation.layout.PaddingValues(top = ALTO_BORDE_RASGADO, bottom = 112.dp),
            ) {
                item(key = "busqueda") {
                    Buscador(busqueda, onCambio = { busqueda = it })
                }
                if (!buscando && tareasAbiertas.isNotEmpty()) {
                    item(key = "tareas") {
                        TareasAbiertasBloque(
                            tareas = tareasAbiertas,
                            verTodas = verTodasLasTareas,
                            onVerTodas = { verTodasLasTareas = !verTodasLasTareas },
                            onMarcar = onMarcarTarea,
                            onAbrir = onAbrir,
                            onAbrirMencion = onAbrirMencion,
                            onAbrirConversacion = onAbrirConversacion,
                        )
                    }
                }
                if (buscando && encontradas.isEmpty()) {
                    item(key = "sin-resultados") {
                        Text(
                            stringResource(R.string.lista_sin_resultados, busqueda.trim()),
                            style = MaterialTheme.typography.bodyLarge,
                            color = colores.tinta2,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 24.dp),
                        )
                    }
                }
                grupos.forEach { grupo ->
                    // Mientras se busca, todos abiertos: si no, un resultado podría quedar escondido.
                    val abierto = buscando || plegado[grupo.grupo.clave] != true
                    item(key = "grupo-${grupo.grupo.clave}") {
                        EtiquetaDeGrupo(
                            grupo.grupo,
                            abierto = abierto,
                            filas = grupo.filas,
                            onTocar = if (buscando) null else ({ plegado = plegado + (grupo.grupo.clave to abierto) }),
                        )
                    }
                    val dibujarFila = @Composable { fila: FilaDeLista ->
                        when (fila) {
                            is FilaDeReunion -> FilaReunion(
                                fila,
                                tiempoGrabado = tiempoGrabado,
                                onClick = { onAbrir(fila.reunion) },
                                onReintentar = { onReintentar(fila.reunion) },
                                onAjustes = onAjustes,
                            )
                            is FilaDeConversacion -> FilaConversacion(fila, onClick = { onAbrirConversacion(fila.conversacion) })
                        }
                        HorizontalDivider(color = colores.divisor)
                    }
                    // Las primeras filas, que llenan la pantalla, se despliegan. El resto queda fuera de la vista: solo aparece,
                    // para que un grupo largo no se dibuje entero al abrirlo.
                    items(grupo.filas.take(FILAS_QUE_SE_DESPLIEGAN), key = { it.clave }) { fila ->
                        Desplegable(abierto) { dibujarFila(fila) }
                    }
                    if (abierto) items(grupo.filas.drop(FILAS_QUE_SE_DESPLIEGAN), key = { it.clave }) { fila ->
                        Column(Modifier.animateItem(placementSpec = null, fadeOutSpec = null)) { dibujarFila(fila) }
                    }
                }
            }
        }
        BordeDelHeader(
            desplazado = { if (lista.firstVisibleItemIndex > 0) 1f else (lista.firstVisibleItemScrollOffset / crecimientoDeSombra).coerceIn(0f, 1f) },
        )
        }
        }
    }
}

/** Una línea arriba de la Lista: Saldo bajo o Sin Saldo. Sin botón de cerrar; tocarla abre Ajustes. */
@Composable
private fun AvisoDeSaldoEnLista(aviso: AvisoDeSaldo, onAjustes: () -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier.fillMaxWidth()
            .clickable(role = Role.Button, onClick = onAjustes)
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(18.dp))
        Text(
            when (aviso) {
                is AvisoDeSaldo.SaldoBajoElevenLabs -> textoDeAvisoDeSaldoBajo(aviso.saldo.minutosDeAudio)
                AvisoDeSaldo.SinSaldoElevenLabs -> textoDeAvisoSinSaldo("ElevenLabs")
                AvisoDeSaldo.SinSaldoAnthropic -> textoDeAvisoSinSaldo("Anthropic")
            },
            style = MaterialTheme.typography.bodyMedium,
            color = colores.pendientes,
        )
    }
}


/** Cuántas filas de un grupo se animan al abrirlo o plegarlo. */
private const val FILAS_QUE_SE_DESPLIEGAN = 12

/** Guarda qué grupos tocó el usuario (plegado o no), para que sobreviva a girar la pantalla. */
private val GruposTocados = Saver<Map<String, Boolean>, ArrayList<String>>(
    save = { tocados -> ArrayList(tocados.map { (clave, plegado) -> "$clave=$plegado" }) },
    restore = { guardado -> guardado.associate { it.substringBefore('=') to it.substringAfter('=').toBoolean() } },
)

/**
 * La etiqueta de un grupo (Hoy, Esta semana, Este mes, Antes). Tocarla abre o pliega el grupo; plegado, dice cuántas
 * Reuniones y Conversaciones tiene. Sin [onTocar] (mientras se busca) no se puede plegar y no muestra la flecha.
 */
@Composable
private fun EtiquetaDeGrupo(grupo: GrupoDeFecha, abierto: Boolean, filas: List<FilaDeLista>, onTocar: (() -> Unit)?) {
    val colores = Pizarra.colores
    val giro by giroDeFlecha(abierto, gradosAbierta = 0f, gradosCerrada = -90f)
    val estado = stringResource(if (abierto) R.string.grupo_abierto else R.string.grupo_plegado)
    Row(
        Modifier.fillMaxWidth()
            .then(
                if (onTocar != null) {
                    Modifier.clickable(role = Role.Button, onClick = onTocar).semantics { stateDescription = estado }
                } else {
                    Modifier
                },
            )
            .heightIn(min = 48.dp)
            .padding(start = 20.dp, end = 20.dp, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Trazo(colores.tinta, ancho = 20.dp, alto = 6.dp)
        Text(
            grupo.nombre.uppercase() + if (abierto) "" else " · " + textoDeCantidades(filas),
            style = MaterialTheme.typography.labelMedium,
            color = colores.tinta2,
            modifier = Modifier.weight(1f),
        )
        if (onTocar != null) {
            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = colores.tinta2, modifier = Modifier.rotate(giro))
        }
    }
}

/** "2 Reuniones · 1 Conversación". Lo que no hay no se nombra. */
@Composable
private fun textoDeCantidades(filas: List<FilaDeLista>): String {
    val reuniones = filas.count { it is FilaDeReunion }
    val conversaciones = filas.size - reuniones
    return listOfNotNull(
        if (reuniones > 0) pluralStringResource(R.plurals.grupo_cantidad, reuniones, reuniones) else null,
        if (conversaciones > 0) pluralStringResource(R.plurals.grupo_cantidad_conversaciones, conversaciones, conversaciones) else null,
    ).joinToString(" · ")
}

@Composable
private fun ListaVacia(modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    // Se puede desplazar: con el teléfono acostado o letra grande no entra entero.
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = ALTO_BORDE_RASGADO, bottom = 112.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Column(
            Modifier.fillMaxWidth().papelSuelto(colores.fondoTemas, semilla = 50, pintado = avanceDeFranja(0))
                .padding(start = 32.dp, end = 32.dp, top = ARRIBA_DE_PAPEL_SUELTO + 24.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Garabato(colores.tinta)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.lista_vacia_titulo), style = MaterialTheme.typography.headlineSmall, color = colores.tinta, textAlign = TextAlign.Center)
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.lista_vacia_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta, textAlign = TextAlign.Center)
        }
    }
}
