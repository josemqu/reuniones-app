package app.reuniones.ui.conversacion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.pluralStringResource
import app.reuniones.conversaciones.CuentaDeDias
import app.reuniones.conversaciones.OpcionDeDias
import app.reuniones.ui.OpcionConRadio
import java.time.LocalDate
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
import app.reuniones.conversaciones.pasosSinClave
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.ui.BotonDeTinta
import app.reuniones.ui.BotonPlano
import app.reuniones.ui.FilaDeBotones
import app.reuniones.ui.HojaRasgada
import app.reuniones.ui.formatoDia
import app.reuniones.ui.lista.textoDeCuentas
import app.reuniones.ui.theme.Pizarra

/** La hoja «Compartir»: lee el chat que llegó, muestra qué se guarda y crea la Conversación. Bajarla es cancelar. */
@Composable
fun CompartirHoja(
    chat: ChatEnLaHoja,
    onElegir: (OpcionDeDias) -> Unit,
    onMoverDesde: (Long) -> Unit,
    onMoverHasta: (Long) -> Unit,
    onCrear: () -> Unit,
    onCancelar: () -> Unit,
    onUsarLosDiasQueEntran: () -> Unit = {},
    onVerLosPasos: () -> Unit = {},
    onElegirForma: (FormaDeTranscripcion?) -> Unit,
    /** Lo que hay configurado, para avisar qué clave falta. Sin ella, no avisa. */
    configuracion: Configuracion? = null,
) {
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
                Texto(stringResource(R.string.chat_dias_pregunta))
                Spacer(Modifier.height(8.dp))
                Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (opcion in OpcionDeDias.entries) {
                        OpcionConRadio(
                            titulo = stringResource(textoDeOpcion(opcion)),
                            detalle = when (opcion) {
                                OpcionDeDias.OTROS -> if (chat.opcion == opcion) cuentaConMinutos(chat.cuenta) else ""
                                else -> cuentaConMinutos(chat.opciones.getValue(opcion))
                            },
                            icono = null,
                            elegida = chat.opcion == opcion,
                            onClick = { if (!chat.creando) onElegir(opcion) },
                        )
                    }
                }
                if (chat.opcion == OpcionDeDias.OTROS) {
                    Spacer(Modifier.height(8.dp))
                    FilaDeDia(
                        etiqueta = stringResource(R.string.chat_desde),
                        dia = chat.desde,
                        antes = stringResource(R.string.chat_desde_antes),
                        despues = stringResource(R.string.chat_desde_despues),
                        puedeAntes = chat.desde > chat.primerDia && !chat.creando,
                        puedeDespues = chat.desde < chat.hasta && !chat.creando,
                        onMover = onMoverDesde,
                    )
                    FilaDeDia(
                        etiqueta = stringResource(R.string.chat_hasta),
                        dia = chat.hasta,
                        antes = stringResource(R.string.chat_hasta_antes),
                        despues = stringResource(R.string.chat_hasta_despues),
                        puedeAntes = chat.hasta > chat.desde && !chat.creando,
                        puedeDespues = chat.hasta < chat.ultimoDia && !chat.creando,
                        onMover = onMoverHasta,
                    )
                }
                Texto(stringResource(R.string.chat_dias_borra))
                val permiso = chat.permiso
                // Si los días no entran en un Resumen, primero hay que elegir otros: el precio de estos no sirve.
                if (permiso != null && chat.entra) {
                    Spacer(Modifier.height(20.dp))
                    PermisoDeAudios(permiso, onElegir = onElegirForma)
                }
                // Sin una clave se puede crear igual: la Conversación espera y sigue sola cuando la clave está.
                if (configuracion != null && chat.entra && chat.cuenta.mensajes > 0) {
                    AvisoDeClavesDeLaHoja(pasosSinClave(configuracion, permiso?.forma))
                }
                // Sin audios que transcribir, el Resumen es lo único que se cobra; con ellos, se cobra aparte.
                Texto(stringResource(if (permiso == null) R.string.chat_resumen_claude else R.string.chat_resumen_claude_con_audios))
                if (chat.sinAudios) {
                    Texto(stringResource(R.string.chat_aviso_sin_audios))
                } else if (chat.cuenta.audiosQueNoLlegaron > 0) {
                    val n = chat.cuenta.audiosQueNoLlegaron
                    Texto(pluralStringResource(R.plurals.chat_aviso_audios_no_llegaron, n, n))
                }
                if (chat.cuenta.mensajes == 0) Texto(stringResource(R.string.chat_sin_mensajes))
                if (!chat.entra) AvisoDeLargo(chat.usarDesde, onUsarLosDiasQueEntran)
                if (chat.creando) {
                    Barra()
                    Texto(stringResource(R.string.chat_creando))
                }
                Botones {
                    BotonPlano(stringResource(R.string.cancelar), { bajarY(onCancelar) })
                    // Con el teléfono y sin el Modelo, crear también lo baja.
                    val bajaElModelo = permiso != null && permiso.forma == FormaDeTranscripcion.EN_EL_TELEFONO && !permiso.modeloListo
                    if (!chat.creando && chat.cuenta.mensajes > 0) {
                        BotonDeTinta(stringResource(if (bajaElModelo) R.string.chat_descargar_y_crear else R.string.chat_crear), onCrear, activo = chat.entra)
                    }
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

private fun textoDeOpcion(opcion: OpcionDeDias): Int = when (opcion) {
    OpcionDeDias.ULTIMO_DIA -> R.string.chat_opcion_ultimo_dia
    OpcionDeDias.ULTIMOS_3 -> R.string.chat_opcion_3_dias
    OpcionDeDias.ULTIMOS_7 -> R.string.chat_opcion_7_dias
    OpcionDeDias.TODO -> R.string.chat_opcion_todo
    OpcionDeDias.OTROS -> R.string.chat_opcion_otros
}

/** "14 mensajes · 4 audios · 12 min". Sin audios, solo los mensajes. */
@Composable
private fun cuentaConMinutos(cuenta: CuentaDeDias): String = listOfNotNull(
    textoDeCuentas(cuenta.mensajes, cuenta.audios),
    if (cuenta.minutos > 0) stringResource(R.string.cuenta_minutos, cuenta.minutos) else null,
).joinToString(" · ")

/** El aviso rojo de que los días no entran en un solo Resumen. Con [usarDesde], un botón elige los últimos días que sí entran. */
@Composable
private fun AvisoDeLargo(usarDesde: LocalDate?, onUsar: () -> Unit) {
    val colores = Pizarra.colores
    Spacer(Modifier.height(12.dp))
    Column(
        Modifier.fillMaxWidth().background(colores.fondoPendientes, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Text(stringResource(R.string.chat_largo_aviso), style = MaterialTheme.typography.bodyLarge, color = colores.pendientes)
        if (usarDesde != null) {
            BotonPlano(stringResource(R.string.chat_largo_usar_desde, formatoDia(usarDesde)), onUsar, color = colores.pendientes)
        }
    }
}

/** «Desde» o «Hasta»: el día, y flechas para moverse de a uno. Cada flecha tiene 48 dp. */
@Composable
private fun FilaDeDia(
    etiqueta: String,
    dia: LocalDate,
    antes: String,
    despues: String,
    puedeAntes: Boolean,
    puedeDespues: Boolean,
    onMover: (Long) -> Unit,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(etiqueta, style = MaterialTheme.typography.titleMedium, color = Pizarra.colores.tinta2, modifier = Modifier.width(72.dp))
        Text(
            formatoDia(dia),
            style = MaterialTheme.typography.titleMedium,
            color = Pizarra.colores.tinta,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        IconButton(onClick = { onMover(-1) }, enabled = puedeAntes) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = antes)
        }
        IconButton(onClick = { onMover(1) }, enabled = puedeDespues) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = despues)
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