package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.PermisoDeTranscribir
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.ui.OpcionConRadio
import app.reuniones.ui.formatoDolares
import app.reuniones.ui.formatoDuracion
import app.reuniones.ui.formatoMegabytes
import app.reuniones.ui.theme.Pizarra

/** «¿Transcribís los 6 audios?»: una sola respuesta para todos. [onElegir] recibe null con «Ahora no». */
@Composable
internal fun PermisoDeAudios(permiso: PermisoDeTranscribir, onElegir: (FormaDeTranscripcion?) -> Unit) {
    Text(
        pluralStringResource(R.plurals.permiso_audios_titulo, permiso.audios, permiso.audios),
        style = MaterialTheme.typography.titleMedium,
        color = Pizarra.colores.tinta,
        modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(8.dp))
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OpcionConRadio(
            titulo = stringResource(R.string.forma_telefono),
            detalle = listOfNotNull(
                if (permiso.modeloListo) null else stringResource(R.string.forma_telefono_sin_modelo, formatoMegabytes(permiso.pesoDelModelo)),
                stringResource(R.string.permiso_audios_telefono, formatoDuracion(permiso.tiempoEnElTelefono)),
            ).joinToString("\n"),
            icono = R.drawable.ic_smartphone,
            elegida = permiso.forma == FormaDeTranscripcion.EN_EL_TELEFONO,
            onClick = { onElegir(FormaDeTranscripcion.EN_EL_TELEFONO) },
        )
        OpcionConRadio(
            titulo = stringResource(R.string.forma_nube),
            detalle = stringResource(
                R.string.permiso_audios_nube,
                // "Unos menos de US$ 0,01" no se entiende.
                formatoDolares(permiso.dolares).let { if (it.startsWith("menos")) it.replaceFirstChar(Char::uppercase) else "Unos $it" },
                formatoDuracion(permiso.tiempoEnLaNube),
            ),
            icono = R.drawable.ic_cloud,
            elegida = permiso.forma == FormaDeTranscripcion.EN_LA_NUBE,
            onClick = { onElegir(FormaDeTranscripcion.EN_LA_NUBE) },
        )
        OpcionConRadio(
            titulo = stringResource(R.string.ahora_no),
            detalle = stringResource(R.string.permiso_audios_ahora_no),
            icono = null,
            elegida = permiso.forma == null,
            onClick = { onElegir(null) },
        )
    }
}
