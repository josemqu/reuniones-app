package app.reuniones.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.PruebaDeClave
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.ui.theme.Pizarra

/** Lo último que pasó con una clave desde que se abrió Ajustes. */
internal sealed interface AvisoDeClave {
    data object NoSeGuardo : AvisoDeClave
    data object PortapapelesVacio : AvisoDeClave
    /** Recién pegada: se está probando. */
    data object Probando : AvisoDeClave
    data class Prueba(val resultado: PruebaDeClave) : AvisoDeClave
}

/** El servicio reconoció la clave pero no la deja usar: no alcanza con volver a pegarla. */
internal val RECHAZOS = setOf(PruebaDeClave.SIN_CREDITOS, PruebaDeClave.SIN_PERMISO, PruebaDeClave.RECHAZADA)

internal fun textoDeRechazo(resultado: PruebaDeClave): Int = when (resultado) {
    PruebaDeClave.SIN_CREDITOS -> R.string.clave_sin_creditos
    PruebaDeClave.SIN_PERMISO -> R.string.clave_sin_permiso
    else -> R.string.clave_rechazada
}

/** La clave de un servicio: sin clave, un botón para pegarla; con clave, el campo, si funciona y «Cambiar». */
@Composable
internal fun BloqueClave(
    servicio: String,
    vista: String?,
    estado: EstadoDeClave,
    aviso: AvisoDeClave?,
    onPegar: () -> Unit,
    onConseguir: () -> Unit,
) {
    val probando = aviso == AvisoDeClave.Probando
    val invalida = estado == EstadoDeClave.INVALIDA && !probando
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (vista != null) Campo(vista, invalida, onCambiar = onPegar.takeIf { !probando && !invalida })
        when {
            aviso == AvisoDeClave.NoSeGuardo -> Nota(stringResource(R.string.clave_no_se_guardo), TipoDeNota.MAL)
            aviso == AvisoDeClave.PortapapelesVacio -> Nota(stringResource(R.string.clave_portapapeles_vacio), TipoDeNota.MAL)
            probando -> Nota(stringResource(R.string.clave_probando), TipoDeNota.QUIETA)
            vista == null -> Unit
            invalida -> Nota(stringResource(R.string.clave_no_es_valida_texto, servicio), TipoDeNota.MAL)
            aviso is AvisoDeClave.Prueba && aviso.resultado in RECHAZOS -> Nota(stringResource(textoDeRechazo(aviso.resultado)), TipoDeNota.MAL)
            aviso == AvisoDeClave.Prueba(PruebaDeClave.FUNCIONA) -> Nota(stringResource(R.string.clave_funciona), TipoDeNota.BIEN)
            aviso is AvisoDeClave.Prueba -> Nota(stringResource(R.string.clave_no_se_probo), TipoDeNota.QUIETA)
            else -> Nota(stringResource(R.string.clave_guardada_estado), TipoDeNota.BIEN)
        }
        if (vista == null || invalida) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BotonPrincipal(
                    if (invalida) stringResource(R.string.clave_pegar_de_nuevo) else stringResource(R.string.clave_pegar_de, servicio),
                    onPegar,
                )
                BotonDeTexto(stringResource(R.string.clave_conseguir), onConseguir, afuera = true)
            }
        }
    }
}

@Composable
private fun Campo(vista: String, conError: Boolean, onCambiar: (() -> Unit)?) {
    val colores = Pizarra.colores
    val forma = MaterialTheme.shapes.small
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .clip(forma)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (conError) 2.dp else 1.dp, if (conError) colores.pendientes else colores.divisor, forma)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_key), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(24.dp))
        Spacer(Modifier.width(12.dp))
        Text(vista, style = MaterialTheme.typography.bodyLarge, color = colores.tinta, modifier = Modifier.weight(1f))
        if (onCambiar != null) BotonDeTexto(stringResource(R.string.clave_cambiar_boton), onCambiar)
    }
}

/** BIEN: tilde. MAL: rojo con ícono. QUIETA: gris, sin ícono. */
internal enum class TipoDeNota { BIEN, MAL, QUIETA }

/** Una línea de estado. El lector de pantalla la lee cuando cambia. */
@Composable
internal fun Nota(texto: String, tipo: TipoDeNota) {
    val colores = Pizarra.colores
    val color = when (tipo) {
        TipoDeNota.BIEN -> colores.tinta
        TipoDeNota.MAL -> colores.pendientes
        TipoDeNota.QUIETA -> colores.tinta2
    }
    Row(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
        when (tipo) {
            TipoDeNota.BIEN -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            TipoDeNota.MAL -> Icon(painterResource(R.drawable.ic_error), contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            TipoDeNota.QUIETA -> Unit
        }
        if (tipo != TipoDeNota.QUIETA) Spacer(Modifier.width(8.dp))
        Text(texto, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/** Una explicación corta en letra chica. */
@Composable
internal fun Ayuda(texto: String) {
    Text(texto, style = MaterialTheme.typography.bodyMedium, color = Pizarra.colores.tinta2)
}

/** El botón relleno de tinta, a todo el ancho. */
@Composable
internal fun BotonPrincipal(texto: String, onClick: () -> Unit) {
    val colores = Pizarra.colores
    Button(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(containerColor = colores.tinta, contentColor = colores.fondo),
    ) { Text(texto, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
}

/** Un botón de texto. [afuera]: abre el navegador, y lo dice con un ícono. */
@Composable
internal fun BotonDeTexto(texto: String, onClick: () -> Unit, afuera: Boolean = false) {
    val colores = Pizarra.colores
    TextButton(
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(horizontal = 4.dp),
        shape = MaterialTheme.shapes.small,
    ) {
        Text(texto, style = MaterialTheme.typography.labelLarge, color = colores.tareas)
        if (afuera) {
            Spacer(Modifier.width(8.dp))
            Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, tint = colores.tareas, modifier = Modifier.size(18.dp))
        }
    }
}
