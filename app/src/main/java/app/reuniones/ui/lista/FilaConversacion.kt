package app.reuniones.ui.lista

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.reuniones.R
import app.reuniones.conversaciones.AvanceDeAudios
import app.reuniones.reuniones.EstadoReunion
import app.reuniones.reuniones.FilaDeConversacion
import app.reuniones.reuniones.hojaDeCalendario
import app.reuniones.ui.ChipEstado
import app.reuniones.ui.formatoDias
import app.reuniones.ui.formatoEntero
import app.reuniones.ui.procesando
import app.reuniones.ui.theme.Pizarra
import java.time.LocalDate

/** Una Conversación en la Lista: la misma fila que una Reunión, con la hoja en forma de globo de chat y banda violeta. */
@Composable
internal fun FilaConversacion(fila: FilaDeConversacion, onClick: () -> Unit) {
    val colores = Pizarra.colores
    val conversacion = fila.conversacion
    val primero = conversacion.primerMensaje.toLocalDate()
    val dia = conversacion.ultimoMensaje.toLocalDate()
    Row(
        Modifier.fillMaxWidth().background(colores.fondo).clickable(onClick = onClick)
            .padding(start = 12.dp, end = 20.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HojaDeUnaFila(
            hojaDeCalendario(primero, dia, hoy = LocalDate.now()),
            leida = formatoDias(primero, dia),
            banda = colores.conversacion,
            fondo = colores.chip,
            tintaDeLaBanda = colores.fondo,
            forma = GloboDeChat,
            abajo = COLA_DEL_GLOBO,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                conversacion.titulo,
                style = MaterialTheme.typography.titleMedium.copy(lineHeight = 20.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(Modifier.fillMaxWidth().padding(top = 2.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_chat),
                    contentDescription = stringResource(R.string.lista_conversacion),
                    tint = colores.tinta2,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    textoDeCuentas(conversacion.cantidadDeMensajes, conversacion.cantidadDeAudios),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colores.tinta2,
                    // Con la letra grande, los audios pasan al segundo renglón.
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Imanes(fila.autores, colores.fondo, R.plurals.cuenta_autores)
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp).heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                if (conversacion.estado == EstadoReunion.LISTA) {
                    // Lista sin Resumen: no había ningún texto que resumir.
                    val cuentas = fila.cuentas
                    if (cuentas != null) {
                        Cuentas(cuentas, Modifier.fillMaxWidth())
                    } else {
                        Text(stringResource(R.string.lista_sin_texto), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
                    }
                } else {
                    val avance = fila.avance
                    // Con letra grande, «Transcribiendo audio 3 de 6» pasa de renglón: el chip crece.
                    ChipEstado(conversacion.estado, if (avance == null) Modifier.height(24.dp) else Modifier, detalle = avance?.let { textoDeAvance(it) })
                    if (conversacion.estado.procesando()) {
                        Spacer(Modifier.width(12.dp))
                        Avance(quieto = conversacion.estado == EstadoReunion.ESPERANDO_PROCESAMIENTO, Modifier.weight(1f), avance?.fraccion)
                    }
                }
            }
        }
    }
}

/** "Transcribiendo audio 3 de 6". */
@Composable
internal fun textoDeAvance(avance: AvanceDeAudios): String = stringResource(R.string.transcribiendo_audio_de, avance.audio, avance.total)

/** "14 mensajes · 4 audios". Sin audios, solo los mensajes. */
@Composable
internal fun textoDeCuentas(mensajes: Int, audios: Int): String = listOfNotNull(
    pluralStringResource(R.plurals.cuenta_mensajes, mensajes, formatoEntero(mensajes.toLong())),
    if (audios > 0) pluralStringResource(R.plurals.cuenta_audios, audios, formatoEntero(audios.toLong())) else null,
).joinToString(" · ")

/** Lo que baja la cola del globo por debajo de la hoja. */
private val COLA_DEL_GLOBO = 8.dp

/** La hoja de calendario con una cola abajo a la izquierda. */
private object GloboDeChat : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val piso = size.height - COLA_DEL_GLOBO.toPx()
        val hoja = Path().apply { addRoundRect(RoundRect(0f, 0f, size.width, piso, CornerRadius(12.dp.toPx()))) }
        val cola = Path().apply {
            moveTo(12.dp.toPx(), piso - 2.dp.toPx())
            lineTo(12.dp.toPx(), size.height)
            lineTo(26.dp.toPx(), piso - 2.dp.toPx())
            close()
        }
        Outline.Generic(Path.combine(PathOperation.Union, hoja, cola))
    }
}