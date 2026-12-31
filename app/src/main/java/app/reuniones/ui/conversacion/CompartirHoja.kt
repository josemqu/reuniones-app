package app.reuniones.ui.conversacion

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.conversaciones.ChatEnLaHoja
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.FilaDeBotones
import app.reuniones.ui.HojaRasgada
import app.reuniones.ui.formatoDia
import app.reuniones.ui.lista.textoDeCuentas
import app.reuniones.ui.theme.Pizarra

/** La hoja «Compartir»: lee el chat que llegó, muestra qué se guarda y crea la Conversación. Bajarla es cancelar. */
@Composable
fun CompartirHoja(chat: ChatEnLaHoja, onCrear: () -> Unit, onCancelar: () -> Unit, onVerLosPasos: () -> Unit = {}) {
    HojaRasgada(onCerrar = onCancelar) { bajarY ->
        when (chat) {
            ChatEnLaHoja.Leyendo -> {
                Titulo(stringResource(R.string.chat_leyendo))
                Barra()
                Texto(stringResource(R.string.chat_leyendo_texto))
                Botones { BotonPlano(stringResource(R.string.cancelar), { bajarY(onCancelar) }) }
            }
            is ChatEnLaHoja.Leido -> {
                Titulo(chat.nombre)
                Texto(textoDeCuentas(chat.mensajes, chat.audios))
                Texto(stringResource(R.string.chat_ultimo_dia, formatoDia(chat.dia)))
                if (chat.creando) {
                    Barra()
                    Texto(stringResource(R.string.chat_creando))
                }
                Botones {
                    BotonPlano(stringResource(R.string.cancelar), { bajarY(onCancelar) })
                    if (!chat.creando) BotonDeTinta(stringResource(R.string.chat_crear), onCrear)
                }
            }
            is ChatEnLaHoja.NoSePudo -> {
                val sinEspacio = chat.motivo == ChatEnLaHoja.Motivo.FALTA_ESPACIO
                Titulo(stringResource(if (sinEspacio) R.string.chat_sin_espacio else R.string.chat_no_se_pudo))
                Texto(stringResource(if (sinEspacio) R.string.chat_sin_espacio_texto else R.string.chat_formato_texto))
                Botones {
                    BotonPlano(stringResource(R.string.cerrar), { bajarY(onCancelar) })
                    // Un chat que no se pudo leer casi siempre se exportó mal: los pasos lo explican.
                    if (!sinEspacio) BotonDeTinta(stringResource(R.string.chat_ver_los_pasos), { bajarY { onCancelar(); onVerLosPasos() } })
                }
            }
            is ChatEnLaHoja.Creada -> Unit
        }
    }
}

/** TalkBack lo lee solo cuando cambia: la hoja pasa de leer a mostrar el chat sin que el usuario toque nada. */
@Composable
private fun Titulo(texto: String) = Text(
    texto,
    style = MaterialTheme.typography.headlineSmall,
    color = Pizarra.colores.tinta,
    modifier = Modifier.semantics {
        heading()
        liveRegion = LiveRegionMode.Polite
    },
)

@Composable
private fun Texto(texto: String) {
    Spacer(Modifier.height(8.dp))
    Text(texto, style = MaterialTheme.typography.bodyLarge, color = Pizarra.colores.tinta2)
}

@Composable
private fun Barra() {
    val colores = Pizarra.colores
    Spacer(Modifier.height(16.dp))
    LinearProgressIndicator(Modifier.fillMaxWidth().height(4.dp), color = colores.tinta, trackColor = colores.divisor, strokeCap = StrokeCap.Round)
    Spacer(Modifier.height(4.dp))
}

@Composable
private fun Botones(botones: @Composable () -> Unit) {
    Spacer(Modifier.height(18.dp))
    FilaDeBotones(botones)
}
