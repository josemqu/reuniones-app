package app.reuniones.prueba

import android.Manifest
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Estado.iniciar(this)
        // Para probar en el emulador: adb shell am start ... --es audio /ruta/al/audio
        val inicial = intent.getStringExtra("audio")?.let { Uri.fromFile(File(it)) }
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
        Text("Prueba de Transcripción local", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(12.dp))

        Text("1. Modelos", style = MaterialTheme.typography.titleMedium)
        if (modelosListos) {
            Text("Los modelos están en el teléfono.")
        } else {
            Text("Hay que bajar unos ${Modelos.total / 1_000_000} MB. Usá wifi y dejá esta pantalla abierta.")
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
        Spacer(Modifier.height(16.dp))

        Text("3. Prueba", style = MaterialTheme.typography.titleMedium)
        Text("Desenchufá el teléfono antes de empezar, para medir la batería. Podés apagar la pantalla.")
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
                            .putExtra("hablantes", hablantes),
                    )
                },
            ) { Text("Empezar prueba") }
        }
        Spacer(Modifier.height(16.dp))

        Text("4. Resultado", style = MaterialTheme.typography.titleMedium)
        Button(onClick = { compartir(ctx, Estado.archivoRegistro(ctx)) }, enabled = lineas.isNotEmpty()) {
            Text("Compartir medidas")
        }
        Text("Las medidas no tienen el texto de la Reunión.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(onClick = { compartir(ctx, Estado.archivoTranscripcion(ctx)) }, enabled = !corriendo) {
            Text("Compartir Transcripción")
        }
        Spacer(Modifier.height(12.dp))
        Text(lineas.joinToString("\n"), fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp)
    }
}

private fun nombreDe(ctx: Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: "Audio elegido"

private fun compartir(ctx: Context, archivo: File) {
    if (!archivo.exists() || archivo.length() == 0L) return
    val uri = FileProvider.getUriForFile(ctx, "app.reuniones.prueba.files", archivo)
    val enviar = Intent(Intent.ACTION_SEND)
        .setType("text/plain")
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    enviar.clipData = ClipData.newRawUri(archivo.name, uri)
    ctx.startActivity(Intent.createChooser(enviar, "Compartir " + archivo.name))
}
