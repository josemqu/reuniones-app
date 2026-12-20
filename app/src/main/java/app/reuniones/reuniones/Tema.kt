package app.reuniones.reuniones

/** Cómo se ve la app: como el teléfono, siempre clara o siempre oscura. */
enum class Tema {
    SISTEMA, CLARO, OSCURO;

    fun esOscuro(sistemaOscuro: Boolean): Boolean = when (this) {
        SISTEMA -> sistemaOscuro
        CLARO -> false
        OSCURO -> true
    }
}

/** Donde queda guardado el Tema. Sabe nada de pantallas. */
interface AlmacenDeTema {
    fun leer(): String?
    fun guardar(valor: String)
}

/** El Tema elegido por el usuario. Por defecto, el del sistema. */
class PreferenciaDeTema(private val almacen: AlmacenDeTema) {
    fun actual(): Tema =
        Tema.entries.firstOrNull { it.name == almacen.leer() } ?: Tema.SISTEMA

    fun elegir(tema: Tema) = almacen.guardar(tema.name)
}
