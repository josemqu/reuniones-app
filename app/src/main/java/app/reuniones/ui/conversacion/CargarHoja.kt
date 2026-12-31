package app.reuniones.ui.conversacion

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.FilaDeBotones
import app.reuniones.ui.HojaRasgada
import app.reuniones.ui.theme.Pizarra

/** Qué parte de «Cargar» se ve: nada, la pregunta «¿Qué querés cargar?» o los pasos para exportar un chat. */
enum class PasoDeCarga { NINGUNO, ELEGIR, PASOS }

/** La hoja del botón «Cargar»: un audio o un chat de WhatsApp. Bajarla la cierra. */
@Composable
fun CargarHoja(onUnAudio: () -> Unit, onUnChat: () -> Unit, onCerrar: () -> Unit) {
    HojaRasgada(onCerrar = onCerrar) { bajarY ->
        Text(
            stringResource(R.string.cargar_que),
            style = MaterialTheme.typography.headlineSmall,
            color = Pizarra.colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(14.dp))
        Opcion(R.drawable.ic_upload_file, stringResource(R.string.cargar_un_audio), stringResource(R.string.cargar_un_audio_detalle)) { bajarY(onUnAudio) }
        Spacer(Modifier.height(10.dp))
        Opcion(R.drawable.ic_chat, stringResource(R.string.cargar_un_chat), stringResource(R.string.cargar_un_chat_detalle), onUnChat)
        Spacer(Modifier.height(18.dp))
        FilaDeBotones { BotonPlano(stringResource(R.string.cancelar), { bajarY(onCerrar) }) }
    }
}

/**
 * Los cinco pasos para exportar un chat desde WhatsApp y el botón que abre WhatsApp.
 * [noEstaWhatsApp] muestra el aviso de que no está instalado; la hoja sigue abierta.
 */
@Composable
fun PasosDeWhatsAppHoja(noEstaWhatsApp: Boolean, onAbrirWhatsApp: () -> Unit, onVolver: () -> Unit, onCerrar: () -> Unit) {
    val colores = Pizarra.colores
    val pasos = listOf(
        R.string.paso_whatsapp_1, R.string.paso_whatsapp_2, R.string.paso_whatsapp_3, R.string.paso_whatsapp_4, R.string.paso_whatsapp_5,
    )
    HojaRasgada(onCerrar = onCerrar) { bajarY ->
        Text(
            stringResource(R.string.pasos_titulo),
            style = MaterialTheme.typography.headlineSmall,
            color = colores.tinta,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.height(8.dp))
        Text(stringResource(R.string.pasos_texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
        Spacer(Modifier.height(10.dp))
        pasos.forEachIndexed { i, texto ->
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(32.dp).background(colores.tinta, CircleShape), contentAlignment = Alignment.Center) {
                    Text((i + 1).toString(), style = MaterialTheme.typography.labelLarge, color = colores.fondo)
                }
                Text(stringResource(texto), style = MaterialTheme.typography.bodyLarge, color = colores.tinta, modifier = Modifier.weight(1f))
            }
        }
        if (noEstaWhatsApp) {
            Spacer(Modifier.height(10.dp))
            // TalkBack lo lee solo cuando aparece: el usuario tocó el botón y no cambió nada más.
            Text(
                stringResource(R.string.whatsapp_no_instalado),
                style = MaterialTheme.typography.bodyLarge,
                color = colores.tinta,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Spacer(Modifier.height(18.dp))
        FilaDeBotones {
            BotonPlano(stringResource(R.string.volver), { bajarY(onVolver) })
            BotonDeTinta(stringResource(R.string.abrir_whatsapp), onAbrirWhatsApp)
        }
    }
}

@Composable
private fun Opcion(icono: Int, titulo: String, detalle: String, onClick: () -> Unit) {
    val colores = Pizarra.colores
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(forma).background(colores.fondo, forma)
            .border(1.dp, colores.divisor, forma)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(icono), contentDescription = null, tint = colores.tinta, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Text(detalle, style = MaterialTheme.typography.bodyMedium, color = colores.tinta2)
        }
    }
}
