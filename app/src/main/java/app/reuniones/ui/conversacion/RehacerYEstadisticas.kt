package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.ActividadDeAutor
import app.reuniones.conversaciones.EstadisticasDeConversacion
import app.reuniones.reuniones.AvisoDeRehacer
import app.reuniones.reuniones.AvisoDeTranscribirEnLaNube
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.DialogoDePapel
import app.reuniones.ui.RehacerResumenDialog
import app.reuniones.ui.formatoDolaresAproximados
import app.reuniones.ui.formatoEntero
import app.reuniones.ui.reunion.SeccionEstadisticas
import app.reuniones.ui.theme.Pizarra

/**
 * Lo que una Conversación ya hecha le suma a su pantalla: sus Estadísticas y los dos avisos de volver a hacer su trabajo.
 * Un aviso vacío (null) es que ahora no se puede, y su opción no aparece.
 */
data class ComplementosDeConversacion(
    val estadisticas: EstadisticasDeConversacion = EstadisticasDeConversacion(),
    val avisoDeRehacer: AvisoDeRehacer? = null,
    val onRehacerResumen: () -> Unit = {},
    val avisoDeTranscribirEnLaNube: AvisoDeTranscribirEnLaNube? = null,
    val onTranscribirEnLaNube: () -> Unit = {},
)

/** Qué ventana de aviso está abierta. */
enum class PedidoDeAviso { REHACER, TRANSCRIBIR_EN_LA_NUBE }

/** Las Estadísticas al final del Resumen: un solo Costo y, por Autor, cuántos mensajes y audios mandó. */
@Composable
fun SeccionEstadisticasDeConversacion(estadisticas: EstadisticasDeConversacion) =
    SeccionEstadisticas(estadisticas.costo) { FilaAutores(estadisticas.autores) }

@Composable
private fun FilaAutores(autores: List<ActividadDeAutor>) {
    val colores = Pizarra.colores
    Column {
        Text(
            stringResource(R.string.estadisticas_autores),
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta,
            modifier = Modifier.padding(top = 12.dp),
        )
        if (autores.isEmpty()) {
            Text(stringResource(R.string.estadisticas_sin_datos), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
        autores.forEach { autor ->
            val cuenta = stringResource(
                R.string.estadisticas_autor_cuenta,
                pluralStringResource(R.plurals.cuenta_mensajes, autor.mensajes, formatoEntero(autor.mensajes.toLong())),
                pluralStringResource(R.plurals.cuenta_audios, autor.audios, formatoEntero(autor.audios.toLong())),
            )
            // Con letra grande, la cuenta pasa abajo del nombre.
            Column(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 4.dp).semantics(mergeDescendants = true) {}) {
                Row(verticalAlignment = Alignment.Top) {
                    Text(autor.nombre, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2, modifier = Modifier.weight(1f))
                    Spacer(Modifier.width(12.dp))
                    Text(cuenta, style = MaterialTheme.typography.bodyLarge, color = colores.tinta)
                }
            }
        }
        HorizontalDivider(color = colores.divisor, modifier = Modifier.padding(top = 12.dp))
    }
}

/** Las opciones del menú para rehacer el Resumen y para transcribir en la nube, solo las que se pueden ahora. */
@Composable
fun OpcionesDeRehacer(complementos: ComplementosDeConversacion, alElegir: (PedidoDeAviso) -> Unit) {
    if (complementos.avisoDeRehacer != null) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.rehacer_resumen)) },
            onClick = { alElegir(PedidoDeAviso.REHACER) },
        )
    }
    if (complementos.avisoDeTranscribirEnLaNube != null) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.transcribir_en_la_nube)) },
            onClick = { alElegir(PedidoDeAviso.TRANSCRIBIR_EN_LA_NUBE) },
        )
    }
}

/** La ventana del aviso que se pidió, con el mismo texto de precio y Tareas que se pierden que en una Reunión. */
@Composable
fun AvisosDeRehacer(complementos: ComplementosDeConversacion, pedido: PedidoDeAviso?, onCerrar: () -> Unit) {
    val rehacer = complementos.avisoDeRehacer
    val nube = complementos.avisoDeTranscribirEnLaNube
    if (pedido == PedidoDeAviso.REHACER && rehacer != null) RehacerResumenDialog(
        aviso = rehacer,
        onRehacer = {
            onCerrar()
            complementos.onRehacerResumen()
        },
        onCancelar = onCerrar,
    )
    if (pedido == PedidoDeAviso.TRANSCRIBIR_EN_LA_NUBE && nube != null) TranscribirAudiosEnLaNubeDialog(
        aviso = nube,
        onTranscribir = {
            onCerrar()
            complementos.onTranscribirEnLaNube()
        },
        onCancelar = onCerrar,
    )
}

/** Avisa que transcribir en la nube reemplaza las Transcripciones y el Resumen, y cuánto cuesta, antes de pedirlo. */
@Composable
fun TranscribirAudiosEnLaNubeDialog(aviso: AvisoDeTranscribirEnLaNube, onTranscribir: () -> Unit, onCancelar: () -> Unit) {
    val perdes = when (aviso.tareasHechas) {
        0 -> null
        1 -> stringResource(R.string.rehacer_resumen_perdes_una)
        else -> stringResource(R.string.rehacer_resumen_perdes, aviso.tareasHechas)
    }
    val texto = listOfNotNull(
        stringResource(
            if (aviso.conservaLoTranscrito) R.string.transcribir_lo_que_falta_en_la_nube_texto else R.string.transcribir_audios_en_la_nube_texto,
        ),
        perdes,
        stringResource(R.string.rehacer_resumen_costo, formatoDolaresAproximados(aviso.dolares)),
    ).joinToString(" ")
    DialogoDePapel(
        titulo = stringResource(R.string.transcribir_en_la_nube_titulo),
        onCancelar = onCancelar,
        botones = {
            BotonPlano(stringResource(R.string.cancelar), onCancelar)
            BotonDeTinta(stringResource(R.string.transcribir_en_la_nube_boton), onTranscribir)
        },
    ) { Text(texto, style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta2) }
}
