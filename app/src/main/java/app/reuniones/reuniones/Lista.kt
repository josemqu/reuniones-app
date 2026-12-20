package app.reuniones.reuniones

import java.text.Normalizer
import java.time.Instant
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

enum class GrupoDeFecha { HOY, ESTA_SEMANA, ANTES }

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
            addAll(it.decisiones)
            it.tareas.forEach { t -> add(t.descripcion); t.responsable?.let(::add); t.fecha?.let(::add) }
            addAll(it.pendientes)
        }
    }.joinToString("\n")
    return FilaDeLista(
        reunion = reunion,
        cuentas = resumen?.let { CuentasDelResumen(it.temas.size, it.decisiones.size, it.tareas.size, it.pendientes.size) },
        hablantes = transcripcion.orEmpty().map { it.hablante }.distinct().sorted()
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

/**
 * La fecha corta de una Reunión que no es de hoy: "18 dic", o "18 dic 2025" si no es del año actual.
 * Si es de hoy devuelve null: la Lista muestra la hora.
 */
fun fechaCortaSiNoEsHoy(inicio: Instant, ahora: Instant, zona: ZoneId): String? {
    val hoy = ahora.atZone(zona).toLocalDate()
    val dia = inicio.atZone(zona).toLocalDate()
    if (!dia.isBefore(hoy)) return null
    val base = "${dia.dayOfMonth} ${MESES_CORTOS[dia.monthValue - 1]}"
    return if (dia.year == hoy.year) base else "$base ${dia.year}"
}

/**
 * Agrupa por día de inicio, en el orden de la lista: Hoy, Esta semana (los 6 días anteriores) y Antes.
 * Los grupos vacíos no están.
 */
fun List<FilaDeLista>.agruparPorFecha(ahora: Instant, zona: ZoneId): List<GrupoDeFilas> {
    val hoy = ahora.atZone(zona).toLocalDate()
    return groupBy { fila ->
        val dia = fila.reunion.inicio.atZone(zona).toLocalDate()
        when {
            !dia.isBefore(hoy) -> GrupoDeFecha.HOY
            !dia.isBefore(hoy.minusDays(6)) -> GrupoDeFecha.ESTA_SEMANA
            else -> GrupoDeFecha.ANTES
        }
    }.entries.sortedBy { it.key }.map { GrupoDeFilas(it.key, it.value) }
}
