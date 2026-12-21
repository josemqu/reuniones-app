package app.reuniones.ui.lista

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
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
import app.reuniones.reuniones.TareaAbierta
import app.reuniones.reuniones.hablanteDeResponsable
import app.reuniones.ui.Trazo
import app.reuniones.ui.colorDeHablante
import app.reuniones.ui.EscuchaDeMenciones
import app.reuniones.ui.TextoConMencion
import app.reuniones.ui.theme.Pizarra

/** Cuántas Tareas abiertas se ven antes de «Ver las N Tareas». */
private const val TAREAS_VISIBLES = 3

/** «Tareas abiertas · N» con 3 Tareas y «Ver las N Tareas». */
@Composable
internal fun TareasAbiertasBloque(
    tareas: List<TareaAbierta>,
    verTodas: Boolean,
    onVerTodas: () -> Unit,
    onMarcar: (TareaAbierta) -> Unit,
    onAbrir: (Reunion) -> Unit,
    onAbrirMencion: (Reunion, Mencion) -> Unit = { reunion, _ -> onAbrir(reunion) },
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
                FilaTareaAbierta(abierta, onMarcar = { onMarcar(abierta) }, onAbrir = { onAbrir(abierta.reunion) }, onAbrirMencion = { onAbrirMencion(abierta.reunion, it) })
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
private fun FilaTareaAbierta(abierta: TareaAbierta, onMarcar: () -> Unit, onAbrir: () -> Unit, onAbrirMencion: (Mencion) -> Unit) {
    val colores = Pizarra.colores
    val tarea = abierta.conNombres
    val marcarHecha = stringResource(R.string.tarea_marcar_hecha, tarea.descripcion)
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(
            checked = false,
            onCheckedChange = { onMarcar() },
            modifier = Modifier.semantics { contentDescription = marcarHecha },
            colors = CheckboxDefaults.colors(uncheckedColor = colores.tinta2, checkedColor = colores.tareas),
        )
        if (abierta.tarea.responsable != null) {
            ImanDeResponsable(abierta.tarea.responsable, tarea.responsable.orEmpty(), Modifier.padding(end = 10.dp))
        }
        Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onAbrir).padding(vertical = 6.dp, horizontal = 4.dp)) {
            TextoConMencion(
                tarea.descripcion, abierta.tarea.mencion, colores.tareas,
                abierta.tarea.mencion?.let { mencion ->
                    EscuchaDeMenciones(
                        suena = { false },
                        onTocar = { onAbrirMencion(mencion) },
                        conAudio = abierta.reunion.rutaGrabacion != null,
                    )
                },
                estilo = MaterialTheme.typography.bodyLarge,
                color = colores.tinta,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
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

/** Imán de 22 dp del responsable de una Tarea: el color sale de su número ("Hablante 2"); la inicial, de su nombre. */
@Composable
private fun ImanDeResponsable(responsableGuardado: String, nombre: String, modifier: Modifier = Modifier) {
    ImanDeNumero(hablanteDeResponsable(responsableGuardado), nombre.firstOrNull()?.uppercase().orEmpty(), modifier)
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
    val conBorde = if (borde != null) modifier.size(tamano).background(borde, CircleShape).padding(2.dp) else modifier.size(tamano)
    Box(conBorde.background(fondo, CircleShape), contentAlignment = Alignment.Center) {
        Text(
            inicial,
            style = if (borde != null) MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp, lineHeight = 11.sp) else MaterialTheme.typography.labelSmall,
            color = colores.inicialIman,
        )
    }
}
