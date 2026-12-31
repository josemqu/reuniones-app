package app.reuniones.ui.ajustes

import app.reuniones.ui.Desplegable
import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ALTO_BORDE_RASGADO
import app.reuniones.ui.volumen
import app.reuniones.ui.avanceDeFranja
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.BordeDelHeader
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Box
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.Ajustes
import app.reuniones.claves.ProbadorDeClaves
import app.reuniones.claves.Proveedor
import app.reuniones.reuniones.AvisoDeSaldo
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.ConsultaDeSaldo
import app.reuniones.reuniones.EstadisticasGlobales
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeSaldo
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.Precios
import app.reuniones.conversaciones.Conversaciones
import app.reuniones.reuniones.Reuniones
import app.reuniones.reuniones.Tema
import app.reuniones.reuniones.TituloDeAjustes
import app.reuniones.ui.Trazo
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.reunion.CostosPorServicio
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.launch

/**
 * Ajustes como lista de pasos: arriba, cuánto falta para que la app transcriba y resuma; el paso que sigue, abierto.
 * Los pasos hechos se achican a una fila. Tema, Costo y versión van abajo, en «Otros ajustes».
 * Acá vive lo que habla con el teléfono y los servicios (portapapeles, probar claves, Saldo); lo que se ve, en [ContenidoDeAjustes].
 */
@Composable
fun AjustesScreen(
    ajustes: Ajustes,
    configuracion: Configuracion,
    /** Null hasta que se lee por primera vez. */
    modelo: EstadoDelModelo?,
    avisosDeSaldo: List<AvisoDeSaldo>,
    estadisticas: EstadisticasGlobales,
    tema: Tema,
    onTema: (Tema) -> Unit,
    onVolver: () -> Unit,
    /** Cambió una clave, o lo que se sabe de ella: hay que volver a leer la configuración. */
    onCambio: () -> Unit,
    probador: ProbadorDeClaves = remember { ProbadorDeClaves() },
    contexto: Context = LocalContext.current,
    consultaDeSaldo: ConsultaDeSaldo = (contexto.applicationContext as app.reuniones.ReunionesApp).consultaDeSaldo,
    reuniones: Reuniones = (contexto.applicationContext as app.reuniones.ReunionesApp).reuniones,
    conversaciones: Conversaciones = (contexto.applicationContext as app.reuniones.ReunionesApp).conversaciones,
) {
    val scope = rememberCoroutineScope()
    // El Saldo se pide al abrir Ajustes y cada vez que cambia la clave. Sin clave de ElevenLabs no hay bloque.
    var cambios by remember { mutableStateOf(0) }
    var saldo by remember { mutableStateOf<EstadoDeSaldo?>(null) }
    LaunchedEffect(cambios) {
        saldo = if (ajustes.clave(Proveedor.ELEVENLABS) == null) null else {
            saldo = EstadoDeSaldo.Cargando
            consultaDeSaldo.consultar()
        }
    }
    val avisos = remember { mutableStateMapOf<Proveedor, AvisoDeClave>() }

    suspend fun probar(proveedor: Proveedor) {
        val clave = ajustes.clave(proveedor) ?: return
        val resultado = probador.probar(proveedor, clave)
        // Si mientras tanto se pegó otra clave, este resultado ya no dice nada.
        if (ajustes.clave(proveedor) != clave) return
        ajustes.anotar(proveedor, clave, resultado)
        avisos[proveedor] = AvisoDeClave.Prueba(resultado)
        onCambio()
    }

    fun pegar(proveedor: Proveedor) {
        val portapapeles = contexto.getSystemService(ClipboardManager::class.java)
        val pegado = portapapeles?.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
        if (pegado.isNullOrBlank()) {
            avisos[proveedor] = AvisoDeClave.PortapapelesVacio
        } else if (ajustes.guardar(proveedor, pegado)) {
            avisos[proveedor] = AvisoDeClave.Probando
            // Otra clave de ElevenLabs es otra cuenta: la lectura guardada ya no sirve.
            if (proveedor == Proveedor.ELEVENLABS) {
                consultaDeSaldo.descartar()
                cambios++
            }
            onCambio()
            // Recién guardada: se prueba sola, así se sabe enseguida si sirve.
            scope.launch { probar(proveedor) }
        } else {
            avisos[proveedor] = AvisoDeClave.NoSeGuardo
        }
    }

    // Al abrir, se prueban las claves guardadas: pudieron vencer desde la última vez. No gasta Saldo.
    LaunchedEffect(Unit) { Proveedor.entries.forEach { launch { probar(it) } } }

    ContenidoDeAjustes(
        // Mientras se prueba una clave recién pegada, su paso sigue abierto: todavía no se sabe si sirve.
        configuracion = configuracion.copy(
            elevenLabs = if (avisos[Proveedor.ELEVENLABS] == AvisoDeClave.Probando) EstadoDeClave.FALTA else configuracion.elevenLabs,
            anthropic = if (avisos[Proveedor.ANTHROPIC] == AvisoDeClave.Probando) EstadoDeClave.FALTA else configuracion.anthropic,
        ),
        modelo = modelo,
        vista = ajustes::vista,
        avisos = avisos,
        saldo = saldo,
        avisosDeSaldo = avisosDeSaldo,
        estadisticas = estadisticas,
        tema = tema,
        onTema = onTema,
        onVolver = onVolver,
        onPegar = ::pegar,
        onAbrir = contexto::abrirUrl,
        onBajarModelo = reuniones::descargarModelo,
        // Reuniones y Conversaciones: las dos vuelven a Sin transcribir al borrar el Modelo.
        reunionesQueUsanElModelo = { reuniones.reunionesQueUsanElModelo().size + conversaciones.queUsanElModelo().size },
        onBorrarModelo = {
            conversaciones.devolverLasDelModelo()
            reuniones.borrarModelo()
        },
    )
}

/** Lo que se ve de Ajustes. No guarda claves ni habla con nadie. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ContenidoDeAjustes(
    configuracion: Configuracion,
    modelo: EstadoDelModelo?,
    /** La clave oculta de cada servicio, o null si no hay. */
    vista: (Proveedor) -> String?,
    avisos: Map<Proveedor, AvisoDeClave>,
    saldo: EstadoDeSaldo?,
    avisosDeSaldo: List<AvisoDeSaldo>,
    estadisticas: EstadisticasGlobales,
    tema: Tema,
    onTema: (Tema) -> Unit,
    onVolver: () -> Unit,
    onPegar: (Proveedor) -> Unit,
    onAbrir: (String) -> Unit,
    onBajarModelo: () -> Unit,
    reunionesQueUsanElModelo: suspend () -> Int,
    onBorrarModelo: suspend () -> Unit,
) {
    val colores = Pizarra.colores
    BackHandler(onBack = onVolver)
    Scaffold(
        containerColor = colores.fondo,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ajustes), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onVolver) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.volver))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colores.fondo),
            )
        },
    ) { padding ->
        // Sin saber si está el Modelo no se sabe qué falta: se espera un instante en vez de mostrar un título equivocado.
        if (modelo == null) return@Scaffold
        val recorrido = rememberScrollState()
        val crecimientoDeSombra = with(LocalDensity.current) { 60.dp.toPx() }
        Box(Modifier.fillMaxSize().padding(padding)) {
        Column(Modifier.fillMaxSize().verticalScroll(recorrido)) {
            Encabezado(configuracion)
            Pasos(
                configuracion, modelo, vista, avisos, saldo, avisosDeSaldo,
                onPegar, onAbrir, onBajarModelo, reunionesQueUsanElModelo, onBorrarModelo,
            )
            Column(Modifier.padding(horizontal = 20.dp)) {
                if (configuracion.faltan.size < 2) {
                    Spacer(Modifier.height(16.dp))
                    Ayuda(stringResource(R.string.claves_cifradas))
                }
                Spacer(Modifier.height(32.dp))
                Seccion(stringResource(R.string.ajustes_otros))
                Text(
                    stringResource(R.string.ajustes_tema),
                    style = MaterialTheme.typography.titleMedium,
                    color = colores.tinta,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
                SelectorDeTema(tema, onTema)
                Spacer(Modifier.height(16.dp))
            }
            HorizontalDivider(color = colores.divisor)
            CostoDeTodas(estadisticas)
            HorizontalDivider(color = colores.divisor)
            Text(
                stringResource(R.string.ajustes_version_de, versionDeLaApp()),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 40.dp),
            )
        }
        BordeDelHeader(desplazado = { (recorrido.value / crecimientoDeSombra).coerceIn(0f, 1f) })
        }
    }
}

/** Cuánto falta, en grande, y qué puede hacer la app mientras tanto. */
@Composable
private fun Encabezado(configuracion: Configuracion) {
    val (titulo, texto) = when (configuracion.titulo) {
        TituloDeAjustes.LISTA -> R.string.ajustes_lista to R.string.ajustes_lista_texto
        TituloDeAjustes.FALTAN_DOS -> R.string.ajustes_faltan_dos to R.string.ajustes_faltan_dos_texto
        TituloDeAjustes.FALTA_UNO -> R.string.ajustes_falta_uno to
            if (configuracion.transcribe) R.string.ajustes_falta_resumir_texto else R.string.ajustes_falta_transcribir_texto
        TituloDeAjustes.ARREGLAR_UNA_CLAVE -> R.string.ajustes_arreglar_clave to when {
            configuracion.transcribe -> R.string.ajustes_no_resume_texto
            configuracion.resume -> R.string.ajustes_no_transcribe_texto
            else -> R.string.ajustes_no_hace_nada_texto
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .papelSuelto(Pizarra.colores.fondoTemas, semilla = 56, rasgadoArriba = false, pintado = avanceDeFranja(0))
            .padding(start = 20.dp, end = 20.dp, top = ALTO_BORDE_RASGADO + 18.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 14.dp),
    ) {
        Text(
            stringResource(titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = Pizarra.colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(6.dp))
        Text(stringResource(texto), style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta)
    }
}

/** El Costo de todas las Reuniones: una fila con el total que se abre con el detalle por servicio. */
@Composable
private fun CostoDeTodas(estadisticas: EstadisticasGlobales) {
    var abierto by rememberSaveable { mutableStateOf(false) }
    FilaPlegable(
        abierta = abierto,
        titulo = stringResource(R.string.ajustes_costo),
        onClick = { abierto = !abierto },
        detalle = {
            Ayuda(
                estadisticas.totalDolares?.let { stringResource(R.string.ajustes_costo_total, formatoDolares(it)) }
                    ?: stringResource(R.string.ajustes_costo_vacio),
            )
        },
    )
    Desplegable(abierto) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp)) {
            CostosPorServicio(estadisticas.elevenLabs, estadisticas.claude, estadisticas.totalDolares)
            if (estadisticas.reunionesSinDatos > 0) {
                Ayuda(pluralStringResource(R.plurals.ajustes_estadisticas_sin_datos, estadisticas.reunionesSinDatos, estadisticas.reunionesSinDatos))
                Spacer(Modifier.height(8.dp))
            }
            Ayuda(stringResource(R.string.estadisticas_nota, Precios.REVISADOS))
        }
    }
}

@Composable
private fun versionDeLaApp(): String {
    val contexto = LocalContext.current
    return remember {
        val info = contexto.packageManager.getPackageInfo(contexto.packageName, 0)
        val debug = contexto.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        info.versionName.orEmpty() + if (debug) " (debug)" else ""
    }
}

/** Título de sección con su trazo, como en el diseño. */
@Composable
private fun Seccion(titulo: String) {
    val colores = Pizarra.colores
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
        Trazo(colores.tinta, ancho = 34.dp, alto = 10.dp)
        Spacer(Modifier.width(12.dp))
        Text(
            titulo,
            style = MaterialTheme.typography.titleLarge,
            color = colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** Tres botones en fila: Sistema, Claro, Oscuro. El activo va relleno de tinta. El cambio es al instante. */
@Composable
private fun SelectorDeTema(tema: Tema, onTema: (Tema) -> Unit) {
    val colores = Pizarra.colores
    val forma = RoundedCornerShape(14.dp)
    // Con letra grande el nombre no entra al lado del ícono: va abajo.
    val letraGrande = LocalDensity.current.fontScale > 1.2f
    val opciones = listOf(
        Triple(Tema.SISTEMA, R.drawable.ic_brightness_auto, R.string.tema_sistema),
        Triple(Tema.CLARO, R.drawable.ic_light_mode, R.string.tema_claro),
        Triple(Tema.OSCURO, R.drawable.ic_dark_mode, R.string.tema_oscuro),
    )
    Row(
        Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        opciones.forEach { (valor, icono, nombre) ->
            val activo = tema == valor
            val fondo = if (activo) colores.tinta else colores.riel
            val contenido = if (activo) colores.fondo else colores.tinta
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp)
                    .volumen(forma, fondo, enTinta = activo)
                    .clip(forma)
                    .selectable(selected = activo, role = Role.RadioButton, onClick = { onTema(valor) })
                    .padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val dibujo = @Composable { Icon(painterResource(icono), contentDescription = null, tint = contenido, modifier = Modifier.size(20.dp)) }
                val texto = @Composable { Text(stringResource(nombre), style = MaterialTheme.typography.labelMedium, color = contenido, maxLines = 1) }
                if (letraGrande) {
                    Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        dibujo()
                        texto()
                    }
                } else {
                    dibujo()
                    Spacer(Modifier.width(6.dp))
                    texto()
                }
            }
        }
    }
}
