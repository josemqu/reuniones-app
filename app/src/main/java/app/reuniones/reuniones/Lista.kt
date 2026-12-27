package app.reuniones.reuniones

import java.text.Normalizer
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** Cuántos ítems tiene cada parte del Resumen. */
data class CuentasDelResumen(val temas: Int, val decisiones: Int, val tareas: Int, val pendientes: Int)

/** Un Hablante de la Reunión: su número ("Hablante 2") y el nombre que se muestra. */
data class HablanteDeFila(val numero: Int, val nombre: String)

/**
 * Una Reunión con lo que muestra la Lista.
 * [cuentas] es null sin Resumen. [costoDolares] es null sin datos de Costo.
 * [sinVoz]: la Reunión terminó de procesarse y no hay Resumen porque no se detectó voz.
 */
data class FilaDeLista(
    val reunion: Reunion,
    val cuentas: CuentasDelResumen?,
    val hablantes: List<HablanteDeFila>,
    val costoDolares: Double?,
    val sinVoz: Boolean,
    internal val textoBuscable: String,
)

/**
 * Un grupo de la Lista por fecha de inicio. [nombre] es lo que dice la etiqueta. [clave] lo identifica y se puede
 * guardar. [abiertoSinTocar] dice si el grupo se ve abierto mientras el usuario no lo toque.
 */
sealed class GrupoDeFecha(val nombre: String, val clave: String, val abiertoSinTocar: Boolean = true) {
    data object Hoy : GrupoDeFecha("Hoy", "hoy")
    data object EstaSemana : GrupoDeFecha("Esta semana", "semana")
    data object EsteMes : GrupoDeFecha("Este mes", "mes")

    /** Todo lo anterior al mes actual. Viene plegado. */
    data object Antes : GrupoDeFecha("Antes", "antes", abiertoSinTocar = false)
}

data class GrupoDeFilas(val grupo: GrupoDeFecha, val filas: List<FilaDeLista>)

internal fun filaDeLista(
    reunion: Reunion,
    resumen: Resumen?,
    transcripcion: List<Segmento>?,
    nombres: Map<Int, String>,
    costo: Costo?,
): FilaDeLista {
    val conNombres = resumen?.conNombres(nombres)
    val texto = buildList {
        add(reunion.titulo.orEmpty())
        conNombres?.let {
            add(it.titulo)
            addAll(it.temas)
            addAll(it.decisiones.map { d -> d.texto })
            it.tareas.forEach { t -> add(t.descripcion); t.responsable?.let(::add); t.fecha?.let(::add) }
            addAll(it.pendientes.map { p -> p.texto })
        }
    }.joinToString("\n")
    return FilaDeLista(
        reunion = reunion,
        cuentas = resumen?.let { CuentasDelResumen(it.temas.size, it.decisiones.size, it.tareas.size, it.pendientes.size) },
        hablantes = transcripcion.orEmpty().map { personaDe(it.hablante, nombres) }.distinct().sorted()
            .map { HablanteDeFila(it, nombreHablante(it, nombres)) },
        costoDolares = Estadisticas.de(costo).totalDolares,
        sinVoz = reunion.estado == EstadoReunion.LISTA && resumen == null,
        textoBuscable = normalizar(texto),
    )
}

private fun normalizar(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** Las filas cuyo título o Resumen tienen [texto], sin mirar mayúsculas ni tildes. Un texto en blanco las deja todas. */
fun List<FilaDeLista>.buscar(texto: String): List<FilaDeLista> {
    val buscado = normalizar(texto.trim())
    if (buscado.isEmpty()) return this
    return filter { buscado in it.textoBuscable }
}

private val MESES_CORTOS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** Lo que dice la hoja de calendario de una Reunión: [dia] "18" y [mes] "DIC". La del mes actual se destaca. */
data class HojaDeCalendario(val dia: String, val mes: String, val esDelMesActual: Boolean)

/** La hoja del día en que empezó la Reunión. Si no es del año actual, el mes lleva el año: "DIC 25". */
fun hojaDeCalendario(inicio: Instant, ahora: Instant, zona: ZoneId): HojaDeCalendario {
    val dia = inicio.atZone(zona).toLocalDate()
    val mes = MESES_CORTOS[dia.monthValue - 1].uppercase()
    val hoy = ahora.atZone(zona).toLocalDate()
    return HojaDeCalendario(
        dia = dia.dayOfMonth.toString(),
        mes = if (dia.year == hoy.year) mes else "$mes ${"%02d".format(dia.year % 100)}",
        esDelMesActual = dia.year == hoy.year && dia.month == hoy.month,
    )
}

/**
 * Agrupa por día de inicio, en el orden de la lista: Hoy, Esta semana (los 6 días anteriores), Este mes (el resto
 * del mes actual) y Antes (todo lo anterior al mes actual). Los grupos vacíos no están.
 */
fun List<FilaDeLista>.agruparPorFecha(ahora: Instant, zona: ZoneId): List<GrupoDeFilas> {
    val hoy = ahora.atZone(zona).toLocalDate()
    val mesActual = YearMonth.from(hoy)
    val orden = listOf(GrupoDeFecha.Hoy, GrupoDeFecha.EstaSemana, GrupoDeFecha.EsteMes, GrupoDeFecha.Antes)
    return groupBy { fila ->
        val dia = fila.reunion.inicio.atZone(zona).toLocalDate()
        when {
            !dia.isBefore(hoy) -> GrupoDeFecha.Hoy
            !dia.isBefore(hoy.minusDays(6)) -> GrupoDeFecha.EstaSemana
            YearMonth.from(dia) == mesActual -> GrupoDeFecha.EsteMes
            else -> GrupoDeFecha.Antes
        }
    }.entries.sortedBy { orden.indexOf(it.key) }.map { GrupoDeFilas(it.key, it.value) }
}
