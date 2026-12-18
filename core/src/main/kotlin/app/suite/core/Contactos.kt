package app.suite.core

import org.json.JSONArray
import org.json.JSONObject

/** Utilidades de la agenda: teléfonos, duplicados y tarjetas vCard. */
object Contactos {
    private val ETIQUETAS = mapOf("CELL" to "móvil", "HOME" to "casa", "WORK" to "trabajo", "FAX" to "fax")

    /** «móvil: 600 111 222» → móvil y 600 111 222. */
    fun partes(t: String): Pair<String, String> = if (':' in t) t.substringBefore(':').trim() to t.substringAfter(':').trim() else "" to t.trim()
    fun cifras(t: String): String = partes(t).second.let { n -> (if (n.startsWith("+")) "+" else "") + n.filter(Char::isDigit) }

    /** Para comparar: los nueve últimos dígitos, así +34 600… y 600… son el mismo. */
    fun clave(t: String): String = cifras(t).filter(Char::isDigit).takeLast(9)

    private val TECLAS = "abc2def3ghi4jkl5mno6pqrs7tuv8wxyz9".let { s -> HashMap<Char, Char>().also { m -> val g = StringBuilder(); s.forEach { c -> if (c.isDigit()) { g.forEach { m[it] = c }; g.clear() } else g.append(c) } } }

    /** Busca como un teclado de teléfono: 262 encuentra a «Ana» y a quien tenga 262 en su número. */
    fun t9(contactos: List<JSONObject>, teclas: String, limite: Int = 8): List<JSONObject> {
        val t = teclas.filter(Char::isDigit)
        if (t.length < 2) return emptyList()
        return contactos.mapNotNull { c ->
            val palabras = Formato.llano(Tablas.contactos.titulo(c)).split(' ').map { p -> p.mapNotNull(TECLAS::get).joinToString("") }
            val nota = when { palabras.any { it.startsWith(t) } -> 0; c.textos("telefonos").any { t in cifras(it) } -> 1; else -> return@mapNotNull null }
            nota to c
        }.sortedBy { it.first }.take(limite).map { it.second }
    }

    /** Grupos de fichas que comparten teléfono, correo o nombre completo. */
    fun duplicados(l: List<JSONObject>): List<List<JSONObject>> {
        val padre = IntArray(l.size) { it }
        fun raiz(i: Int): Int { var x = i; while (padre[x] != x) { padre[x] = padre[padre[x]]; x = padre[x] }; return x }
        val visto = HashMap<String, Int>()
        l.forEachIndexed { i, c ->
            val k = c.textos("telefonos").map { "t" + clave(it) }.filter { it.length >= 8 } + c.textos("correos").map { "c" + partes(it).second.lowercase() } +
                listOfNotNull(Formato.llano(Tablas.contactos.titulo(c)).takeIf { ' ' in it }?.let { "n$it" })
            k.forEach { x -> visto.putIfAbsent(x, i)?.let { padre[raiz(i)] = raiz(it) } }
        }
        return l.indices.groupBy(::raiz).values.filter { it.size > 1 }.map { g -> g.map { l[it] } }
    }

    /** Une varias fichas en la primera: suma teléfonos y correos, y completa lo que le falte. */
    fun unir(g: List<JSONObject>): JSONObject = Almacen.copia(g.first()).also { r ->
        r.put("telefonos", JSONArray(g.flatMap { it.textos("telefonos") }.distinctBy(::clave)))
        r.put("correos", JSONArray(g.flatMap { it.textos("correos") }.distinctBy { partes(it).second.lowercase() }))
        r.put("nota", g.map { it.texto("nota") }.filter(String::isNotEmpty).distinct().joinToString("\n"))
        for (c in Tablas.contactos.campos) if (r.texto(c.id).isEmpty()) g.firstOrNull { it.texto(c.id).isNotEmpty() }?.let { r.put(c.id, it.get(c.id)) }
    }

    private fun esc(t: String) = t.replace("\\", "\\\\").replace("\n", "\\n").replace(",", "\\,").replace(";", "\\;")

    fun vcard(l: List<JSONObject>): String = l.joinToString("") { c ->
        val s = mutableListOf("BEGIN:VCARD", "VERSION:3.0", "N:${esc(c.texto("apellidos"))};${esc(c.texto("nombre"))};;;", "FN:${esc(Tablas.contactos.titulo(c))}")
        c.textos("telefonos").forEach { t -> val (e, n) = partes(t); s += "TEL;TYPE=${ETIQUETAS.entries.find { it.value == Formato.llano(e) || it.value == e.lowercase() }?.key ?: "VOICE"}:$n" }
        c.textos("correos").forEach { s += "EMAIL:${partes(it).second}" }
        for ((k, v) in listOf("empresa" to "ORG", "cargo" to "TITLE", "cumple" to "BDAY", "web" to "URL", "nota" to "NOTE")) if (c.texto(k).isNotEmpty()) s += "$v:${esc(c.texto(k))}"
        if (c.texto("direccion").isNotEmpty()) s += "ADR:;;${esc(c.texto("direccion"))};;;;"
        (s + "END:VCARD").joinToString("\r\n", postfix = "\r\n") { x -> x.chunked(70).joinToString("\r\n ") }
    }

    fun leerVcard(t: String): List<JSONObject> {
        val r = ArrayList<JSONObject>()
        var c: JSONObject? = null
        var tel = JSONArray(); var cor = JSONArray()
        // Primero se juntan las líneas partidas: con espacio delante, o con «=» al final en las antiguas.
        val lineas = ArrayList<String>()
        t.lines().forEach { l -> if ((l.startsWith(" ") || l.startsWith("\t")) && lineas.isNotEmpty()) lineas[lineas.size - 1] += l.drop(1) else if (lineas.lastOrNull()?.let { it.endsWith("=") && "QUOTED-PRINTABLE" in it.uppercase() } == true) lineas[lineas.size - 1] = lineas.last().dropLast(1) + l else lineas += l }
        for (l in lineas) {
            val cab = l.substringBefore(':').uppercase(); var v = l.substringAfter(':', "")
            if ("QUOTED-PRINTABLE" in cab) v = qp(v)
            fun campos() = Regex("(?<!\\\\);").split(v).map { it.replace("\\n", "\n").replace("\\N", "\n").replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\").trim() }
            val x = c
            when (cab.substringBefore(';').substringAfterLast('.')) {
                "BEGIN" -> { c = JSONObject(); tel = JSONArray(); cor = JSONArray() }
                "END" -> { if (x != null) { x.put("telefonos", tel).put("correos", cor); if (x.texto("nombre").isEmpty()) x.put("nombre", x.texto("apellidos").ifEmpty { x.texto("fn") }).also { if (x.texto("nombre") == x.texto("apellidos")) x.remove("apellidos") }; x.remove("fn"); if (x.texto("nombre").isNotEmpty()) r += x }; c = null }
                "N" -> campos().let { x?.put("apellidos", it.getOrElse(0) { "" })?.put("nombre", listOf(it.getOrElse(1) { "" }, it.getOrElse(2) { "" }).filter(String::isNotEmpty).joinToString(" ")) }
                "FN" -> x?.put("fn", campos().joinToString(" "))
                "TEL" -> if (v.isNotBlank()) tel.put((ETIQUETAS.entries.find { it.key in cab }?.let { "${it.value}: " } ?: "") + v.removePrefix("tel:").trim())
                "EMAIL" -> if (v.isNotBlank()) cor.put(v.trim())
                "ORG" -> x?.put("empresa", campos().filter(String::isNotEmpty).joinToString(", "))
                "TITLE" -> x?.put("cargo", campos().joinToString(" "))
                "BDAY" -> Regex("(\\d{4})-?(\\d\\d)-?(\\d\\d)").find(v)?.destructured?.let { (a, m, d) -> x?.put("cumple", "$a-$m-$d") }
                "URL" -> x?.put("web", v.trim())
                "NOTE" -> x?.put("nota", campos().joinToString("; "))
                "ADR" -> x?.put("direccion", campos().filter(String::isNotEmpty).joinToString(", "))
            }
        }
        return r
    }

    private fun qp(t: String): String {
        val o = java.io.ByteArrayOutputStream(); var i = 0
        while (i < t.length) { val h = if (t[i] == '=' && i + 2 < t.length) t.substring(i + 1, i + 3).toIntOrNull(16) else null; if (h != null) { o.write(h); i += 3 } else { o.write(t[i].toString().toByteArray()); i++ } }
        return o.toString("UTF-8")
    }
}
