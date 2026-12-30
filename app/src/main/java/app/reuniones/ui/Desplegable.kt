package app.reuniones.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier

/** Lo que se abre y se cierra bajo una fila plegable. Todos los desplegables de la app se mueven igual. */
@Composable
internal fun Desplegable(abierto: Boolean, modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = abierto,
        modifier = modifier,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) { Column(content = contenido) }
}

/** El giro de la flecha de una fila plegable, en grados. Va junto con [Desplegable]. */
@Composable
internal fun giroDeFlecha(abierto: Boolean, gradosAbierta: Float = 180f, gradosCerrada: Float = 0f): State<Float> =
    animateFloatAsState(if (abierto) gradosAbierta else gradosCerrada, tween(250), label = "flecha")
