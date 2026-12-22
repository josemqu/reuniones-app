package app.reuniones.modelo

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import app.reuniones.R
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Adaptador delgado: baja los archivos del modelo con WorkManager, solo con wifi.
 * Cada archivo se escribe en un `.part` y sigue donde quedó con HTTP Range. Al terminar revisa el tamaño de cada uno.
 * Un corte de red reintenta solo; falta de espacio o un archivo que ya no está terminan con un mensaje.
 */
class DescargaDelModeloTrabajo(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val cliente = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    override suspend fun doWork(): Result {
        try {
            setForeground(getForegroundInfo())
        } catch (e: Exception) {
            Log.w(TAG, "Sin servicio en primer plano para descargar", e)
        }
        return try {
            withContext(Dispatchers.IO) { descargar() }
            Result.success()
        } catch (e: Mensaje) {
            Result.failure(workDataOf(MENSAJE to e.message))
        } catch (e: IOException) {
            // Sin red o se cortó: vuelve a intentar y sigue donde quedó.
            Log.w(TAG, "La descarga se cortó", e)
            Result.retry()
        }
    }

    /** Un fallo que no se arregla reintentando, con la causa para el usuario. */
    private class Mensaje(texto: String) : Exception(texto)

    private suspend fun descargar() {
        val carpeta = ArchivosDelModelo.carpeta(applicationContext).apply { mkdirs() }
        val faltan = ArchivosDelModelo.totalEnBytes - ArchivosDelModelo.bytesBajados(applicationContext)
        if (carpeta.usableSpace < faltan) {
            val megas = (faltan - carpeta.usableSpace + 999_999) / 1_000_000
            throw Mensaje("Falta espacio en el teléfono: liberá unos $megas MB y reintentá.")
        }
        var hechos = ArchivosDelModelo.bytesBajados(applicationContext)
        avisar(hechos)
        for (archivo in ArchivosDelModelo.lista) {
            val destino = ArchivosDelModelo.destino(applicationContext, archivo)
            if (destino.length() == archivo.bytes) continue
            val parcial = ArchivosDelModelo.parcial(applicationContext, archivo)
            if (parcial.length() > archivo.bytes) {
                hechos -= parcial.length() - archivo.bytes
                parcial.delete()
            }
            hechos = bajar(archivo, parcial, hechos)
            if (parcial.length() != archivo.bytes) {
                parcial.delete()
                throw Mensaje("${archivo.nombre} bajó con un tamaño distinto del esperado. Reintentá.")
            }
            if (!parcial.renameTo(destino)) throw Mensaje("No se pudo guardar ${archivo.nombre}.")
        }
        avisar(hechos)
    }

    /** Baja lo que falta de [archivo] a [parcial]. Devuelve el total de bytes bajados hasta ahora. */
    private suspend fun bajar(archivo: ArchivoDelModelo, parcial: File, bajadosAntes: Long): Long {
        var hechos = bajadosAntes
        var ya = parcial.length()
        if (ya == archivo.bytes) return hechos
        val pedido = Request.Builder().url(archivo.url)
        if (ya > 0) pedido.header("Range", "bytes=$ya-")
        cliente.newCall(pedido.build()).execute().use { respuesta ->
            if (respuesta.code == 404) throw Mensaje("El archivo ${archivo.nombre} ya no está en el servidor.")
            if (!respuesta.isSuccessful) throw IOException("HTTP ${respuesta.code} bajando ${archivo.nombre}")
            if (ya > 0 && respuesta.code != 206) {
                // El servidor mandó el archivo entero: empezar de nuevo.
                hechos -= ya
                ya = 0
            }
            val cuerpo = respuesta.body ?: throw IOException("Respuesta vacía para ${archivo.nombre}")
            cuerpo.byteStream().use { entrada ->
                RandomAccessFile(parcial, "rw").use { salida ->
                    salida.setLength(ya)
                    salida.seek(ya)
                    val buffer = ByteArray(1 shl 16)
                    var ultimoAviso = hechos
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val n = entrada.read(buffer)
                        if (n < 0) break
                        salida.write(buffer, 0, n)
                        hechos += n
                        if (hechos - ultimoAviso > 2_000_000) {
                            ultimoAviso = hechos
                            avisar(hechos)
                        }
                    }
                }
            }
        }
        return hechos
    }

    private suspend fun avisar(bajados: Long) {
        setProgress(workDataOf(BAJADOS to bajados))
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.notify(ID_NOTIFICACION, notificacion(bajados))
    }

    override suspend fun getForegroundInfo(): ForegroundInfo {
        val id = ID_NOTIFICACION
        val notificacion = notificacion(ArchivosDelModelo.bytesBajados(applicationContext))
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(id, notificacion, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(id, notificacion)
        }
    }

    private fun notificacion(bajados: Long): android.app.Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CANAL, applicationContext.getString(R.string.canal_descarga_modelo), NotificationManager.IMPORTANCE_LOW),
        )
        val porMil = (bajados * 1000 / ArchivosDelModelo.totalEnBytes).toInt()
        return NotificationCompat.Builder(applicationContext, CANAL)
            .setSmallIcon(R.drawable.ic_graphic_eq)
            .setContentTitle(applicationContext.getString(R.string.notificacion_descargando_modelo))
            .setProgress(1000, porMil, false)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    companion object {
        /** Cuántos bytes lleva bajados, en el progreso del trabajo. */
        const val BAJADOS = "bajados"

        /** La causa de un fallo que no se arregla reintentando, en la salida del trabajo. */
        const val MENSAJE = "mensaje"
        private const val TAG = "DescargaDelModelo"
        private const val CANAL = "descarga-modelo"
        private const val ID_NOTIFICACION = 900
    }
}
