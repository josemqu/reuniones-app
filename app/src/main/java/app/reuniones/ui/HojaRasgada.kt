package app.reuniones.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.ui.theme.Pizarra
import kotlinx.coroutines.launch

/**
 * Una hoja de papel que sube desde abajo, rasgada en su borde de arriba. Deslizarla hacia abajo o tocar afuera es [onCerrar].
 * El contenido recibe `bajarY`: baja la hoja y después hace lo que se le pide.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HojaRasgada(onCerrar: () -> Unit, contenido: @Composable ColumnScope.(bajarY: (() -> Unit) -> Unit) -> Unit) {
    val colores = Pizarra.colores
    val estado = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val alcance = rememberCoroutineScope()
    var bajando by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onCerrar,
        sheetState = estado,
        shape = RectangleShape,
        containerColor = Color.Transparent,
        contentColor = colores.tinta,
        dragHandle = null,
        contentWindowInsets = { WindowInsets.statusBars },
    ) {
        Column(
            Modifier.fillMaxWidth().papelDesdeAbajo(colores.fondo, semilla = 60)
                .padding(top = ARRIBA_DE_PAPEL_SUELTO)
                .imePadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 20.dp),
        ) {
            contenido { despues ->
                // Un segundo toque mientras baja no repite la acción.
                if (!bajando) {
                    bajando = true
                    alcance.launch { estado.hide() }.invokeOnCompletion { despues() }
                }
            }
        }
    }
}

/** Una pregunta corta en un papel rasgado, en el centro de la pantalla. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DialogoDePapel(
    titulo: String,
    onCancelar: () -> Unit,
    botones: @Composable () -> Unit,
    contenido: @Composable ColumnScope.() -> Unit,
) {
    val colores = Pizarra.colores
    BasicAlertDialog(onDismissRequest = onCancelar) {
        Column(
            Modifier.fillMaxWidth().papelSuelto(colores.fondo, semilla = 70) { 1f }
                .padding(top = ARRIBA_DE_PAPEL_SUELTO, bottom = ABAJO_DE_PAPEL_SUELTO)
                .padding(start = 24.dp, end = 24.dp, top = 14.dp, bottom = 4.dp),
        ) {
            Text(titulo, style = MaterialTheme.typography.headlineSmall, color = colores.tinta, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(10.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), content = contenido)
            Spacer(Modifier.height(18.dp))
            FilaDeBotones(botones)
        }
    }
}

/** Botones a la derecha. Si no entran en un renglón, pasan al siguiente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilaDeBotones(botones: @Composable () -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp, androidx.compose.ui.Alignment.End),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { botones() }
}
