package app.reuniones.ui.ajustes

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.reuniones.R
import app.reuniones.claves.Proveedor
import app.reuniones.claves.PruebaDeClave
import app.reuniones.reuniones.AvisoDeSaldo
import app.reuniones.reuniones.Configuracion
import app.reuniones.reuniones.EstadoDeClave
import app.reuniones.reuniones.EstadoDeSaldo
import app.reuniones.reuniones.EstadoDelModelo
import app.reuniones.reuniones.FormaDeTranscripcion
import app.reuniones.reuniones.PasoDeAjustes
import app.reuniones.ui.formatoHorasDeAudio
import app.reuniones.ui.textoDeAvisoDeSaldoBajo
import app.reuniones.ui.textoDeAvisoSinSaldo
import app.reuniones.ui.theme.Pizarra

/** Qué paso está abierto. AUTOMATICO: el que elige la app; el usuario lo cambia al tocar un paso. */
private enum class Abierto { AUTOMATICO, NINGUNO, TRANSCRIPCION, RESUMEN }

/** Un texto que pide atención en la fila de un paso: rojo y con ícono. */
private data class Resumido(val texto: String, val alerta: Boolean = false)

/** Los dos pasos de la configuración. Al completar uno, se cierra y se abre el que sigue. */
@Composable
internal fun Pasos(
    configuracion: Configuracion,
    modelo: EstadoDelModelo,
    vista: (Proveedor) -> String?,
    avisos: Map<Proveedor, AvisoDeClave>,
    saldo: EstadoDeSaldo?,
    avisosDeSaldo: List<AvisoDeSaldo>,
    onPegar: (Proveedor) -> Unit,
    onAbrir: (String) -> Unit,
    onBajarModelo: () -> Unit,
    reunionesQueUsanElModelo: suspend () -> Int,
    onBorrarModelo: suspend () -> Unit,
) {
    val colores = Pizarra.colores
    val problemaDeElevenLabs = if (configuracion.elevenLabs == EstadoDeClave.FALTA) null else
        avisosDeSaldo.firstNotNullOfOrNull {
            when (it) {
                AvisoDeSaldo.SinSaldoElevenLabs -> textoDeAvisoSinSaldo("ElevenLabs")
                is AvisoDeSaldo.SaldoBajoElevenLabs -> textoDeAvisoDeSaldoBajo(it.saldo.minutosDeAudio)
                AvisoDeSaldo.SinSaldoAnthropic -> null
            }
        } ?: problemaDeLaClave(configuracion.elevenLabs, avisos[Proveedor.ELEVENLABS])
    val anthropicSinSaldo = AvisoDeSaldo.SinSaldoAnthropic in avisosDeSaldo && configuracion.anthropic != EstadoDeClave.FALTA
    val problemaDeAnthropic = if (anthropicSinSaldo) textoDeAvisoSinSaldo("Anthropic")
        else problemaDeLaClave(configuracion.anthropic, avisos[Proveedor.ANTHROPIC])

    var elegido by rememberSaveable { mutableStateOf(Abierto.AUTOMATICO) }
    // Al completar un paso, la app vuelve a elegir cuál abrir.
    var faltaban by rememberSaveable { mutableStateOf(configuracion.faltan.size) }
    LaunchedEffect(configuracion.faltan.size) {
        if (configuracion.faltan.size < faltaban) elegido = Abierto.AUTOMATICO
        faltaban = configuracion.faltan.size
    }
    val abierto = when (elegido) {
        Abierto.AUTOMATICO -> configuracion.pasoQueSeAbre(
            conAviso = setOfNotNull(
                PasoDeAjustes.TRANSCRIPCION.takeIf { problemaDeElevenLabs != null },
                PasoDeAjustes.RESUMEN.takeIf { problemaDeAnthropic != null },
            ),
        )
        Abierto.NINGUNO -> null
        Abierto.TRANSCRIPCION -> PasoDeAjustes.TRANSCRIPCION
        Abierto.RESUMEN -> PasoDeAjustes.RESUMEN
    }
    fun tocar(paso: PasoDeAjustes) {
        elegido = when {
            abierto == paso -> Abierto.NINGUNO
            paso == PasoDeAjustes.TRANSCRIPCION -> Abierto.TRANSCRIPCION
            else -> Abierto.RESUMEN
        }
    }

    HorizontalDivider(color = colores.divisor)
    val transcribe = configuracion.transcribe
    val revisarElevenLabs = configuracion.conClaveInvalida(PasoDeAjustes.TRANSCRIPCION)
    Paso(
        numero = 1,
        titulo = stringResource(
            when {
                transcribe -> R.string.ajustes_paso_transcribir_hecho
                revisarElevenLabs -> R.string.ajustes_paso_transcribir_revisar
                else -> R.string.ajustes_paso_transcribir
            },
        ),
        resumido = when {
            problemaDeElevenLabs != null -> Resumido(problemaDeElevenLabs, alerta = true)
            transcribe -> Resumido(comoTranscribe(configuracion, modelo, saldo, avisos[Proveedor.ELEVENLABS]))
            else -> Resumido(stringResource(R.string.ajustes_paso_transcribir_texto))
        },
        hecho = transcribe,
        conError = revisarElevenLabs,
        abierto = abierto == PasoDeAjustes.TRANSCRIPCION,
        onClick = { tocar(PasoDeAjustes.TRANSCRIPCION) },
    ) {
        // Qué forma se está configurando. No cambia la que viene marcada en «¿Transcribís la Reunión?».
        var tocada by rememberSaveable { mutableStateOf<FormaDeTranscripcion?>(null) }
        val forma = tocada ?: when {
            problemaDeElevenLabs != null || modelo is EstadoDelModelo.Falta -> FormaDeTranscripcion.EN_LA_NUBE
            else -> FormaDeTranscripcion.EN_EL_TELEFONO
        }
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Opcion(
                R.string.ajustes_forma_nube, R.string.ajustes_forma_nube_texto, R.drawable.ic_cloud,
                elegida = forma == FormaDeTranscripcion.EN_LA_NUBE,
            ) { tocada = FormaDeTranscripcion.EN_LA_NUBE }
            Opcion(
                R.string.ajustes_forma_telefono, R.string.ajustes_forma_telefono_texto, R.drawable.ic_smartphone,
                elegida = forma == FormaDeTranscripcion.EN_EL_TELEFONO,
            ) { tocada = FormaDeTranscripcion.EN_EL_TELEFONO }
        }
        if (forma == FormaDeTranscripcion.EN_LA_NUBE) {
            BloqueClave(
                servicio = "ElevenLabs",
                vista = vista(Proveedor.ELEVENLABS),
                estado = configuracion.elevenLabs,
                aviso = avisos[Proveedor.ELEVENLABS],
                onPegar = { onPegar(Proveedor.ELEVENLABS) },
                onConseguir = { onAbrir(CLAVES_ELEVENLABS) },
            )
            if (configuracion.elevenLabs == EstadoDeClave.GUARDADA && saldo != null) {
                if (AvisoDeSaldo.SinSaldoElevenLabs in avisosDeSaldo) Nota(textoDeAvisoSinSaldo("ElevenLabs"), TipoDeNota.MAL)
                BloqueSaldo(saldo, onAbrirClaves = { onAbrir(CLAVES_ELEVENLABS) })
            }
        } else {
            BloqueModelo(modelo, onBajarModelo, reunionesQueUsanElModelo, onBorrarModelo)
        }
        if (!transcribe) Ayuda(stringResource(R.string.ajustes_forma_alcanza_una))
    }
    HorizontalDivider(color = colores.divisor)

    val resume = configuracion.resume
    val revisarAnthropic = configuracion.conClaveInvalida(PasoDeAjustes.RESUMEN)
    Paso(
        numero = 2,
        titulo = stringResource(
            when {
                resume -> R.string.ajustes_paso_resumir_hecho
                revisarAnthropic -> R.string.ajustes_paso_resumir_revisar
                else -> R.string.ajustes_paso_resumir
            },
        ),
        resumido = when {
            problemaDeAnthropic != null -> Resumido(problemaDeAnthropic, alerta = true)
            resume && noSePudoProbar(avisos[Proveedor.ANTHROPIC]) -> Resumido(stringResource(R.string.clave_no_se_probo))
            resume -> Resumido(stringResource(R.string.ajustes_paso_resumir_usa))
            else -> Resumido(stringResource(R.string.ajustes_paso_resumir_texto))
        },
        hecho = resume,
        conError = revisarAnthropic,
        abierto = abierto == PasoDeAjustes.RESUMEN,
        onClick = { tocar(PasoDeAjustes.RESUMEN) },
    ) {
        if (!resume) {
            Text(stringResource(R.string.ajustes_paso_resumir_explicacion), style = MaterialTheme.typography.bodyLarge, color = colores.tinta2)
        }
        BloqueClave(
            servicio = "Anthropic",
            vista = vista(Proveedor.ANTHROPIC),
            estado = configuracion.anthropic,
            aviso = avisos[Proveedor.ANTHROPIC],
            onPegar = { onPegar(Proveedor.ANTHROPIC) },
            onConseguir = { onAbrir(CLAVES_ANTHROPIC) },
        )
        if (resume) {
            if (anthropicSinSaldo) Nota(stringResource(R.string.saldo_anthropic_sin_saldo), TipoDeNota.MAL)
            BotonDeTexto(stringResource(R.string.saldo_anthropic_enlace), { onAbrir(CONSOLA_ANTHROPIC) }, afuera = true)
        }
    }
    HorizontalDivider(color = colores.divisor)
}

/** "En la nube, 42 h de Saldo. En el teléfono": las formas que ya funcionan. */
@Composable
private fun comoTranscribe(configuracion: Configuracion, modelo: EstadoDelModelo, saldo: EstadoDeSaldo?, aviso: AvisoDeClave?): String {
    val leido = when (saldo) {
        is EstadoDeSaldo.Disponible -> saldo.saldo
        is EstadoDeSaldo.SinConexion -> saldo.ultima?.saldo
        else -> null
    }
    val nube = when {
        configuracion.elevenLabs != EstadoDeClave.GUARDADA -> null
        leido != null -> stringResource(R.string.ajustes_forma_nube_saldo, formatoHorasDeAudio(leido.minutosDeAudio))
        noSePudoProbar(aviso) -> stringResource(R.string.clave_no_se_probo)
        else -> stringResource(R.string.ajustes_forma_nube)
    }
    val telefono = if (modelo is EstadoDelModelo.Listo) stringResource(R.string.ajustes_forma_telefono) else null
    return listOfNotNull(nube, telefono).joinToString(". ")
}

private fun noSePudoProbar(aviso: AvisoDeClave?): Boolean =
    aviso is AvisoDeClave.Prueba && (aviso.resultado == PruebaDeClave.SIN_CONEXION || aviso.resultado == PruebaDeClave.NO_RESPONDIO)

/** Lo que está mal con una clave guardada, o null si no hay nada que arreglar. */
@Composable
private fun problemaDeLaClave(estado: EstadoDeClave, aviso: AvisoDeClave?): String? = when {
    estado == EstadoDeClave.FALTA -> null
    estado == EstadoDeClave.INVALIDA -> stringResource(R.string.clave_no_es_valida)
    aviso is AvisoDeClave.Prueba && aviso.resultado in RECHAZOS -> stringResource(textoDeRechazo(aviso.resultado))
    else -> null
}

/** Un paso: número, título y una línea; abierto, muestra lo que hay que hacer. Hecho, el número es un tilde. */
@Composable
private fun Paso(
    numero: Int,
    titulo: String,
    resumido: Resumido,
    hecho: Boolean,
    conError: Boolean,
    abierto: Boolean,
    onClick: () -> Unit,
    contenido: @Composable () -> Unit,
) {
    val colores = Pizarra.colores
    FilaPlegable(
        abierta = abierto,
        titulo = titulo,
        onClick = onClick,
        antes = {
            val lleno = hecho || (abierto && !conError)
            val borde = when {
                conError -> colores.pendientes
                lleno -> colores.tinta
                else -> colores.tinta2
            }
            Box(
                Modifier.size(32.dp).clip(CircleShape)
                    .background(if (lleno) colores.tinta else colores.fondo)
                    .border(2.dp, borde, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    hecho -> Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colores.fondo, modifier = Modifier.size(20.dp))
                    conError -> Icon(painterResource(R.drawable.ic_warning), contentDescription = null, tint = colores.pendientes, modifier = Modifier.size(18.dp))
                    else -> Text("$numero", style = MaterialTheme.typography.labelLarge, color = if (lleno) colores.fondo else colores.tinta2)
                }
            }
        },
        // Abierto y sin hacer, el contenido ya lo explica.
        detalle = if (abierto && !hecho) null else ({
            if (resumido.alerta) Nota(resumido.texto, TipoDeNota.MAL) else Ayuda(resumido.texto)
        }),
    )
    if (abierto) {
        Column(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { contenido() }
    }
}

/** Una fila que se abre y se cierra al tocarla. */
@Composable
internal fun FilaPlegable(
    abierta: Boolean,
    titulo: String,
    onClick: () -> Unit,
    antes: (@Composable () -> Unit)? = null,
    detalle: (@Composable () -> Unit)? = null,
) {
    val colores = Pizarra.colores
    val estado = stringResource(if (abierta) R.string.grupo_abierto else R.string.grupo_plegado)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 72.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { stateDescription = estado }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        antes?.invoke()
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            detalle?.invoke()
        }
        Icon(
            Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = colores.tinta2,
            modifier = Modifier.rotate(if (abierta) 180f else 0f),
        )
    }
}

/** Una forma de transcribir, con botón de radio. La elegida lleva borde de tinta. */
@Composable
private fun Opcion(titulo: Int, texto: Int, icono: Int, elegida: Boolean, onClick: () -> Unit) {
    val colores = Pizarra.colores
    val forma = MaterialTheme.shapes.small
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .clip(forma)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(if (elegida) 2.dp else 1.dp, if (elegida) colores.tinta else colores.divisor, forma)
            .selectable(selected = elegida, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp).border(if (elegida) 6.dp else 2.dp, if (elegida) colores.tinta else colores.tinta2, CircleShape))
        Column(Modifier.weight(1f)) {
            Text(stringResource(titulo), style = MaterialTheme.typography.titleMedium, color = colores.tinta)
            Ayuda(stringResource(texto))
        }
        Icon(painterResource(icono), contentDescription = null, tint = colores.tinta2, modifier = Modifier.size(24.dp))
    }
}
