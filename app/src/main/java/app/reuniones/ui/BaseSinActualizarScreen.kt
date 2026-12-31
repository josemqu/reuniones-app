package app.reuniones.ui

import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.datos.EstadoDeLaBase
import app.reuniones.ui.theme.Pizarra

/** Ocupa todo: sin la base actualizada no hay nada más que mostrar, y una Lista vacía asustaría. */
@Composable
fun BaseSinActualizarScreen(estado: EstadoDeLaBase.NoSePudo, onReintentar: () -> Unit) {
    val colores = Pizarra.colores
    Column(
        Modifier
            .fillMaxSize()
            .background(colores.fondo)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // El título de al lado dice lo mismo que el ícono.
        Icon(painterResource(R.drawable.ic_error), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(48.dp))
        Text(
            stringResource(if (estado.faltan == null) R.string.base_sin_actualizar_titulo else R.string.base_sin_espacio_titulo),
            style = MaterialTheme.typography.headlineMedium,
            color = colores.tinta,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            if (estado.faltan == null) {
                stringResource(R.string.base_sin_actualizar_texto)
            } else {
                stringResource(R.string.base_sin_espacio_texto, Formatter.formatShortFileSize(LocalContext.current, estado.faltan))
            },
            style = MaterialTheme.typography.bodyLarge,
            color = colores.tinta,
            textAlign = TextAlign.Center,
        )
        BotonDeTinta(stringResource(R.string.reintentar), onReintentar, Modifier.fillMaxWidth(), alto = 56.dp)
        // Se puede copiar, para mandarlo a quien arregla la app.
        SelectionContainer {
            Text(
                stringResource(R.string.base_detalle, estado.detalle),
                style = MaterialTheme.typography.bodyMedium,
                color = colores.tinta2,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
