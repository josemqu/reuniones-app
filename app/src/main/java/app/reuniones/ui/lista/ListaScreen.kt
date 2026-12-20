package app.reuniones.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.CuentasDelResumen
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeLista
import app.reuniones.reuniones.GrupoDeFecha
import app.reuniones.reuniones.HablanteDeFila
import app.reuniones.reuniones.Reunion
import app.reuniones.reuniones.TareaAbierta
import app.reuniones.reuniones.agruparPorFecha
import app.reuniones.reuniones.buscar
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.Garabato
import app.reuniones.ui.Trazo
import app.reuniones.ui.detalleError
import app.reuniones.ui.esDeClave
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoHora
import app.reuniones.ui.procesando
import app.reuniones.ui.sePuedeReintentar
import app.reuniones.ui.theme.Pizarra
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** Cuántas Tareas abiertas se ven antes de «Ver las N Tareas». */
private const val TAREAS_VISIBLES = 3

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListaScreen(
    filas: List<FilaDeLista>,
    tareasAbiertas: List<TareaAbierta> = emptyList(),
    tiempoGrabado: Duration = Duration.ZERO,
    onAjustes: () -> Unit = {},
    onGrabar: () -> Unit = {},
    onCargarAudio: () -> Unit = {},
    onAbrir: (Reunion) -> Unit = {},
    onReintentar: (Reunion) -> Unit = {},
    onMarcarTarea: (TareaAbierta) -> Unit = {},
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
) {
    val colores = Pizarra.colores
    var busqueda by rememberSaveable { mutableStateOf("") }
    var verTodasLasTareas by rememberSaveable { mutableStateOf(false) }
    val buscando = busqueda.isNotBlank()
    val encontradas = remember(filas, busqueda) { filas.buscar(busqueda) }
    val grupos = remember(encontradas) { encontradas.agruparPorFecha(Instant.now(), ZoneId.systemDefault()) }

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
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Menos fuerte que Grabar: grabar sigue siendo lo principal.
                FilledTonalButton(
                    onClick = onCargarAudio,
                    modifier = Modifier.heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.filledTonalButtonColors(containerColor = colores.chip, contentColor = colores.tinta),
                ) {
                    Icon(painterResource(R.drawable.ic_upload_file), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.cargar_audio), style = MaterialTheme.typography.labelLarge)
                }
                ExtendedFloatingActionButton(
                    onClick = onGrabar,
                    icon = { Box(Modifier.size(16.dp).background(colores.grabando, CircleShape)) },
                    text = { Text(stringResource(R.string.grabar), style = MaterialTheme.typography.labelLarge) },
                    containerColor = colores.tinta,
                    contentColor = colores.fondo,
                    shape = MaterialTheme.shapes.medium,
                    elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
                    modifier = Modifier.padding(bottom = 12.dp),
                )
            }
        },
    ) { padding ->
        if (filas.isEmpty() && tareasAbiertas.isEmpty()) {
            ListaVacia(Modifier.padding(padding))
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(padding),
                // Espacio para que Cargar audio y Grabar no tapen la última fila.
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 176.dp),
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
                    item(key = "grupo-${grupo.grupo}") { EtiquetaDeGrupo(grupo.grupo) }
                    items(grupo.filas, key = { it.reunion.id }) { fila ->
                        FilaReunion(
                            fila,
                            tiempoGrabado = tiempoGrabado,
                            onClick = { onAbrir(fila.reunion) },
                            onReintentar = { onReintentar(fila.reunion) },
                            onAjustes = onAjustes,
                        )
                        HorizontalDivider(color = colores.divisor)
                    }
                }
            }
        }
    }
}

/** Campo de búsqueda de 48 dp. */
@Composable
private fun Buscador(texto: String, onCambio: (String) -> Unit) {
    val colores = Pizarra.colores
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .height(48.dp)
            .background(colores.chip, RoundedCornerShape(12.dp)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Search, contentDescription = null, tint = colores.tinta2, modifier = Modifier.padding(start = 12.dp, end = 8.dp).size(20.dp))
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
            if (texto.isEmpty()) {
                Text(stringResource(R.string.lista_buscar), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = texto,
                onValueChange = onCambio,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = colores.tinta),
                cursorBrush = SolidColor(colores.tinta),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (texto.isNotEmpty()) {
            IconButton(onClick = { onCambio("") }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.lista_buscar_borrar), tint = colores.tinta2)
            }
        }
    }
}

/** «Tareas abiertas · N» con 3 Tareas y «Ver las N Tareas». */
@Composable
private fun TareasAbiertasBloque(
    tareas: List<TareaAbierta>,
    verTodas: Boolean,
    onVerTodas: () -> Unit,
    onMarcar: (TareaAbierta) -> Unit,
    onAbrir: (Reunion) -> Unit,
) {
    val colores = Pizarra.colores
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Trazo(colores.tareas)
            Text(
                stringResource(R.string.tareas_abiertas, tareas.size).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tareas,
            )
        }
        val visibles = if (verTodas) tareas else tareas.take(TAREAS_VISIBLES)
        visibles.forEach { abierta ->
            key(abierta.reunion.id, abierta.indice) {
                FilaTareaAbierta(abierta, onMarcar = { onMarcar(abierta) }, onAbrir = { onAbrir(abierta.reunion) })
            }
        }
        if (tareas.size > TAREAS_VISIBLES) {
            TextButton(onClick = onVerTodas, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    if (verTodas) stringResource(R.string.tareas_ver_menos) else stringResource(R.string.tareas_ver_todas, tareas.size),
                    color = colores.tareas,
                )
            }
        }
        HorizontalDivider(color = colores.divisor, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun FilaTareaAbierta(abierta: TareaAbierta, onMarcar: () -> Unit, onAbrir: () -> Unit) {
    val colores = Pizarra.colores
    val tarea = abierta.conNombres
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = false,
            onCheckedChange = { onMarcar() },
            modifier = Modifier.semanticsDescripcion(stringResource(R.string.tarea_marcar_hecha, tarea.descripcion)),
            colors = CheckboxDefaults.colors(uncheckedColor = colores.tinta2, checkedColor = colores.tareas),
        )
        if (abierta.tarea.responsable != null) {
            Iman(abierta.tarea.responsable, tarea.responsable.orEmpty(), Modifier.padding(end = 10.dp))
        }
        Column(Modifier.weight(1f).clickable(onClick = onAbrir).padding(vertical = 6.dp)) {
            Text(tarea.descripcion, style = MaterialTheme.typography.bodyLarge, color = colores.tinta, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val reunion = abierta.reunion.titulo ?: stringResource(R.string.reunion_sin_titulo)
            Text(
                listOfNotNull(tarea.responsable, tarea.fecha, reunion).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun Modifier.semanticsDescripcion(texto: String): Modifier =
    this.then(Modifier.semantics { contentDescription = texto })

private val HABLANTE = Regex("Hablante (\\d+)")

/** Imán de 22 dp del Hablante: el color sale de su número; la inicial, de su nombre. */
@Composable
private fun Iman(responsableGuardado: String, nombre: String, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    val numero = HABLANTE.matchEntire(responsableGuardado)?.groupValues?.get(1)?.toIntOrNull()
    ImanDeNumero(numero, nombre.firstOrNull()?.uppercase().orEmpty(), modifier)
}

@Composable
private fun ImanDeNumero(numero: Int?, inicial: String, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    val fondo: Color = if (numero != null) colores.imanes[(numero - 1).mod(colores.imanes.size)] else colores.tareas
    Box(modifier.size(22.dp).background(fondo, CircleShape), contentAlignment = Alignment.Center) {
        Text(inicial, style = MaterialTheme.typography.labelSmall, color = colores.inicialIman)
    }
}

@Composable
private fun EtiquetaDeGrupo(grupo: GrupoDeFecha) {
    val colores = Pizarra.colores
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Trazo(colores.tinta, ancho = 20.dp, alto = 6.dp)
        Text(
            stringResource(
                when (grupo) {
                    GrupoDeFecha.HOY -> R.string.grupo_hoy
                    GrupoDeFecha.ESTA_SEMANA -> R.string.grupo_esta_semana
                    GrupoDeFecha.ANTES -> R.string.grupo_antes
                },
            ).uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = colores.tinta2,
        )
    }
}

@Composable
private fun FilaReunion(
    fila: FilaDeLista,
    tiempoGrabado: Duration,
    onClick: () -> Unit,
    onReintentar: () -> Unit,
    onAjustes: () -> Unit,
) {
    val colores = Pizarra.colores
    val reunion = fila.reunion
    val grabando = reunion.estado == EstadoReunion.GRABANDO
    val pausada = reunion.estado == EstadoReunion.PAUSADA
    val hora = formatoHora(reunion.inicio)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    reunion.titulo ?: stringResource(R.string.reunion_sin_titulo),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    when {
                        grabando -> stringResource(R.string.lista_meta_grabando, hora)
                        pausada -> stringResource(R.string.lista_meta_pausada, hora)
                        reunion.cargada -> stringResource(R.string.lista_meta_cargada, hora, formatoDuracion(reunion.duracion))
                        else -> stringResource(R.string.lista_meta_hora, hora, formatoDuracion(reunion.duracion))
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                )
                fila.cuentas?.let { Cuentas(it) }
                if (fila.sinVoz) {
                    Text(stringResource(R.string.lista_sin_voz), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
                }
                if (fila.hablantes.isNotEmpty() || fila.costoDolares != null) {
                    Hablantes(fila.hablantes, fila.costoDolares)
                }
            }
            if (grabando) {
                ChipGrabando(tiempoGrabado, Modifier.padding(start = 12.dp))
            } else {
                ChipEstado(reunion.estado, Modifier.padding(start = 12.dp))
            }
        }
        if (reunion.estado == EstadoReunion.CON_ERROR) {
            val error = reunion.error
            Row(Modifier.padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (error != null) {
                    Text(
                        detalleError(error),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colores.pendientes,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                // Una sola acción: la que arregla el error.
                if (error?.esDeClave() == true) {
                    TextButton(onClick = onAjustes, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.ir_a_ajustes), color = colores.tareas)
                    }
                } else if (error?.sePuedeReintentar() != false) {
                    TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(painterResource(R.drawable.ic_refresh), contentDescription = null, tint = colores.tareas)
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.reintentar), color = colores.tareas)
                    }
                }
            }
        }
        if (reunion.estado.procesando()) {
            val quieta = reunion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO
            val modificador = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 8.dp).height(4.dp)
            if (quieta) {
                // Esperando internet no avanza: la barra no se mueve.
                LinearProgressIndicator(progress = { 0.3f }, modifier = modificador, color = colores.tinta2, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
            } else {
                LinearProgressIndicator(modifier = modificador, color = colores.tinta, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ChipGrabando(tiempo: Duration, modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Row(
        modifier.height(28.dp).background(MaterialTheme.colorScheme.errorContainer, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.size(8.dp).background(colores.grabando, CircleShape))
        Text(formatoDuracion(tiempo), style = MaterialTheme.typography.labelMedium, color = colores.grabando)
    }
}

/** Una barrita de 14×5 dp por cada parte del Resumen que tiene ítems, con su cuenta. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Cuentas(cuentas: CuentasDelResumen) {
    val colores = Pizarra.colores
    val partes = listOf(
        Triple(cuentas.temas, colores.temas, R.plurals.cuenta_temas),
        Triple(cuentas.decisiones, colores.decisiones, R.plurals.cuenta_decisiones),
        Triple(cuentas.tareas, colores.tareas, R.plurals.cuenta_tareas),
        Triple(cuentas.pendientes, colores.pendientes, R.plurals.cuenta_pendientes),
    ).filter { it.first > 0 }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        partes.forEach { (cantidad, color, plural) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(14.dp, 5.dp).background(color, RoundedCornerShape(3.dp)))
                Text(pluralStringResource(plural, cantidad, cantidad), style = MaterialTheme.typography.labelMedium, color = colores.tinta2)
            }
        }
    }
}

/** Imanes de los Hablantes, cuántos son y el Costo (oculto si no hay). */
@Composable
private fun Hablantes(hablantes: List<HablanteDeFila>, costo: Double?) {
    val colores = Pizarra.colores
    Row(verticalAlignment = Alignment.CenterVertically) {
        hablantes.take(4).forEachIndexed { i, hablante ->
            ImanDeNumero(hablante.numero, hablante.nombre.firstOrNull()?.uppercase().orEmpty(), Modifier.padding(end = 4.dp))
        }
        if (hablantes.isNotEmpty()) {
            Text(
                pluralStringResource(R.plurals.cuenta_hablantes, hablantes.size, hablantes.size),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
        if (costo != null) {
            Text(
                (if (hablantes.isNotEmpty()) " · " else "") + formatoDolares(costo),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
            )
        }
    }
}

@Composable
private fun ListaVacia(modifier: Modifier = Modifier) {
    val colores = Pizarra.colores
    Column(
        modifier.fillMaxSize().padding(start = 40.dp, end = 40.dp, bottom = 140.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Garabato(colores.tinta)
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.lista_vacia_titulo), style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.lista_vacia_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
    }
}
