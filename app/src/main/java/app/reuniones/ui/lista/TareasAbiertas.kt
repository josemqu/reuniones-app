package app.reuniones.ui.lista

import app.reuniones.ui.ABAJO_DE_PAPEL_SUELTO
import app.reuniones.ui.ARRIBA_DE_PAPEL_SUELTO
import app.reuniones.ui.avanceDeFranja
import app.reuniones.ui.papelSuelto
import app.reuniones.ui.planoConSombra
import kotlinx.coroutines.delay
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import app.reuniones.ui.avanceDelTachado
import app.reuniones.ui.CasillaDeFila
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import app.reuniones.ui.Llegada
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.reuniones.Mencion
import app.reuniones.reuniones.Reunion
import app.reuniones.conversaciones.Conversacion
import app.reuniones.reuniones.TareaAbierta
import app.reuniones.reuniones.TareaAbiertaDeConversacion
import app.reuniones.reuniones.TareaAbiertaDeReunion
import app.reuniones.reuniones.hablanteDeResponsable
import app.reuniones.ui.Trazo
import app.reuniones.ui.colorDeHablante
import app.reuniones.ui.EscuchaDeMenciones
import app.reuniones.ui.TextoConMencion
import app.reuniones.ui.theme.Pizarra

/** Cuántas Tareas abiertas se ven antes de «Ver las N Tareas». */
private const val TAREAS_VISIBLES = 3

/** Lo que tardan el tilde y la raya, más un momento para verlos. */
private const val ESPERA_AL_TILDAR_MS = 900L

/** El papel se pinta una vez por apertura de la app, no cada vez que se vuelve a la Lista. */
private var franjaPintada = false

/** «Tareas abiertas · N» con 3 Tareas y «Ver las N Tareas». */
@Composable
internal fun TareasAbiertasBloque(
    tareas: List<TareaAbierta>,
    verTodas: Boolean,
    onVerTodas: () -> Unit,
    onMarcar: (TareaAbierta) -> Unit,
    onAbrir: (Reunion) -> Unit,
    onAbrirMencion: (Reunion, Mencion) -> Unit = { reunion, _ -> onAbrir(reunion) },
    onAbrirConversacion: (Conversacion) -> Unit = {},
) {
    val colores = Pizarra.colores
    val pintar = remember { !franjaPintada }
    SideEffect { franjaPintada = true }
    // Un papel rasgado arriba y abajo. Al marcar una Tarea, se achica con suavidad.
    Column(
        Modifier.fillMaxWidth().papelSuelto(colores.fondoTareas, semilla = 40, pintado = avanceDeFranja(0, pintar))
            .animateContentSize(tween(300, easing = Llegada))
            .padding(start = 20.dp, end = 20.dp, top = ARRIBA_DE_PAPEL_SUELTO + 10.dp, bottom = ABAJO_DE_PAPEL_SUELTO + 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Trazo(colores.tareas, ancho = 34.dp, alto = 10.dp)
            Text(
                stringResource(R.string.tareas_abiertas, tareas.size),
                style = MaterialTheme.typography.titleLarge,
                color = colores.tareas,
            )
        }
        val visibles = if (verTodas) tareas else tareas.take(TAREAS_VISIBLES)
        visibles.forEach { abierta ->
            key(abierta.clave(), abierta.indice) {
                FilaTareaAbierta(
                    abierta,
                    onMarcar = { onMarcar(abierta) },
                    onAbrir = {
                        when (abierta) {
                            is TareaAbiertaDeReunion -> onAbrir(abierta.reunion)
                            is TareaAbiertaDeConversacion -> onAbrirConversacion(abierta.conversacion)
                        }
                    },
                    // La Mención de una Conversación es un mensaje: de acá se abre la Conversación, no el mensaje.
                    onAbrirMencion = { if (abierta is TareaAbiertaDeReunion) onAbrirMencion(abierta.reunion, it) else onAbrirConversacion((abierta as TareaAbiertaDeConversacion).conversacion) },
                )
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
    }
}

@Composable
private fun FilaTareaAbierta(abierta: TareaAbierta, onMarcar: () -> Unit, onAbrir: () -> Unit, onAbrirMencion: (Mencion) -> Unit) {
    val colores = Pizarra.colores
    val tarea = abierta.conNombres
    val marcarHecha = stringResource(R.string.tarea_marcar_hecha, tarea.descripcion)
    // La Tarea se va de la lista al guardarse como hecha: antes se ve el tilde y la raya. Destildarla en ese rato lo deshace.
    var tildada by remember { mutableStateOf(false) }
    val tachado by avanceDelTachado(tildada)
    val marcar by rememberUpdatedState(onMarcar)
    if (tildada) {
        DisposableEffect(Unit) {
            // Si la fila deja de verse antes de tiempo, se guarda igual.
            onDispose { if (tildada) marcar() }
        }
        LaunchedEffect(Unit) {
            delay(ESPERA_AL_TILDAR_MS)
            marcar()
        }
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.Top) {
        CasillaDeFila(
            tildada, colores.tareas,
            Modifier.semantics { contentDescription = marcarHecha },
            orden = abierta.indice,
            onCambio = { tildada = it },
        )
        val responsable = abierta.tarea.responsable
        if (responsable != null) {
            ImanDeResponsable(responsable, tarea.responsable.orEmpty(), abierta.palabraDeResponsable, Modifier.padding(top = 13.dp, end = 10.dp))
        }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onAbrir).padding(start = if (abierta.tarea.responsable != null) 4.dp else 0.dp, end = 4.dp, top = 15.dp, bottom = 8.dp)) {
            // Como en el Resumen: quién, cuándo y de qué Reunión, arriba; abajo quedaban pegados al chip de la hora.
            val origen = when (abierta) {
                is TareaAbiertaDeReunion -> abierta.reunion.titulo ?: stringResource(R.string.reunion_sin_titulo)
                is TareaAbiertaDeConversacion -> abierta.conversacion.titulo
            }
            Text(
                listOfNotNull(tarea.responsable, tarea.fecha, origen).joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = colores.tinta2,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            TextoConMencion(
                tarea.descripcion, abierta.tarea.mencion, colores.tareas,
                // Solo las Reuniones tienen la Mención con su chip: la de una Conversación se ve en su Resumen.
                if (abierta is TareaAbiertaDeReunion) {
                    abierta.tarea.mencion?.let { mencion ->
                        EscuchaDeMenciones(
                            suena = { false },
                            onTocar = { onAbrirMencion(mencion) },
                            conAudio = abierta.reunion.rutaGrabacion != null,
                        )
                    }
                } else {
                    null
                },
                estilo = MaterialTheme.typography.bodyLarge,
                color = if (tildada) colores.tinta2 else colores.tinta,
                tachado = tachado,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Identifica el origen de una Tarea en la Lista: una Reunión y una Conversación pueden tener el mismo id. */
private fun TareaAbierta.clave(): String = when (this) {
    is TareaAbiertaDeReunion -> "reunion-${reunion.id}"
    is TareaAbiertaDeConversacion -> "conversacion-${conversacion.id}"
}

/** Imán de 22 dp del responsable de una Tarea: el color sale de su número ("Hablante 2"); la inicial, de su nombre. */
@Composable
private fun ImanDeResponsable(responsableGuardado: String, nombre: String, palabra: String, modifier: Modifier = Modifier) {
    ImanDeNumero(hablanteDeResponsable(responsableGuardado, palabra), nombre.firstOrNull()?.uppercase().orEmpty(), modifier)
}

/** Imán de 22 dp: el color del Hablante [numero] (o el de las Tareas, si no se sabe) y una [inicial]. */
@Composable
internal fun ImanDeNumero(
    numero: Int?,
    inicial: String,
    modifier: Modifier = Modifier,
    tamano: Dp = 22.dp,
    borde: Color? = null,
) {
    val colores = Pizarra.colores
    val fondo = if (numero != null) colorDeHablante(numero) else colores.tareas
    val conBorde = if (borde != null) modifier.size(tamano).planoConSombra(CircleShape, borde).padding(2.dp).background(fondo, CircleShape) else modifier.size(tamano).planoConSombra(CircleShape, fondo)
    Box(conBorde, contentAlignment = Alignment.Center) {
        Text(
            inicial,
            style = if (borde != null) MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 11.sp) else MaterialTheme.typography.labelSmall,
            color = colores.inicialIman,
        )
    }
}
