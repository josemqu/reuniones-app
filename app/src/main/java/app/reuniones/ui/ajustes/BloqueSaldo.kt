package app.reuniones.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.reuniones.EstadoDeSaldo
import app.reuniones.reuniones.Saldo
import app.reuniones.ui.formatoCuandoSeLeyo
import app.reuniones.ui.formatoEntero
import app.reuniones.ui.formatoHorasDeAudio
import app.reuniones.ui.formatoRenovacion
import app.reuniones.ui.theme.Pizarra
import java.time.Instant

/**
 * El Saldo de ElevenLabs debajo de la clave: horas de audio grandes, barra de lo que queda del tope,
 * créditos chicos y fecha de renovación. Mientras carga, esqueletos en lugar del número y del detalle.
 */
@Composable
fun BloqueSaldo(estado: EstadoDeSaldo, ahora: Instant = Instant.now(), onAbrirClaves: () -> Unit = {}) {
    val colores = Pizarra.colores
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        HorizontalDivider(color = colores.divisor, thickness = 1.dp)
        Spacer(Modifier.height(10.dp))
        when (estado) {
            EstadoDeSaldo.Cargando -> {
                Rotulo(stringResource(R.string.saldo_rotulo), null)
                Spacer(Modifier.height(6.dp))
                Esqueleto(Modifier.fillMaxWidth(0.46f).height(22.dp))
                Spacer(Modifier.height(10.dp))
                Barra(0f)
                Spacer(Modifier.height(8.dp))
                Esqueleto(Modifier.fillMaxWidth(0.7f).height(12.dp))
            }
            is EstadoDeSaldo.Disponible ->
                Lectura(estado.saldo, stringResource(R.string.saldo_renueva, formatoRenovacion(estado.saldo.renovacion)))
            is EstadoDeSaldo.SinConexion -> {
                val ultima = estado.ultima
                if (ultima == null) Mensaje(R.string.saldo_sin_conexion)
                else Lectura(
                    ultima.saldo,
                    stringResource(R.string.saldo_sin_conexion_dato, formatoCuandoSeLeyo(ultima.leidaEn, ahora)),
                )
            }
            EstadoDeSaldo.SinPermiso -> {
                Mensaje(R.string.saldo_sin_permiso)
                Box(
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onAbrirClaves),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(stringResource(R.string.saldo_abrir_claves), style = MaterialTheme.typography.labelLarge, color = colores.tareas)
                }
            }
            EstadoDeSaldo.NoDisponible -> Mensaje(R.string.saldo_no_disponible)
        }
    }
}

/** URL de la consola de Anthropic donde se ve el Saldo. */
internal const val CONSOLA_ANTHROPIC = "https://console.anthropic.com/settings/billing"

/** URL de ElevenLabs donde se ven y se crean las claves de la API. */
internal const val CLAVES_ELEVENLABS = "https://elevenlabs.io/app/settings/api-keys"

/** Abre [url] en el navegador. */
internal fun Context.abrirUrl(url: String) = startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

/**
 * El Saldo de Anthropic debajo de su clave. Anthropic no lo informa: el bloque lo dice
 * y da un enlace a la consola. La marca «Sin Saldo» se muestra en el campo de la clave, no acá.
 */
@Composable
fun BloqueSaldoAnthropic() {
    val colores = Pizarra.colores
    val contexto = LocalContext.current
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        HorizontalDivider(color = colores.divisor, thickness = 1.dp)
        Spacer(Modifier.height(10.dp))
        Rotulo(stringResource(R.string.saldo_rotulo), null)
        Text(
            stringResource(R.string.saldo_anthropic_no_informa),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.tinta,
            modifier = Modifier.padding(top = 4.dp),
        )
        TextButton(
            onClick = { contexto.abrirUrl(CONSOLA_ANTHROPIC) },
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(painterResource(R.drawable.ic_open_in_new), contentDescription = null, tint = colores.tinta, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.saldo_anthropic_enlace), style = MaterialTheme.typography.labelMedium, color = colores.tinta)
        }
    }
}

/** El Saldo leído: horas de audio, barra, créditos y [derecha] (la renovación, o de cuándo es el dato). */
@Composable
private fun Lectura(saldo: Saldo, derecha: String) {
    val colores = Pizarra.colores
    // Saldo bajo: rótulo, número y barra en la tinta roja, con ícono de advertencia (el rojo nunca va solo).
    val numero = if (saldo.esBajo) colores.pendientes else colores.tinta
    if (saldo.esBajo) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.saldo_rotulo_bajo), style = MaterialTheme.typography.bodyMedium, color = colores.pendientes)
            }
            Text(derecha, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
    } else {
        Rotulo(stringResource(R.string.saldo_rotulo), derecha)
    }
    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)) {
        Text(formatoHorasDeAudio(saldo.minutosDeAudio), style = MaterialTheme.typography.titleLarge, color = numero)
        Text(
            " " + stringResource(R.string.saldo_de_audio),
            style = MaterialTheme.typography.bodyMedium,
            color = colores.tinta2,
            modifier = Modifier.padding(bottom = 2.dp),
        )
    }
    Barra(saldo.fraccionDelTope, if (saldo.esBajo) colores.pendientes else colores.tinta)
    Text(
        stringResource(R.string.saldo_quedan, formatoEntero(saldo.creditos), formatoEntero(saldo.tope)),
        style = MaterialTheme.typography.bodyMedium,
        color = colores.tinta2,
        modifier = Modifier.padding(top = 6.dp),
    )
}

@Composable
private fun Rotulo(izquierda: String, derecha: String?) {
    val colores = Pizarra.colores
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(izquierda, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        if (derecha != null) Text(derecha, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
    }
}

@Composable
private fun Mensaje(texto: Int) {
    Rotulo(stringResource(R.string.saldo_rotulo), null)
    Text(stringResource(texto), style = MaterialTheme.typography.bodyMedium, color = Pizarra.colores.tinta, modifier = Modifier.padding(top = 4.dp))
}

@Composable
private fun Esqueleto(modifier: Modifier) {
    Box(modifier.clip(RoundedCornerShape(6.dp)).background(Pizarra.colores.riel))
}

/** La barra de 4 dp: lo que queda del tope. */
@Composable
private fun Barra(fraccion: Float, tinta: androidx.compose.ui.graphics.Color = Pizarra.colores.tinta) {
    val colores = Pizarra.colores
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(colores.riel)) {
        Box(Modifier.fillMaxWidth(fraccion).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(tinta))
    }
}
