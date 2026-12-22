package app.reuniones.prueba

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Estado.iniciar(this)
        // Para probar en el emulador: adb shell am start ... --es audio /ruta/al/audio
        val inicial = intent.getStringExtra("audio")?.let { Uri.fromFile(File(it)) }
        // Para probar en el emulador: adb shell am start ... --ez autoResumen true
        if (intent.getBooleanExtra("autoResumen", false)) {
            ContextCompat.startForegroundService(
                this,
                Intent(this, ResumenService::class.java)
                    .putExtra("sinCache", intent.getBooleanExtra("sinCache", false))
                    .putExtra("soloCpu", intent.getBooleanExtra("soloCpu", false))
                    .putExtra("soloTrozos", intent.getBooleanExtra("soloTrozos", false)),
            )
        }
        setContent { MaterialTheme { Surface(Modifier.fillMaxSize()) { Pantalla(inicial) } } }
    }
}

@Composable
private fun Pantalla(inicial: Uri?) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    val lineas by Estado.lineas.collectAsState()
    val corriendo by Estado.corriendo.collectAsState()
    val avance by Estado.avance.collectAsState()

    var modelosListos by remember { mutableStateOf(Modelos.todosListos(ctx)) }
    var bajando by remember { mutableStateOf(false) }
    var bajados by remember { mutableLongStateOf(0L) }
    var errorDescarga by remember { mutableStateOf<String?>(null) }
    var audio by remember { mutableStateOf(inicial) }
    var nombreAudio by remember { mutableStateOf(inicial?.lastPathSegment ?: "") }
    var hablantes by remember { mutableStateOf(true) }
    var personas by remember { mutableStateOf("") }

    // La pantalla queda encendida solo mientras bajan los modelos.
    var bajandoGemma by remember { mutableStateOf(false) }
    val vista = LocalView.current
    SideEffect { vista.keepScreenOn = bajando || bajandoGemma }

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            audio = uri
            nombreAudio = nombreDe(ctx, uri)
        }
    }
    val pedirAvisos = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    Column(
        Modifier
            .safeDrawingPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Text("Prueba de Resumen local", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        val hayTexto = Estado.archivoTranscripcion(ctx).length() > 0L
        Text(
            if (hayTexto) "Usa la Transcripción de la última prueba de Transcripción."
            else "Primero corré la prueba de Transcripción, más abajo.",
        )
        var chicoListo by remember { mutableStateOf(Modelos.listo(ctx, Modelos.gemmaChico)) }
        var grandeListo by remember { mutableStateOf(Modelos.listo(ctx, Modelos.gemmaGrande)) }
        Descarga("Modelo chico (2,5 GB)", Modelos.gemmaChico, chicoListo, !bajandoGemma, { bajandoGemma = it }) {
            chicoListo = Modelos.listo(ctx, Modelos.gemmaChico)
        }
        Descarga("Modelo grande (3,5 GB, opcional)", Modelos.gemmaGrande, grandeListo, !bajandoGemma, { bajandoGemma = it }) {
            grandeListo = Modelos.listo(ctx, Modelos.gemmaGrande)
        }
        Text("Desenchufá el teléfono. Tocá Empezar y apagá la pantalla enseguida. Si la app se cierra sola, abrila y tocá Empezar otra vez: sigue donde quedó.")
        if (corriendo) {
            Text(avance, style = MaterialTheme.typography.bodyLarge)
        } else {
            Button(
                enabled = chicoListo && hayTexto && !bajandoGemma,
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
                    ContextCompat.startForegroundService(ctx, Intent(ctx, ResumenService::class.java))
                },
            ) { Text("Empezar prueba de Resumen") }
        }
        Button(
            onClick = { compartir(ctx, listOf(Estado.archivoRegistro(ctx), Estado.archivoResumenes(ctx))) },
            enabled = lineas.isNotEmpty() && !corriendo,
        ) { Text("Compartir resultado del Resumen") }
        Text("Son dos archivos. El archivo de Resúmenes tiene contenido de la Reunión.", style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))

        Text("Prueba de Transcripción local (2)", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))

        Text("1. Modelos", style = MaterialTheme.typography.titleMedium)
        if (modelosListos) {
            Text("Los modelos están en el teléfono.")
        } else {
            val falta = Modelos.lista.filter { !Modelos.listo(ctx, it) }.sumOf { it.bytes }
            Text("Falta bajar unos ${falta / 1_000_000} MB. Usá wifi y dejá esta pantalla abierta.")
            if (bajando) {
                LinearProgressIndicator(
                    progress = { bajados.toFloat() / Modelos.total },
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                Text("${bajados / 1_000_000} de ${Modelos.total / 1_000_000} MB")
            } else {
                Button(onClick = {
                    bajando = true
                    errorDescarga = null
                    alcance.launch {
                        val fallo = withContext(Dispatchers.IO) {
                            runCatching { Modelos.descargar(ctx.applicationContext) { bajados = it } }.exceptionOrNull()
                        }
                        errorDescarga = fallo?.let { "Falló la descarga: ${it.message}. Tocá de nuevo para seguir." }
                        modelosListos = Modelos.todosListos(ctx)
                        bajando = false
                    }
                }) { Text("Descargar modelos") }
            }
            errorDescarga?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Spacer(Modifier.height(16.dp))

        Text("2. Audio", style = MaterialTheme.typography.titleMedium)
        OutlinedButton(onClick = { elegir.launch(arrayOf("audio/*", "video/mp4", "application/ogg")) }, enabled = !corriendo) {
            Text("Elegir audio")
        }
        if (nombreAudio.isNotEmpty()) Text(nombreAudio)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = hablantes, onCheckedChange = { hablantes = it }, enabled = !corriendo)
            Text("Separar Hablantes")
        }
        OutlinedTextField(
            value = personas,
            onValueChange = { nuevo -> personas = nuevo.filter { it.isDigit() }.take(2) },
            label = { Text("¿Cuántas personas hablaron? (si lo sabés)") },
            enabled = !corriendo,
            singleLine = true,
        )
        Spacer(Modifier.height(16.dp))

        Text("3. Prueba", style = MaterialTheme.typography.titleMedium)
        Text("Desenchufá el teléfono. Tocá Empezar y apagá la pantalla enseguida. La prueba tarda unos 25 minutos.")
        if (corriendo) {
            Text(avance, style = MaterialTheme.typography.bodyLarge)
            OutlinedButton(onClick = { Estado.cancelar = true }) { Text("Cancelar") }
        } else {
            Button(
                enabled = modelosListos && audio != null,
                onClick = {
                    if (Build.VERSION.SDK_INT >= 33) pedirAvisos.launch(Manifest.permission.POST_NOTIFICATIONS)
                    ContextCompat.startForegroundService(
                        ctx,
                        Intent(ctx, PruebaService::class.java)
                            .putExtra("uri", audio.toString())
                            .putExtra("hablantes", hablantes)
                            .putExtra("personas", personas.toIntOrNull() ?: 0),
                    )
                },
            ) { Text("Empezar prueba") }
        }
        Spacer(Modifier.height(16.dp))

        Text("4. Resultado", style = MaterialTheme.typography.titleMedium)
        Button(
            onClick = { compartir(ctx, listOf(Estado.archivoRegistro(ctx), Estado.archivoHablantes(ctx))) },
            enabled = lineas.isNotEmpty() && !corriendo,
        ) { Text("Compartir medidas") }
        Text("Las medidas no tienen el texto de la Reunión.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { compartir(ctx, listOf(Estado.archivoTranscripcion(ctx))) }, enabled = !corriendo) {
            Text("Compartir Transcripción")
        }
        Spacer(Modifier.height(12.dp))
        Text(lineas.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
    }
}

/** Una fila para bajar un modelo grande. Si la descarga se corta, el botón sigue desde donde quedó. */
@Composable
private fun Descarga(
    etiqueta: String,
    archivo: Modelos.Archivo,
    listo: Boolean,
    libre: Boolean,
    alBajar: (Boolean) -> Unit,
    alTerminar: () -> Unit,
) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var bajando by remember { mutableStateOf(false) }
    var bajados by remember { mutableLongStateOf(0L) }
    var error by remember { mutableStateOf<String?>(null) }
    when {
        listo -> Text("$etiqueta: está en el teléfono.")
        bajando -> {
            Text("$etiqueta: ${bajados / 1_000_000} de ${archivo.bytes / 1_000_000} MB")
            LinearProgressIndicator(
                progress = { bajados.toFloat() / archivo.bytes },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
        else -> OutlinedButton(enabled = libre, onClick = {
            bajando = true
            alBajar(true)
            error = null
            alcance.launch {
                val fallo = withContext(Dispatchers.IO) {
                    runCatching { Modelos.descargar(ctx.applicationContext, listOf(archivo)) { bajados = it } }.exceptionOrNull()
                }
                error = fallo?.let { "Falló la descarga: ${it.message}. Tocá de nuevo para seguir." }
                bajando = false
                alBajar(false)
                alTerminar()
            }
        }) { Text("Descargar: $etiqueta") }
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
}

private fun nombreDe(ctx: Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "Audio elegido"

private fun compartir(ctx: Context, archivos: List<File>) {
    val uris = ArrayList(
        archivos.filter { it.exists() && it.length() > 0L }
            .map { FileProvider.getUriForFile(ctx, "app.reuniones.prueba.files", it) },
    )
    if (uris.isEmpty()) return
    val enviar = if (uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    }
    enviar.setType("text/plain").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val clip = ClipData.newRawUri("informe", uris[0])
    for (u in uris.drop(1)) clip.addItem(ClipData.Item(u))
    enviar.clipData = clip
    ctx.startActivity(Intent.createChooser(enviar, "Compartir"))
}
