package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.conversaciones.Autor
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.Mensaje
import app.reuniones.conversaciones.porDia
import app.reuniones.conversaciones.textoVisible
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.ui.ALTO_BORDE_RASGADO
import app.reuniones.ui.BordeDelHeader
import app.reuniones.ui.BorrarConversacionDialog
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.Pestanas
import app.reuniones.ui.formatoDia
import app.reuniones.ui.formatoHora
import app.reuniones.ui.lista.ImanDeNumero
import app.reuniones.ui.lista.textoDeCuentas
import app.reuniones.ui.reunion.PapelDeEstado
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.launch

private const val PESTANA_RESUMEN = 0
private const val PESTANA_MENSAJES = 1
private val PESTANAS = listOf(R.string.pestana_resumen, R.string.pestana_mensajes)

/** Una Conversación: sus datos y dos pestañas, Resumen y Mensajes. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversacionScreen(
    conversacion: Conversacion,
    mensajes: List<Mensaje>,
    onVolver: () -> Unit,
    onBorrar: () -> Unit,
) {
    val colores = Pizarra.colores
    var menuAbierto by remember { mutableStateOf(false) }
    var borrando by remember { mutableStateOf(false) }
    // Sin Resumen, lo que hay para leer son los mensajes.
    val paginas = rememberPagerState(initialPage = PESTANA_MENSAJES) { PESTANAS.size }
    val alcance = rememberCoroutineScope()
    // Cada pestaña guarda su propio desplazamiento.
    val listaResumen = rememberLazyListState()
    val listaMensajes = rememberLazyListState()
    val crecimientoDeSombra = with(LocalDensity.current) { 60.dp.toPx() }
    val conChip = conversacion.estado != EstadoReunion.LISTA
    // La barra de Material mide siempre lo mismo: esta crece con el chip y con la letra del teléfono.
    val altoDeLaBarra = with(LocalDensity.current) { 28.sp.toDp() + 20.sp.toDp() } + if (conChip) 48.dp else 16.dp
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(conversacion.titulo, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatoDia(conversacion.ultimoMensaje.toLocalDate()) + " · " +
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
                    Box {
                        IconButton(onClick = { menuAbierto = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.mas_opciones))
                        }
                        DropdownMenu(menuAbierto, onDismissRequest = { menuAbierto = false }, containerColor = colores.fondo) {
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
                    if (pagina == PESTANA_RESUMEN) PaginaResumen(listaResumen) else PaginaMensajes(mensajes, conversacion.autores, listaMensajes)
                }
                val lista = if (paginas.currentPage == PESTANA_RESUMEN) listaResumen else listaMensajes
                BordeDelHeader(
                    desplazado = { if (lista.firstVisibleItemIndex > 0) 1f else (lista.firstVisibleItemScrollOffset / crecimientoDeSombra).coerceIn(0f, 1f) },
                )
            }
        }
    }
    if (borrando) BorrarConversacionDialog(
        onBorrar = {
            borrando = false
            onBorrar()
        },
        onCancelar = { borrando = false },
    )
}

@Composable
private fun PaginaResumen(lista: LazyListState) {
    LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
        item {
            PapelDeEstado(bajoElHeader = true) {
                Text(stringResource(R.string.conversacion_sin_resumen), style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta)
            }
        }
    }
}

/** Los mensajes en el orden del chat, separados por día. */
@Composable
private fun PaginaMensajes(mensajes: List<Mensaje>, autores: List<Autor>, lista: LazyListState) {
    val dias = remember(mensajes) { mensajes.porDia() }
    val porNumero = remember(autores) { autores.associateBy { it.numero } }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = lista,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = ALTO_BORDE_RASGADO + 4.dp, bottom = 16.dp),
    ) {
        dias.forEach { (dia, delDia) ->
            item(key = dia.toString()) {
                Text(
                    formatoDia(dia),
                    style = MaterialTheme.typography.labelMedium,
                    color = Pizarra.colores.tinta2,
                    modifier = Modifier.padding(top = 8.dp, bottom = 4.dp).semantics { heading() },
                )
            }
            items(delDia, key = { it.numero }) { mensaje -> porNumero[mensaje.autor]?.let { FilaMensaje(mensaje, it) } }
        }
    }
}

/** Un mensaje: el imán de su Autor, su nombre, la hora y el texto. TalkBack lo lee entero. */
@Composable
private fun FilaMensaje(mensaje: Mensaje, autor: Autor) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).semantics(mergeDescendants = true) {}) {
        ImanDeNumero(autor.numero, autor.nombre.trim().firstOrNull()?.uppercase().orEmpty(), tamano = 26.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // El nombre pasa de renglón antes que la hora, que va siempre entera.
                Text(autor.nombre, style = MaterialTheme.typography.labelLarge, color = colores.tinta, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                Text(formatoHora(mensaje.fecha), style = MaterialTheme.typography.labelMedium, color = colores.tinta2, maxLines = 1, softWrap = false)
            }
            Spacer(Modifier.height(2.dp))
            Text(mensaje.textoVisible(), style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
        }
    }
}
