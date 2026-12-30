package app.reuniones.ui

/** Dónde va un papel de la pila, en px desde el principio de la pila. [tapado]: cuánto de su cuerpo quedó bajo su propio título. */
data class LugarDePapel(val titulo: Int, val cuerpo: Int, val tapado: Int)

/**
 * Acomoda los papeles apilados. [arriba] es cuánto de la pila ya pasó el borde de arriba de la lista (negativo si
 * todavía no llegó) y [alto], el alto visible de la lista.
 *
 * Cada título frena debajo de los anteriores. El papel frena con él si entra entero en la pantalla; si no, sigue
 * corriendo hasta que se ve su final, para que no quede texto sin poder leerse. Nada pasa el final de la pila, y los
 * papeles de abajo paran [borde] px antes: el último termina rasgado y no deben asomar por ahí.
 */
fun lugaresDePapeles(titulos: List<Int>, cuerpos: List<Int>, arriba: Int, alto: Int, apilar: Boolean, borde: Int = 0): List<LugarDePapel> {
    val total = titulos.sum() + cuerpos.sum()
    var natural = 0
    var freno = 0
    return titulos.indices.map { i ->
        val titulo = titulos[i]
        val papel = titulo + cuerpos[i]
        val fin = if (i == titulos.lastIndex) total else total - borde
        val lugar = if (apilar) {
            val yTitulo = maxOf(natural, minOf(arriba + freno, fin - titulo))
            val yPapel = maxOf(natural, minOf(arriba + minOf(freno, alto - papel), fin - papel))
            LugarDePapel(yTitulo, yPapel + titulo, (yTitulo - yPapel).coerceIn(0, cuerpos[i]))
        } else {
            LugarDePapel(natural, natural + titulo, 0)
        }
        natural += papel
        freno += titulo
        lugar
    }
}
