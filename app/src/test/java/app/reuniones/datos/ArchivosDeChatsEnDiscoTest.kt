package app.reuniones.datos

import app.reuniones.conversaciones.ChatCompartido
import app.reuniones.conversaciones.ChatInventado
import app.reuniones.conversaciones.SinEspacioParaElChat
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.Duration
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Los archivos de los chats en una carpeta de verdad, con ZIP inventados. */
class ArchivosDeChatsEnDiscoTest {
    @get:Rule
    val raiz = TemporaryFolder()
    private lateinit var app: File
    private var libre = Long.MAX_VALUE / 2

    private val archivos by lazy {
        ArchivosDeChatsEnDisco(File(app, "chat-recibido"), File(app, "conversaciones"), { Duration.ofMillis(it.length()) }, { libre })
    }

    @Before
    fun preparar() {
        app = raiz.newFolder("app")
    }

    /** Todo lo que hay en la carpeta de la prueba, también fuera de la carpeta de la app. */
    private fun todo() = raiz.root.walk().filter { it.isFile }.toList()

    @Test
    fun `copia el ZIP y deja leer su texto`() = runBlocking {
        archivos.recibir(ChatInventado("Hola\nseñor", listOf("a.opus"), nombre = "Chat.zip", archivoDeTexto = "chat.txt"))

        val recibido = archivos.recibido()!!
        assertEquals("Chat.zip", recibido.nombre)
        assertEquals(listOf("chat.txt", "a.opus"), recibido.archivos)
        val lineas = buildList { recibido.leerLineas("chat.txt") { add(it) } }
        assertEquals(listOf("Hola", "señor"), lineas)
        archivos.descartarRecibido()
        assertNull(archivos.recibido())
        assertEquals(emptyList<File>(), todo())
    }

    @Test
    fun `mide los audios uno por uno sin guardar nada`() = runBlocking {
        archivos.recibir(ChatInventado("x", listOf("a.opus", "b.opus", "foto.jpg")))

        val duraciones = archivos.duraciones(listOf("b.opus", "a.opus", "no-esta.opus"))

        // La prueba mide por el largo del archivo: "contenido de x.opus" son 19 bytes.
        assertEquals(mapOf("b.opus" to Duration.ofMillis(19), "a.opus" to Duration.ofMillis(19)), duraciones)
        assertEquals(emptyMap<String, Duration?>(), archivos.duraciones(emptyList()))
        assertEquals(listOf("chat.zip", "nombre.txt"), todo().map { it.name }.sorted())
        assertEquals(emptyList<File>(), File(app, "conversaciones").walk().filter { it.isFile }.toList())
    }

    @Test
    fun `guarda solo los audios pedidos con un nombre propio`() = runBlocking {
        archivos.recibir(ChatInventado("x", listOf("a.opus", "b.opus", "foto.jpg")))

        val guardados = archivos.guardarAudios(listOf("b.opus"))

        val audio = File(guardados.audios.getValue("b.opus").ruta)
        assertEquals("contenido de b.opus", audio.readText())
        assertEquals("audio-0001.opus", audio.name)
        assertEquals(File(app, "conversaciones/${guardados.carpeta}"), audio.parentFile)
        assertEquals(1, audio.parentFile!!.list()!!.size)
        assertEquals(Duration.ofMillis(audio.length()), guardados.audios.getValue("b.opus").duracion)
    }

    @Test
    fun `un nombre del ZIP no puede escribir fuera de la carpeta de la app`() = runBlocking {
        val nombres = listOf("../../afuera.opus", "/tmp/absoluto.opus", "..\\..\\barra.opus", "raro.op/../us", "..")
        archivos.recibir(ChatInventado("x", nombres, nombre = "../../zip.zip"))

        val recibido = archivos.recibido()!!
        archivos.guardarAudios(recibido.archivos)

        assertTrue(todo().size > nombres.size)
        for (archivo in todo()) assertTrue(archivo.path, archivo.canonicalPath.startsWith(app.canonicalPath + File.separator))
        for (archivo in File(app, "conversaciones").walk().filter { it.isFile }) {
            assertTrue(archivo.name, Regex("""audio-\d{4}\.[a-z0-9]+""").matches(archivo.name))
        }
    }

    @Test
    fun `si falta espacio no queda nada`() {
        libre = 1_000_000
        assertThrows(SinEspacioParaElChat::class.java) { runBlocking { archivos.recibir(ChatInventado("x")) } }
        libre = Long.MAX_VALUE / 2
        runBlocking { archivos.recibir(ChatInventado("x", listOf("a.opus"))) }
        libre = 1_000_000
        assertThrows(SinEspacioParaElChat::class.java) { runBlocking { archivos.guardarAudios(listOf("a.opus")) } }
        assertEquals(emptyList<File>(), File(app, "conversaciones").listFiles().orEmpty().toList())
    }

    /** Un ZIP con un audio de [bytes] que se comprime a casi nada y dice pesar 10 bytes. */
    private fun zipMentiroso(bytes: Int): ChatCompartido {
        val zip = ByteArrayOutputStream().also { salida ->
            ZipOutputStream(salida).use {
                it.putNextEntry(ZipEntry("a.opus"))
                it.write(ByteArray(bytes))
                it.closeEntry()
            }
        }.toByteArray()
        // En el índice del ZIP (firma PK 1 2), el tamaño sin comprimir está 24 bytes después de la firma.
        val firma = byteArrayOf(0x50, 0x4b, 1, 2)
        val indice = (0..zip.size - 4).last { zip.copyOfRange(it, it + 4).contentEquals(firma) }
        ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN).putInt(indice + 24, 10)
        return object : ChatCompartido {
            override val nombre = "Chat.zip"
            override val bytes: Long? = null
            override fun abrir() = ByteArrayInputStream(zip)
        }
    }

    @Test
    fun `un audio que pesa mas de lo que dice el ZIP no se come el margen libre y no deja restos`() {
        // Entran 200 kB además del margen; el audio pesa 1 MB de verdad.
        val justo = ArchivosDeChatsEnDisco(
            File(app, "chat-recibido"), File(app, "conversaciones"), { Duration.ofMillis(it.length()) },
            { 20_200_000L - app.walk().filter { f -> f.isFile }.sumOf { f -> f.length() } },
        )
        runBlocking { justo.recibir(zipMentiroso(1_000_000)) }

        assertThrows(SinEspacioParaElChat::class.java) { runBlocking { justo.duraciones(listOf("a.opus")) } }
        assertThrows(SinEspacioParaElChat::class.java) { runBlocking { justo.guardarAudios(listOf("a.opus")) } }

        assertEquals(listOf("chat.zip", "nombre.txt"), todo().map { it.name }.sorted())
        assertEquals(emptyList<File>(), File(app, "conversaciones").listFiles().orEmpty().toList())
    }

    @Test
    fun `un texto enorme se deja de leer`() {
        runBlocking { archivos.recibir(ChatInventado("a".repeat(11_000_000), archivoDeTexto = "chat.txt")) }

        assertThrows(IOException::class.java) { runBlocking { archivos.recibido()!!.leerLineas("chat.txt") {} } }
    }

    @Test
    fun `un ZIP a medio copiar no vale y uno roto falla`() {
        val cortado = object : ChatCompartido {
            override val nombre = "Chat.zip"
            override val bytes: Long? = null
            override fun abrir() = object : ByteArrayInputStream(ByteArray(10)) {
                override fun read(b: ByteArray): Int = throw IOException("se cortó")
            }
        }
        assertThrows(IOException::class.java) { runBlocking { archivos.recibir(cortado) } }
        assertNull(runBlocking { archivos.recibido() })

        val roto = object : ChatCompartido {
            override val nombre = "Chat.zip"
            override val bytes: Long? = null
            override fun abrir() = ByteArrayInputStream("no es un ZIP".toByteArray())
        }
        assertThrows(IOException::class.java) { runBlocking { archivos.recibir(roto); archivos.recibido() } }
    }

    @Test
    fun `borra una carpeta o las que ya no son de nadie`() = runBlocking {
        archivos.recibir(ChatInventado("x", listOf("a.opus")))
        val (una, otra, huerfana) = List(3) { archivos.guardarAudios(listOf("a.opus")).carpeta }

        archivos.borrarSalvo(setOf(una, otra))
        assertEquals(setOf(una, otra), File(app, "conversaciones").list()!!.toSet())
        assertTrue(huerfana !in setOf(una, otra))
        archivos.borrar(una)
        assertEquals(listOf(otra), File(app, "conversaciones").list()!!.toList())
    }
}