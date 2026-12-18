package app.suite.core

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/** [estilo]: T1 y T2 títulos, L elemento de lista, P párrafo. */
data class Bloque(val estilo: String, val texto: String)

/** Un archivo de Office abierto: se cambia solo lo editado y el resto del paquete se conserva byte a byte. */
class Paquete private constructor(private val partes: LinkedHashMap<String, ByteArray>) {
    val nombres: Set<String> get() = partes.keys
    fun xml(n: String): Document = leerXml(partes[n] ?: throw ErrorHerramienta("El archivo está incompleto: falta $n."))
    fun poner(n: String, d: Document) { partes[n] = escribirXml(d) }
    fun poner(n: String, t: String) { partes[n] = t.toByteArray() }
    fun quitar(n: String) { partes.remove(n) }

    fun bytes(): ByteArray = ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z -> partes.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()

    companion object {
        private const val MAXIMO = 200L shl 20
        fun abrir(f: File): Paquete {
            val m = LinkedHashMap<String, ByteArray>()
            var total = 0L
            ZipInputStream(f.inputStream().buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    val o = ByteArrayOutputStream()
                    val b = ByteArray(65536)
                    while (true) { val n = z.read(b); if (n < 0) break; total += n; if (total > MAXIMO) throw ErrorHerramienta("El archivo es demasiado grande."); o.write(b, 0, n) }
                    m[e.name] = o.toByteArray()
                }
            }
            if (m.isEmpty()) throw ErrorHerramienta("No es un archivo de Office válido (.docx, .xlsx o .pptx).")
            return Paquete(m)
        }

        fun nuevo(partes: Map<String, String>) = Paquete(LinkedHashMap(partes.mapValues { (CAB + it.value).toByteArray() }))
        private const val CAB = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"

        private fun leerXml(b: ByteArray): Document {
            // Los documentos de Office no llevan DOCTYPE; rechazarlo evita las entidades externas.
            if (b.decodeToString(0, minOf(b.size, 2000)).contains("<!DOCTYPE", true)) throw ErrorHerramienta("El archivo contiene algo que no es seguro abrir.")
            return DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(ByteArrayInputStream(b))
        }

        private fun escribirXml(d: Document): ByteArray = ByteArrayOutputStream().also {
            TransformerFactory.newInstance().newTransformer().transform(DOMSource(d), StreamResult(it))
        }.toByteArray()
    }
}

internal fun Node.hijos(n: String): List<Element> = (0 until childNodes.length).map { childNodes.item(it) }.filterIsInstance<Element>().filter { it.localName == n }
internal fun Element.todos(n: String): List<Element> = getElementsByTagNameNS("*", n).let { l -> (0 until l.length).map { l.item(it) as Element } }
private fun esc(t: String) = t.filter { it >= ' ' || it == '\n' || it == '\t' }.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** Word. Los párrafos que no se tocan conservan su formato; al cambiar uno, toma el del primer fragmento. */
object Word {
    private const val W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    private fun parrafos(d: Document) = d.documentElement.todos("p")
    private fun texto(p: Element): String = p.todos("r").flatMap { r -> (0 until r.childNodes.length).map { r.childNodes.item(it) } }.joinToString("") {
        when (it.localName) { "t" -> it.textContent; "tab" -> "\t"; "br" -> "\n"; else -> "" }
    }
    private fun estilo(p: Element): String {
        val s = p.hijos("pPr").firstOrNull()?.hijos("pStyle")?.firstOrNull()?.getAttributeNS(W, "val").orEmpty().lowercase()
        return when {
            s == "title" || s == "ttulo" || s.endsWith("1") && ("head" in s || "tulo" in s) -> "T1"
            "head" in s || "tulo" in s -> "T2"
            p.hijos("pPr").firstOrNull()?.hijos("numPr")?.isNotEmpty() == true || "list" in s -> "L"
            else -> "P"
        }
    }

    fun leer(f: File): List<Bloque> = parrafos(Paquete.abrir(f).xml("word/document.xml")).map { Bloque(estilo(it), texto(it)) }

    /** Sustituye el texto de los párrafos indicados por su posición y añade los nuevos al final. */
    fun editar(f: File, cambios: Map<Int, String>, nuevos: List<Bloque> = emptyList()) {
        val paq = Paquete.abrir(f)
        val d = paq.xml("word/document.xml")
        val ps = parrafos(d)
        for ((i, t) in cambios) {
            val p = ps.getOrNull(i) ?: throw ErrorHerramienta("No existe el párrafo $i.")
            if (texto(p) == t) continue
            val rs = p.todos("r").filter { it.hijos("drawing").isEmpty() && it.hijos("pict").isEmpty() }
            val formato = rs.firstOrNull()?.hijos("rPr")?.firstOrNull()?.cloneNode(true)
            rs.forEach { it.parentNode.removeChild(it) }
            p.appendChild(fragmento(d, t, formato))
        }
        val cuerpo = d.documentElement.hijos("body").first()
        val fin = cuerpo.hijos("sectPr").lastOrNull()
        nuevos.forEach { b -> cuerpo.insertBefore(d.createElementNS(W, "w:p").apply {
            if (b.estilo != "P") appendChild(d.createElementNS(W, "w:pPr").apply { appendChild(d.createElementNS(W, "w:pStyle").apply { setAttributeNS(W, "w:val", ESTILOS[b.estilo]) }) })
            appendChild(fragmento(d, b.texto, null))
        }, fin) }
        paq.poner("word/document.xml", d)
        f.writeBytes(paq.bytes())
    }

    private fun fragmento(d: Document, t: String, formato: Node?): Element = d.createElementNS(W, "w:r").apply {
        formato?.let { appendChild(it) }
        t.lines().forEachIndexed { i, l ->
            if (i > 0) appendChild(d.createElementNS(W, "w:br"))
            appendChild(d.createElementNS(W, "w:t").apply { setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve"); textContent = l })
        }
    }

    private val ESTILOS = mapOf("T1" to "Heading1", "T2" to "Heading2", "L" to "ListParagraph")

    fun crear(f: File, bloques: List<Bloque>) {
        fun est(id: String, n: String, tam: Int, extra: String = "") = "<w:style w:type=\"paragraph\" w:styleId=\"$id\"><w:name w:val=\"$n\"/><w:basedOn w:val=\"Normal\"/><w:pPr>$extra</w:pPr><w:rPr>${if (tam > 22) "<w:b/>" else ""}<w:sz w:val=\"$tam\"/></w:rPr></w:style>"
        f.writeBytes(Paquete.nuevo(mapOf(
            "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/><Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/></Types>",
            "_rels/.rels" to REL("officeDocument", "word/document.xml"),
            "word/_rels/document.xml.rels" to REL("styles", "styles.xml"),
            "word/styles.xml" to "<w:styles xmlns:w=\"$W\"><w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii=\"Calibri\" w:hAnsi=\"Calibri\"/><w:sz w:val=\"22\"/><w:lang w:val=\"es-ES\"/></w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after=\"160\" w:line=\"259\" w:lineRule=\"auto\"/></w:pPr></w:pPrDefault></w:docDefaults><w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/></w:style>${est("Heading1", "heading 1", 36, "<w:keepNext/><w:outlineLvl w:val=\"0\"/>")}${est("Heading2", "heading 2", 28, "<w:keepNext/><w:outlineLvl w:val=\"1\"/>")}${est("ListParagraph", "List Paragraph", 22, "<w:ind w:left=\"720\"/>")}</w:styles>",
            "word/document.xml" to "<w:document xmlns:w=\"$W\"><w:body>" + bloques.joinToString("") { b ->
                "<w:p>" + (ESTILOS[b.estilo]?.let { "<w:pPr><w:pStyle w:val=\"$it\"/></w:pPr>" } ?: "") + "<w:r>" + b.texto.lines().joinToString("<w:br/>") { "<w:t xml:space=\"preserve\">${esc(it)}</w:t>" } + "</w:r></w:p>"
            } + "<w:sectPr><w:pgSz w:w=\"11906\" w:h=\"16838\"/><w:pgMar w:top=\"1417\" w:right=\"1701\" w:bottom=\"1417\" w:left=\"1701\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/></w:sectPr></w:body></w:document>",
        )).bytes())
    }
}

@Suppress("FunctionName")
private fun REL(tipo: String, destino: String, id: String = "rId1") = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"$id\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/$tipo\" Target=\"$destino\"/></Relationships>"

/** Excel. Lee y escribe celdas, y calcula las fórmulas más habituales. */
class Excel private constructor(private val archivo: File, private val paq: Paquete) {
    class Celda(val valor: String, val formula: String?, val numero: Boolean)

    val hojas: List<String>
    private val partes: List<String>
    private val compartidas: List<String>
    private val docs = HashMap<Int, Document>()
    private val celdas = HashMap<Int, HashMap<String, Celda>>()
    private val tocadas = HashSet<Int>()

    init {
        val rels = paq.xml("xl/_rels/workbook.xml.rels").documentElement.todos("Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        val h = paq.xml("xl/workbook.xml").documentElement.todos("sheet")
        hojas = h.map { it.getAttribute("name") }
        partes = h.map { e -> rels[e.getAttributeNS(R, "id")]!!.let { if (it.startsWith("/")) it.drop(1) else "xl/$it" } }
        compartidas = if ("xl/sharedStrings.xml" in paq.nombres) paq.xml("xl/sharedStrings.xml").documentElement.hijos("si").map { s -> s.todos("t").filter { it.parentNode.localName != "rPh" }.joinToString("") { it.textContent } } else emptyList()
    }

    private fun doc(h: Int) = docs.getOrPut(h) { paq.xml(partes[h]) }
    private fun hoja(h: Int): HashMap<String, Celda> = celdas.getOrPut(h) {
        val m = HashMap<String, Celda>()
        for (c in doc(h).documentElement.todos("c")) {
            val v = c.hijos("v").firstOrNull()?.textContent.orEmpty()
            val f = c.hijos("f").firstOrNull()?.textContent?.takeIf { it.isNotEmpty() }
            val t = c.getAttribute("t")
            m[c.getAttribute("r")] = Celda(when (t) { "s" -> compartidas.getOrElse(v.toIntOrNull() ?: -1) { "" }; "inlineStr" -> c.todos("t").joinToString("") { it.textContent }; "b" -> if (v == "1") "VERDADERO" else "FALSO"; else -> v }, f, t == "" || t == "n")
        }
        m
    }

    fun tamano(h: Int): Pair<Int, Int> = hoja(h).keys.map(::pos).let { l -> (l.maxOfOrNull { it.first } ?: 0) to (l.maxOfOrNull { it.second } ?: 0) }
    fun celda(h: Int, ref: String): Celda? = hoja(h)[ref]

    /** El valor ya calculado. Si la fórmula usa algo que no conocemos, el que guardó Excel. */
    fun valor(h: Int, ref: String): String {
        val c = hoja(h)[ref] ?: return ""
        val f = c.formula ?: return c.valor
        return try { Formulas(this).evaluar(f, h, setOf("$h!$ref")) } catch (_: Formulas.NoSoportada) { c.valor.ifEmpty { "=$f" } } catch (_: ErrorHerramienta) { "#ERROR" }
    }

    /** Escribe texto, un número o una fórmula que empiece por «=». */
    fun poner(h: Int, ref0: String, t: String) {
        val ref = ref0.uppercase()
        val (fila, col) = pos(ref)
        val d = doc(h)
        hoja(h)
        val datos = d.documentElement.hijos("sheetData").first()
        val r = datos.hijos("row").let { fs ->
            fs.find { it.getAttribute("r") == "$fila" } ?: d.createElementNS(S, "row").also { n -> n.setAttribute("r", "$fila"); datos.insertBefore(n, fs.find { it.getAttribute("r").toInt() > fila }) }
        }
        val c = r.hijos("c").let { cs ->
            cs.find { it.getAttribute("r") == ref } ?: d.createElementNS(S, "c").also { n -> n.setAttribute("r", ref); r.insertBefore(n, cs.find { pos(it.getAttribute("r")).second > col }) }
        }
        while (c.firstChild != null) c.removeChild(c.firstChild)
        c.removeAttribute("t")
        fun hijo(n: String, x: String, p: Element = c) = p.appendChild(d.createElementNS(S, n).apply { textContent = x })
        val num = Formato.numero(t)?.takeIf { Regex("-?[\\d.,]+").matches(t) && !Regex("0\\d+").matches(t) }
        when {
            t.startsWith("=") -> { hijo("f", aIngles(t.drop(1))); hoja(h)[ref] = Celda("", aIngles(t.drop(1)), false) }
            num != null -> { hijo("v", num.toPlainString()); hoja(h)[ref] = Celda(num.toPlainString(), null, true) }
            t.isEmpty() -> hoja(h).remove(ref)
            else -> { c.setAttribute("t", "inlineStr"); c.appendChild(d.createElementNS(S, "is").also { hijo("t", t, it) }); hoja(h)[ref] = Celda(t, null, false) }
        }
        tocadas += h
    }

    fun guardar() {
        if (tocadas.isEmpty()) return
        tocadas.forEach { paq.poner(partes[it], doc(it)) }
        // Que Excel vuelva a calcular todo al abrirlo.
        val w = paq.xml("xl/workbook.xml")
        val calc = w.documentElement.hijos("calcPr").firstOrNull() ?: w.createElementNS(S, "calcPr").also { w.documentElement.insertBefore(it, w.documentElement.hijos("extLst").firstOrNull()) }
        calc.setAttribute("fullCalcOnLoad", "1")
        paq.poner("xl/workbook.xml", w)
        archivo.writeBytes(paq.bytes())
        tocadas.clear()
    }

    companion object {
        private const val S = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
        private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        fun abrir(f: File) = Excel(f, Paquete.abrir(f))

        /** «B3» es fila 3, columna 2. */
        fun pos(ref: String): Pair<Int, Int> = Regex("([A-Z]{1,3})([1-9]\\d{0,6})").matchEntire(ref)?.destructured?.let { (c, f) -> f.toInt() to c.fold(0) { s, x -> s * 26 + (x - 'A' + 1) } }
            ?: throw ErrorHerramienta("«$ref» no es una celda. Usa letras y número, como B3.")
        fun ref(fila: Int, col: Int): String { var c = col; var s = ""; while (c > 0) { s = 'A' + (c - 1) % 26 + s; c = (c - 1) / 26 }; return s + fila }
        private operator fun Char.plus(s: String) = this.toString() + s

        // Las fórmulas se guardan en inglés, como hace Excel por dentro.
        private val ES = mapOf("SUMA" to "SUM", "PROMEDIO" to "AVERAGE", "CONTAR" to "COUNT", "CONTARA" to "COUNTA", "SI" to "IF", "REDONDEAR" to "ROUND", "Y" to "AND", "O" to "OR", "NO" to "NOT")
        private fun aIngles(f: String): String = f.split('"').mapIndexed { i, p ->
            if (i % 2 == 1) p else Regex("[A-Za-zÁ-ú]+(?=\\()").replace(p) { ES[it.value.uppercase()] ?: it.value.uppercase() }.replace(';', ',')
        }.joinToString("\"")

        fun crear(f: File, filas: List<List<String>>, hoja: String = "Hoja1") {
            f.writeBytes(Paquete.nuevo(mapOf(
                "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/><Override PartName=\"/xl/worksheets/sheet1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/></Types>",
                "_rels/.rels" to REL("officeDocument", "xl/workbook.xml"), "xl/_rels/workbook.xml.rels" to REL("worksheet", "worksheets/sheet1.xml"),
                "xl/workbook.xml" to "<workbook xmlns=\"$S\" xmlns:r=\"$R\"><sheets><sheet name=\"${esc(hoja.take(31))}\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>",
                "xl/worksheets/sheet1.xml" to "<worksheet xmlns=\"$S\"><sheetData/></worksheet>",
            )).bytes())
            abrir(f).apply { filas.forEachIndexed { i, l -> l.forEachIndexed { j, t -> if (t.isNotEmpty()) poner(0, ref(i + 1, j + 1), t) } }; guardar() }
        }
    }
}

/** Calculadora de fórmulas: operaciones, comparaciones, texto, rangos, otras hojas y las funciones más usadas. */
internal class Formulas(private val x: Excel) {
    class NoSoportada : Exception() { override fun fillInStackTrace() = this }
    private class Rango(val v: List<Any>)

    fun evaluar(f: String, hoja: Int, visto: Set<String>): String = texto(Lector(f, hoja, visto).todo())
    private fun texto(v: Any): String = when (v) {
        is Double -> if (v == Math.rint(v) && Math.abs(v) < 1e15) v.toLong().toString() else java.math.BigDecimal(v).round(java.math.MathContext(12)).stripTrailingZeros().toPlainString()
        is Boolean -> if (v) "VERDADERO" else "FALSO"
        is Rango -> throw NoSoportada()
        else -> v.toString()
    }
    private fun num(v: Any): Double = when (v) { is Double -> v; is Boolean -> if (v) 1.0 else 0.0; "" -> 0.0; is Rango -> throw NoSoportada(); else -> v.toString().toDoubleOrNull() ?: throw ErrorHerramienta("No es un número.") }

    private inner class Lector(val s: String, val hoja: Int, val visto: Set<String>) {
        var i = 0
        fun esp() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun ve(t: String): Boolean { esp(); return s.startsWith(t, i) }
        fun come(t: String): Boolean = ve(t).also { if (it) i += t.length }
        fun todo(): Any = comparar().also { esp(); if (i != s.length) throw NoSoportada() }

        fun comparar(): Any {
            var a = unir()
            while (true) {
                val op = listOf("<>", "<=", ">=", "<", ">", "=").find(::come) ?: return a
                val b = unir()
                val c = if (a is String && a != "" || b is String && b != "") texto(a).lowercase().compareTo(texto(b).lowercase()) else num(a).compareTo(num(b))
                a = when (op) { "=" -> c == 0; "<>" -> c != 0; "<" -> c < 0; ">" -> c > 0; "<=" -> c <= 0; else -> c >= 0 }
            }
        }
        fun unir(): Any { var a = sumar(); while (come("&")) a = texto(a) + texto(sumar()); return a }
        fun sumar(): Any { var a = multiplicar(); while (true) a = if (come("+")) num(a) + num(multiplicar()) else if (come("-")) num(a) - num(multiplicar()) else return a }
        fun multiplicar(): Any {
            var a = elevar()
            while (true) a = if (come("*")) num(a) * num(elevar()) else if (come("/")) num(elevar()).let { b -> if (b == 0.0) throw ErrorHerramienta("División entre cero."); num(a) / b } else return a
        }
        fun elevar(): Any { var a = signo(); while (come("^")) a = Math.pow(num(a), num(signo())); return a }
        fun signo(): Any = if (come("-")) -num(signo()) else if (come("+")) signo() else atomo().let { var v = it; while (come("%")) v = num(v) / 100; v }

        fun atomo(): Any {
            esp()
            if (come("(")) return comparar().also { if (!come(")")) throw NoSoportada() }
            if (come("\"")) { val b = StringBuilder(); while (true) { val j = s.indexOf('"', i); if (j < 0) throw NoSoportada(); b.append(s, i, j); i = j + 1; if (i < s.length && s[i] == '"') { b.append('"'); i++ } else return b.toString() } }
            Regex("\\d+(\\.\\d+)?([eE][+-]?\\d+)?|\\.\\d+").matchAt(s, i)?.let { i = it.range.last + 1; return it.value.toDouble() }
            Regex("(?:(?:'([^']+)'|([\\p{L}\\d_]+))!)?\\$?([A-Z]{1,3})\\$?(\\d+)(?::\\$?([A-Z]{1,3})\\$?(\\d+))?(?![\\w(])").matchAt(s, i)?.let { m ->
                i = m.range.last + 1
                val nombre = m.groupValues[1] + m.groupValues[2]
                val h = if (nombre.isEmpty()) hoja else x.hojas.indexOf(nombre).also { if (it < 0) throw NoSoportada() }
                val (f1, c1) = Excel.pos(m.groupValues[3] + m.groupValues[4])
                if (m.groupValues[5].isEmpty()) return celda(h, Excel.ref(f1, c1))
                val (f2, c2) = Excel.pos(m.groupValues[5] + m.groupValues[6])
                // Un rango enorme casi siempre es una columna entera: se recorta a lo que hay escrito.
                val (fm, cm) = x.tamano(h)
                return Rango((f1..minOf(f2, fm)).flatMap { f -> (c1..minOf(c2, cm)).map { c -> celda(h, Excel.ref(f, c)) } })
            }
            Regex("[A-Z]+(?=\\()").matchAt(s, i)?.let { m ->
                i = m.range.last + 2
                val a = ArrayList<Any>()
                if (!come(")")) { do a += comparar() while (come(",")); if (!come(")")) throw NoSoportada() }
                return funcion(m.value, a)
            }
            if (come("TRUE")) return true
            if (come("FALSE")) return false
            throw NoSoportada()
        }

        fun celda(h: Int, ref: String): Any {
            val k = "$h!$ref"
            if (k in visto) throw ErrorHerramienta("La fórmula depende de sí misma.")
            if (visto.size > 200) throw NoSoportada()
            val c = x.celda(h, ref) ?: return ""
            if (c.formula != null) return Lector(c.formula, h, visto + k).todo()
            return if (c.numero) c.valor.toDoubleOrNull() ?: "" else c.valor
        }

        fun funcion(n: String, a: List<Any>): Any {
            fun planos() = a.flatMap { if (it is Rango) it.v else listOf(it) }
            fun nums() = planos().filterIsInstance<Double>()
            return when (n) {
                "SUM" -> nums().sum()
                "AVERAGE" -> nums().ifEmpty { throw ErrorHerramienta("No hay números.") }.average()
                "MIN" -> nums().minOrNull() ?: 0.0
                "MAX" -> nums().maxOrNull() ?: 0.0
                "COUNT" -> nums().size.toDouble()
                "COUNTA" -> planos().count { it != "" }.toDouble()
                "IF" -> if (a.getOrNull(0)?.let { it == true || it is Double && it != 0.0 } == true) a.getOrElse(1) { true } else a.getOrElse(2) { false }
                "ROUND" -> java.math.BigDecimal(num(a[0]).toString()).setScale(num(a.getOrElse(1) { 0.0 }).toInt(), java.math.RoundingMode.HALF_UP).toDouble()
                "ABS" -> Math.abs(num(a[0]))
                "AND" -> planos().all { num(it) != 0.0 }
                "OR" -> planos().any { num(it) != 0.0 }
                "NOT" -> num(a[0]) == 0.0
                else -> throw NoSoportada()
            }
        }
    }
}

/** PowerPoint. Lee y cambia los textos de cada diapositiva, y crea presentaciones sencillas. */
object PowerPoint {
    private const val A = "http://schemas.openxmlformats.org/drawingml/2006/main"
    private const val P = "http://schemas.openxmlformats.org/presentationml/2006/main"
    private const val R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

    private fun orden(p: Paquete): List<String> {
        val rels = p.xml("ppt/_rels/presentation.xml.rels").documentElement.todos("Relationship").associate { it.getAttribute("Id") to it.getAttribute("Target") }
        return p.xml("ppt/presentation.xml").documentElement.todos("sldId").map { e -> rels[e.getAttributeNS(R, "id")]!!.let { if (it.startsWith("/")) it.drop(1) else "ppt/$it" } }
    }
    private fun cajas(d: Document) = d.documentElement.todos("txBody")
    private fun texto(b: Element) = b.hijos("p").joinToString("\n") { p -> p.todos("t").joinToString("") { it.textContent } }

    /** Los textos de cada diapositiva, en el orden en que se ven. */
    fun leer(f: File): List<List<String>> = Paquete.abrir(f).let { p -> orden(p).map { cajas(p.xml(it)).map(::texto) } }

    fun editar(f: File, diapositiva: Int, caja: Int, t: String) {
        val p = Paquete.abrir(f)
        val parte = orden(p).getOrNull(diapositiva) ?: throw ErrorHerramienta("No existe esa diapositiva.")
        val d = p.xml(parte)
        val b = cajas(d).getOrNull(caja) ?: throw ErrorHerramienta("No existe ese texto.")
        val viejos = b.hijos("p")
        val modelo = viejos.first()
        t.lines().forEach { l ->
            val n = modelo.cloneNode(true) as Element
            val rs = n.hijos("r")
            rs.drop(1).forEach { n.removeChild(it) }
            val r = rs.firstOrNull() ?: d.createElementNS(A, "a:r").also { e -> e.appendChild(d.createElementNS(A, "a:t")); n.insertBefore(e, n.hijos("endParaRPr").firstOrNull()) }
            r.hijos("t").first().textContent = l
            b.insertBefore(n, modelo)
        }
        viejos.forEach { b.removeChild(it) }
        p.poner(parte, d)
        f.writeBytes(p.bytes())
    }

    /** Cada diapositiva es un título y un texto. */
    fun crear(f: File, diapositivas: List<Pair<String, String>>) {
        val ns = "xmlns:a=\"$A\" xmlns:r=\"$R\" xmlns:p=\"$P\""
        val grupo = "<p:nvGrpSpPr><p:cNvPr id=\"1\" name=\"\"/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr><p:grpSpPr/>"
        fun caja(id: Int, n: String, ph: String, t: String, y: Int, h: Int, tam: Int) = "<p:sp><p:nvSpPr><p:cNvPr id=\"$id\" name=\"$n\"/><p:cNvSpPr><a:spLocks noGrp=\"1\"/></p:cNvSpPr><p:nvPr><p:ph $ph/></p:nvPr></p:nvSpPr><p:spPr><a:xfrm><a:off x=\"838200\" y=\"$y\"/><a:ext cx=\"10515600\" cy=\"$h\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></p:spPr><p:txBody><a:bodyPr><a:normAutofit/></a:bodyPr><a:lstStyle/>" +
            t.lines().joinToString("") { "<a:p><a:r><a:rPr lang=\"es-ES\" sz=\"${tam * 100}\"/><a:t>${esc(it)}</a:t></a:r></a:p>" } + "</p:txBody></p:sp>"
        fun rels(vararg l: Pair<String, String>) = "<Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">" + l.mapIndexed { i, (t, d) -> "<Relationship Id=\"rId${i + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/$t\" Target=\"$d\"/>" }.joinToString("") + "</Relationships>"
        val colores = listOf("dk1" to "14211C", "lt1" to "FFFFFF", "dk2" to "1F4E5F", "lt2" to "EDF2F0", "accent1" to "1F4E5F", "accent2" to "F2B84B", "accent3" to "2F7D6B", "accent4" to "B8433F", "accent5" to "4A5FB0", "accent6" to "C2742A", "hlink" to "1F4E5F", "folHlink" to "6B4C93")
        val relleno = "<a:solidFill><a:schemeClr val=\"phClr\"/></a:solidFill>"
        val tipo = "application/vnd.openxmlformats-officedocument.presentationml."
        val m = linkedMapOf(
            "[Content_Types].xml" to "<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\"><Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/><Default Extension=\"xml\" ContentType=\"application/xml\"/><Override PartName=\"/ppt/presentation.xml\" ContentType=\"${tipo}presentation.main+xml\"/><Override PartName=\"/ppt/slideMasters/slideMaster1.xml\" ContentType=\"${tipo}slideMaster+xml\"/><Override PartName=\"/ppt/slideLayouts/slideLayout1.xml\" ContentType=\"${tipo}slideLayout+xml\"/><Override PartName=\"/ppt/theme/theme1.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.theme+xml\"/>" + diapositivas.indices.joinToString("") { "<Override PartName=\"/ppt/slides/slide${it + 1}.xml\" ContentType=\"${tipo}slide+xml\"/>" } + "</Types>",
            "_rels/.rels" to REL("officeDocument", "ppt/presentation.xml"),
            "ppt/presentation.xml" to "<p:presentation $ns><p:sldMasterIdLst><p:sldMasterId id=\"2147483648\" r:id=\"rId1\"/></p:sldMasterIdLst><p:sldIdLst>" + diapositivas.indices.joinToString("") { "<p:sldId id=\"${256 + it}\" r:id=\"rId${it + 3}\"/>" } + "</p:sldIdLst><p:sldSz cx=\"12192000\" cy=\"6858000\"/><p:notesSz cx=\"6858000\" cy=\"9144000\"/></p:presentation>",
            "ppt/_rels/presentation.xml.rels" to rels("slideMaster" to "slideMasters/slideMaster1.xml", "theme" to "theme/theme1.xml", *diapositivas.indices.map { "slide" to "slides/slide${it + 1}.xml" }.toTypedArray()),
            "ppt/slideMasters/slideMaster1.xml" to "<p:sldMaster $ns><p:cSld><p:bg><p:bgRef idx=\"1001\"><a:schemeClr val=\"bg1\"/></p:bgRef></p:bg><p:spTree>$grupo${caja(2, "Título", "type=\"title\"", "Título", 365125, 1325563, 40)}${caja(3, "Texto", "type=\"body\" idx=\"1\"", "Texto", 1825625, 4351338, 24)}</p:spTree></p:cSld><p:clrMap bg1=\"lt1\" tx1=\"dk1\" bg2=\"lt2\" tx2=\"dk2\" accent1=\"accent1\" accent2=\"accent2\" accent3=\"accent3\" accent4=\"accent4\" accent5=\"accent5\" accent6=\"accent6\" hlink=\"hlink\" folHlink=\"folHlink\"/><p:sldLayoutIdLst><p:sldLayoutId id=\"2147483649\" r:id=\"rId1\"/></p:sldLayoutIdLst></p:sldMaster>",
            "ppt/slideMasters/_rels/slideMaster1.xml.rels" to rels("slideLayout" to "../slideLayouts/slideLayout1.xml", "theme" to "../theme/theme1.xml"),
            "ppt/slideLayouts/slideLayout1.xml" to "<p:sldLayout $ns type=\"obj\"><p:cSld name=\"Título y texto\"><p:spTree>$grupo${caja(2, "Título", "type=\"title\"", "Título", 365125, 1325563, 40)}${caja(3, "Texto", "idx=\"1\"", "Texto", 1825625, 4351338, 24)}</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sldLayout>",
            "ppt/slideLayouts/_rels/slideLayout1.xml.rels" to rels("slideMaster" to "../slideMasters/slideMaster1.xml"),
            "ppt/theme/theme1.xml" to "<a:theme xmlns:a=\"$A\" name=\"Suite\"><a:themeElements><a:clrScheme name=\"Suite\">" + colores.joinToString("") { (k, v) -> "<a:$k><a:srgbClr val=\"$v\"/></a:$k>" } + "</a:clrScheme><a:fontScheme name=\"Suite\"><a:majorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:majorFont><a:minorFont><a:latin typeface=\"Calibri\"/><a:ea typeface=\"\"/><a:cs typeface=\"\"/></a:minorFont></a:fontScheme><a:fmtScheme name=\"Suite\"><a:fillStyleLst>${relleno.repeat(3)}</a:fillStyleLst><a:lnStyleLst>${"<a:ln w=\"9525\">$relleno</a:ln>".repeat(3)}</a:lnStyleLst><a:effectStyleLst>${"<a:effectStyle><a:effectLst/></a:effectStyle>".repeat(3)}</a:effectStyleLst><a:bgFillStyleLst>${relleno.repeat(3)}</a:bgFillStyleLst></a:fmtScheme></a:themeElements></a:theme>",
        )
        diapositivas.forEachIndexed { i, (t, x) ->
            m["ppt/slides/slide${i + 1}.xml"] = "<p:sld $ns><p:cSld><p:spTree>$grupo${caja(2, "Título", "type=\"title\"", t, 365125, 1325563, 40)}${caja(3, "Texto", "idx=\"1\"", x, 1825625, 4351338, 24)}</p:spTree></p:cSld><p:clrMapOvr><a:masterClrMapping/></p:clrMapOvr></p:sld>"
            m["ppt/slides/_rels/slide${i + 1}.xml.rels"] = rels("slideLayout" to "../slideLayouts/slideLayout1.xml")
        }
        f.writeBytes(Paquete.nuevo(m).bytes())
    }
}
