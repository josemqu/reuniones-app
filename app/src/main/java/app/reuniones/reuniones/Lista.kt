package app.reuniones.reuniones

import app.reuniones.conversaciones.AvanceDeAudios
import app.reuniones.conversaciones.Conversacion
import app.reuniones.conversaciones.PALABRA_AUTOR
import app.reuniones.conversaciones.personas
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId

/** Cuántos ítems tiene cada parte del Resumen. */
data class CuentasDelResumen(val temas: Int, val decisiones: Int, val tareas: Int, val pendientes: Int)

/** Un Hablante de la Reunión, o un Autor de la Conversación: su número ("Hablante 2") y el nombre que se muestra. */
data class HablanteDeFila(val numero: Int, val nombre: String)

/** Una fila de la Lista: una Reunión o una Conversación. Las dos pueden tener el mismo id. */
sealed interface FilaDeLista {
    /** La identifica en toda la Lista, también entre una Reunión y una Conversación con el mismo id. */
    val clave: String

    /** Cuándo pasó, para ordenar y agrupar: el inicio de la Reunión o el último mensaje de la Conversación. */
    fun momento(zona: ZoneId): LocalDateTime
    val textoBuscable: String
}

/**
 * Una Reunión con lo que muestra la Lista.
 * [cuentas] es null sin Resumen. [costoDolares] es null sin datos de Costo.
 * [sinVoz]: la Reunión terminó de procesarse y no hay Resumen porque no se detectó voz.
 */
data class FilaDeReunion(
    val reunion: Reunion,
    val cuentas: CuentasDelResumen?,
    val hablantes: List<HablanteDeFila>,
    val costoDolares: Double?,
    val sinVoz: Boolean,
    override val textoBuscable: String,
) : FilaDeLista {
    override val clave get() = "reunion-${reunion.id}"
    override fun momento(zona: ZoneId): LocalDateTime = reunion.inicio.atZone(zona).toLocalDateTime()
}

/** Una Conversación con lo que muestra la Lista. */
data class FilaDeConversacion(
    val conversacion: Conversacion,
    override val textoBuscable: String,
    /** Las cuentas de su Resumen. Null sin Resumen. */
    val cuentas: CuentasDelResumen? = null,
    /** «Transcribiendo audio 3 de 6». Null si no se está transcribiendo. */
    val avance: AvanceDeAudios? = null,
) : FilaDeLista {
    override val clave get() = "conversacion-${conversacion.id}"
    override fun momento(zona: ZoneId): LocalDateTime = conversacion.ultimoMensaje

    /** Las personas de la Conversación: dos Autores con el mismo nombre cuentan una vez. */
    val autores: List<HablanteDeFila> get() = conversacion.autores.personas().map { HablanteDeFila(it.autor, it.nombre) }
}

/** Lo que se busca en una Conversación: su título, su Resumen (con los nombres de los Autores) y el nombre original del chat. Nunca sus mensajes. */
internal fun filaDeLista(
    conversacion: Conversacion,
    resumen: Resumen? = null,
    avance: AvanceDeAudios? = null,
): FilaDeConversacion = FilaDeConversacion(
    conversacion,
    textoBuscable = normalizar(
        (listOf(conversacion.titulo) + resumen?.conNombres(conversacion.nombresDeAutores, PALABRA_AUTOR)?.textos().orEmpty() + conversacion.nombreDelChat)
            .joinToString("\n"),
    ),
    avance = avance,
    cuentas = resumen?.let { CuentasDelResumen(it.temas.size, it.decisiones.size, it.tareas.size, it.pendientes.size) },
)

/** Las Reuniones y las Conversaciones en una sola Lista, de la más nueva a la más vieja. */
fun juntarFilas(reuniones: List<FilaDeReunion>, conversaciones: List<FilaDeConversacion>, zona: ZoneId): List<FilaDeLista> =
    (reuniones + conversaciones).sortedByDescending { it.momento(zona) }

/**
 * Un grupo de la Lista por fecha de inicio. [nombre] es lo que dice la etiqueta. [clave] lo identifica y se puede
 * guardar.
 */
sealed class GrupoDeFecha(val nombre: String, val clave: String) {
    data object Hoy : GrupoDeFecha("Hoy", "hoy")
    data object EstaSemana : GrupoDeFecha("Esta semana", "semana")
    data object EsteMes : GrupoDeFecha("Este mes", "mes")

    /** Todo lo anterior al mes actual. */
    data object Antes : GrupoDeFecha("Antes", "antes")
}

data class GrupoDeFilas<out F : FilaDeLista>(val grupo: GrupoDeFecha, val filas: List<F>)

internal fun filaDeLista(
    reunion: Reunion,
    resumen: Resumen?,
    transcripcion: List<Segmento>?,
    nombres: Map<Int, String>,
    costo: Costo?,
): FilaDeReunion {
    val conNombres = resumen?.conNombres(nombres)
    val texto = (listOf(reunion.titulo.orEmpty()) + conNombres?.let { listOf(it.titulo) + it.textos() }.orEmpty()).joinToString("\n")
    return FilaDeReunion(
        reunion = reunion,
        cuentas = resumen?.let { CuentasDelResumen(it.temas.size, it.decisiones.size, it.tareas.size, it.pendientes.size) },
        hablantes = transcripcion.orEmpty().map { personaDe(it.hablante, nombres) }.distinct().sorted()
            .map { HablanteDeFila(it, nombreHablante(it, nombres)) },
        costoDolares = Estadisticas.de(costo).totalDolares,
        sinVoz = reunion.estado == EstadoReunion.LISTA && resumen == null,
        textoBuscable = normalizar(texto),
    )
}

/** Todo lo que dice el Resumen, para buscarlo: temas, decisiones, Tareas (con responsable y fecha) y pendientes. */
private fun Resumen.textos(): List<String> = buildList {
    addAll(temas)
    addAll(decisiones.map { it.texto })
    tareas.forEach { t -> add(t.descripcion); t.responsable?.let(::add); t.fecha?.let(::add) }
    addAll(pendientes.map { it.texto })
}

private fun normalizar(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase()

/** Las filas cuyo título, Resumen o nombre original del chat tienen [texto], sin mirar mayúsculas ni tildes. Un texto en blanco las deja todas. */
fun <F : FilaDeLista> List<F>.buscar(texto: String): List<F> {
    val buscado = normalizar(texto.trim())
    if (buscado.isEmpty()) return this
    return filter { buscado in it.textoBuscable }
}

private val MESES_CORTOS = listOf("ene", "feb", "mar", "abr", "may", "jun", "jul", "ago", "sep", "oct", "nov", "dic")

/** Lo que dice la hoja de calendario de una fila: [dia] "18" y [mes] "DIC". La del mes actual se destaca. */
data class HojaDeCalendario(val dia: String, val mes: String, val esDelMesActual: Boolean)

/** La hoja del día en que empezó la Reunión. Si no es del año actual, el mes lleva el año: "DIC 25". */
fun hojaDeCalendario(inicio: Instant, ahora: Instant, zona: ZoneId): HojaDeCalendario =
    hojaDeCalendario(inicio.atZone(zona).toLocalDate(), hoy = ahora.atZone(zona).toLocalDate())

/** La hoja de un día. */
fun hojaDeCalendario(dia: LocalDate, hoy: LocalDate): HojaDeCalendario {
    val mes = MESES_CORTOS[dia.monthValue - 1].uppercase()
    return HojaDeCalendario(
        dia = dia.dayOfMonth.toString(),
        mes = if (dia.year == hoy.year) mes else "$mes ${"%02d".format(dia.year % 100)}",
        esDelMesActual = dia.year == hoy.year && dia.month == hoy.month,
    )
}

/** La hoja de una Conversación de varios días: "27–28", con el mes del último día. De un solo día, la de ese día. */
fun hojaDeCalendario(primero: LocalDate, ultimo: LocalDate, hoy: LocalDate): HojaDeCalendario {
    val hoja = hojaDeCalendario(ultimo, hoy)
    return if (primero == ultimo) hoja else hoja.copy(dia = "${primero.dayOfMonth}–${ultimo.dayOfMonth}")
}

/**
 * Agrupa por día (ver [FilaDeLista.momento]), en el orden de la lista: Hoy, Esta semana (los 6 días anteriores), Este mes (el resto
 * del mes actual) y Antes (todo lo anterior al mes actual). Los grupos vacíos no están.
 */
fun <F : FilaDeLista> List<F>.agruparPorFecha(ahora: Instant, zona: ZoneId): List<GrupoDeFilas<F>> {
    val hoy = ahora.atZone(zona).toLocalDate()
    val mesActual = YearMonth.from(hoy)
    val orden = listOf(GrupoDeFecha.Hoy, GrupoDeFecha.EstaSemana, GrupoDeFecha.EsteMes, GrupoDeFecha.Antes)
    return groupBy { fila ->
        val dia = fila.momento(zona).toLocalDate()
        when {
            !dia.isBefore(hoy) -> GrupoDeFecha.Hoy
            !dia.isBefore(hoy.minusDays(6)) -> GrupoDeFecha.EstaSemana
            YearMonth.from(dia) == mesActual -> GrupoDeFecha.EsteMes
            else -> GrupoDeFecha.Antes
        }
    }.entries.sortedBy { orden.indexOf(it.key) }.map { GrupoDeFilas(it.key, it.value) }
}