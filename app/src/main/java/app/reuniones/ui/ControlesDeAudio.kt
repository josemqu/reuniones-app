package app.reuniones.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.ui.theme.Pizarra
import java.time.Duration

/**
 * Los controles de un audio: Reproducir o Pausar, la barra de avance y «12:40 / 47:12».
 * Los usan el reproductor de una Grabación y el de cada audio de una Conversación.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ControlesDeAudio(
    sonando: Boolean,
    posicionMs: Int,
    totalMs: Int,
    onAlternar: () -> Unit,
    onIr: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /** Lo que lee TalkBack en la barra. Sin esto, nada. */
    descripcionDeLaBarra: String? = null,
) {
    val colores = Pizarra.colores
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val fuente = remember { MutableInteractionSource() }
        Box(
            Modifier
                .size(48.dp)
                .hundir(fuente)
                .volumen(CircleShape, colores.tinta, enTinta = true, altura = 3.dp)
                .clip(CircleShape)
                .clickable(fuente, ripple(), role = Role.Button, onClickLabel = stringResource(if (sonando) R.string.pausar else R.string.reproducir)) {
                    onAlternar()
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
            value = if (totalMs > 0) (posicionMs.toFloat() / totalMs).coerceIn(0f, 1f) else 0f,
            onValueChange = { fraccion -> onIr((fraccion * totalMs).toInt()) },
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
            modifier = Modifier
                .weight(1f)
                .then(if (descripcionDeLaBarra != null) Modifier.semantics { contentDescription = descripcionDeLaBarra } else Modifier),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(
                R.string.reproductor_tiempo,
                formatoDuracion(Duration.ofMillis(posicionMs.toLong())),
                formatoDuracion(Duration.ofMillis(totalMs.toLong())),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = colores.tinta2,
        )
    }
}
