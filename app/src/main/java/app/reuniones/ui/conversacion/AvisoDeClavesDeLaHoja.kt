package app.reuniones.ui.conversacion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.PasoProcesamiento
import app.reuniones.ui.theme.Pizarra

/** Avisa qué claves faltan para esta Conversación. No impide crearla: espera y sigue sola cuando la clave está. */
@Composable
internal fun AvisoDeClavesDeLaHoja(pasos: List<PasoProcesamiento>) {
    if (pasos.isEmpty()) return
    val colores = Pizarra.colores
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.fillMaxWidth().background(colores.fondoPendientes, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        for (paso in pasos) {
            Text(
                stringResource(if (paso == PasoProcesamiento.TRANSCRIBIR) R.string.chat_falta_clave_nube else R.string.chat_falta_clave_resumen),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.pendientes,
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.chat_falta_clave_pie), style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
    }
}
