package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Agenda, tareas, avisos, memoria y rutinas: lo que convierte al asistente en una secretaría. */
class Secretaria(private val s: Suite) {
    private val a get() = s.almacen
    private fun cuando(f: JSONObject): LocalDateTime? = Formato.fecha(f.texto("fecha"))?.atTime(LocalTime.parse(f.texto("hora").ifEmpty { "09:00" }))

    /** Huecos libres de al menos [minutos] dentro de la jornada. Una cita sin duración ocupa una hora. */
    fun huecos(dia: LocalDate, minutos: Long, desde: LocalTime = LocalTime.of(9, 0), hasta: LocalTime = LocalTime.of(18, 0)): List<Pair<LocalTime, LocalTime>> {
        val ocupado = a.listar("citas").filter { it.texto("fecha") == dia.toString() && it.texto("hora").isNotEmpty() && !it.optBoolean("hecha") }.map { c ->
            val i = LocalTime.parse(c.texto("hora")); val d = c.dec("duracion").toLong().takeIf { it > 0 } ?: 60
            i to if (Duration.between(i, LocalTime.MAX).toMinutes() < d) LocalTime.MAX else i.plusMinutes(d)
        }.sortedBy { it.first }
        val r = ArrayList<Pair<LocalTime, LocalTime>>(); var libre = desde
        for ((i, f) in ocupado) { if (i > libre && Duration.between(libre, minOf(i, hasta)).toMinutes() >= minutos) r += libre to minOf(i, hasta); if (f > libre) libre = f; if (libre >= hasta) break }
        if (libre < hasta && Duration.between(libre, hasta).toMinutes() >= minutos) r += libre to hasta
        return r
    }

    /** Lo que hay que tener presente un día: citas, tareas que vencen y cumpleaños. */
    fun dia(d: LocalDate): JSONObject {
        fun l(t: Tabla, f: (JSONObject) -> Boolean) = JSONArray(a.listar(t.id).filter(f).sortedBy { it.texto("fecha") + it.texto("hora") })
        return JSONObject().put("dia", d.toString()).put("citas", l(Tablas.citas) { it.texto("fecha") == d.toString() && !it.optBoolean("hecha") })
            .put("tareas", l(Tablas.tareas) { !it.optBoolean("hecha") && it.texto("fecha").let { f -> f.isNotEmpty() && f <= d.toString() } })
            .put("cumpleanos", JSONArray(runCatching { s.fuente(Tablas.contactos).listar() }.getOrDefault(emptyList()).filter { it.texto("cumple").drop(5) == d.toString().drop(5) }.map(Tablas.contactos.titulo)))
    }

    class Aviso(val clave: String, val titulo: String, val texto: String, val momento: LocalDateTime)

    /** Avisos desde [desde]: el de cada cita, a los minutos que diga, y el de las tareas con hora. */
    fun avisos(desde: LocalDateTime): List<Aviso> = (a.listar("citas").map { it to (it.texto("aviso").toLongOrNull() ?: 15L) } + a.listar("tareas").filter { it.has("hora") }.map { it to 0L }).mapNotNull { (f, m) ->
        val c = cuando(f) ?: return@mapNotNull null
        val t = if (f.has("asunto")) Tablas.citas else Tablas.tareas
        if (f.optBoolean("hecha")) null else Aviso("${t.id}-${f.texto("id")}-$c", t.titulo(f), listOf("%02d:%02d".format(c.hour, c.minute), f.texto("lugar"), f.texto("con")).filter(String::isNotEmpty).joinToString(", "), c.minusMinutes(m))
    }.filter { it.momento >= desde }.sortedBy { it.momento }

    // ---- Memoria

    fun recuerdos(): List<JSONObject> = a.listar("memoria")
    fun recordar(t: String): String {
        if (t.isBlank()) throw ErrorHerramienta("No hay nada que recordar.")
        recuerdos().find { Formato.llano(it.texto("texto")) == Formato.llano(t) }?.let { return it.texto("id") }
        if (recuerdos().size >= 200) throw ErrorHerramienta("La memoria está llena. Olvida algo antes.")
        return a.guardar("memoria", JSONObject().put("texto", t.trim().take(500)).put("fecha", LocalDate.now().toString()))
    }

    /** Los recuerdos que van en cada conversación: los que tienen que ver con la pregunta y los últimos. */
    fun oportunos(pregunta: String, maximo: Int = 12): List<String> {
        val p = Regex("[a-z0-9ñ]{3,}").findAll(Formato.llano(pregunta)).map { it.value.take(5) }.toSet()
        return recuerdos().map { it.texto("texto") }.asReversed().sortedByDescending { t -> Regex("[a-z0-9ñ]{3,}").findAll(Formato.llano(t)).count { it.value.take(5) in p } }.take(maximo)
    }

    // ---- Rutinas

    /** Las rutinas que tocan ahora y todavía no se han hecho hoy. */
    fun rutinasPendientes(ahora: LocalDateTime): List<JSONObject> = a.listar("rutinas").filter { r ->
        val hora = LocalTime.parse(r.texto("hora"))
        val toca = when (r.texto("dias")) { "Laborables" -> ahora.dayOfWeek.value <= 5; "Lunes" -> ahora.dayOfWeek.value == 1; else -> true }
        toca && !r.optBoolean("parada") && ahora.toLocalTime() >= hora && r.texto("ultima") != ahora.toLocalDate().toString()
    }

    /** Hace una rutina. Como nadie está mirando, solo puede leer y preparar: lo delicado se rechaza sin preguntar. */
    fun hacer(r: JSONObject, ahora: LocalDateTime): JSONObject {
        a.guardar("rutinas", r.put("ultima", ahora.toLocalDate().toString())) // antes de empezar: si falla, no se repite sin parar
        val texto = try { s.asistente(Riesgo.ESCRIBIR).preguntar(r.texto("peticion")) } catch (e: ErrorHerramienta) { "No se ha podido hacer. ${e.message}" }
        val i = JSONObject().put("rutina", r.texto("nombre")).put("momento", ahora.withNano(0).toString()).put("texto", texto)
        a.transaccion {
            i.put("id", a.guardar("informes", i))
            a.listar("informes").dropLast(100).forEach { a.borrar("informes", it.texto("id")) }
        }
        return i
    }

    fun informes(): List<JSONObject> = a.listar("informes").asReversed()
}
