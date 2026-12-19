package app.suite.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Convierte «2 rejas y un montaje de 80 euros» en líneas de factura, con reglas fijas. Así las cantidades y
 * los precios salen de lo que ha dicho la persona, y no de lo que se imagine un modelo pequeño.
 */
object Encargo {
    private val NUMEROS = listOf("cero", "un", "dos", "tres", "cuatro", "cinco", "seis", "siete", "ocho", "nueve", "diez", "once", "doce", "trece", "catorce", "quince", "dieciséis", "diecisiete", "dieciocho", "diecinueve", "veinte")
        .withIndex().associate { (i, n) -> Formato.llano(n) to i } + mapOf("una" to 1, "uno" to 1, "treinta" to 30, "cuarenta" to 40, "cincuenta" to 50, "cien" to 100)
    private const val CIFRA = "\\d[\\d.,]*"
    private val CANTIDAD = Regex("^($CIFRA|${NUMEROS.keys.joinToString("|")})\\s+(?:(?:uds?\\.?|unidades|x)\\s+(?:de\\s+)?)?(.+)$", RegexOption.IGNORE_CASE)
    private val PRECIO = Regex("[\\s,]+(?:(a|de|por|son|cuestan?|valen?)\\s+)?($CIFRA)\\s*(?:€|euros?\\b|eur\\b)\\s*(.*)$", RegexOption.IGNORE_CASE)
    private val CORREO = Regex("(?:\\s*,\\s*|\\s+)(?:y\\s+|e\\s+)?(?:luego\\s+|después\\s+)?(?:m[aá]nda|env[ií]a|rem[ií]te|mandar|enviar)\\S*(?:\\s.*)?$", RegexOption.IGNORE_CASE)
    private val COSTURA = Regex("\\s*(?:[;\\n+]|,(?!\\d)|\\s(?:y|e|más)\\s)\\s*(?!iva\\b)", RegexOption.IGNORE_CASE)

    private fun numero(t: String): Dec? = NUMEROS[Formato.llano(t)]?.let { Dec(it) }
        // «1.250 euros» son mil doscientos cincuenta.
        ?: if (Regex("\\d{1,3}(\\.\\d{3})+").matches(t)) t.replace(".", "").toBigDecimal() else Formato.numero(t.trimEnd('.', ','))

    /** [conoce] dice si algo está en el inventario: sirve para saber si «puerta y marco» es una cosa o dos. */
    fun lineas(texto: String, cliente: String = "", conoce: (String) -> Boolean = { false }): JSONArray {
        var t = texto.trim().trimEnd('.')
        // Por si llega la frase entera: «factura a Ana Ruiz de 2 rejas y mándasela».
        val entera = Regex("^.*?\\b(?:factura|presupuesto|albarán|albaran)\\b\\s*", RegexOption.IGNORE_CASE)
        val frase = entera.containsMatchIn(t)
        t = t.replace(entera, "")
        t = CORREO.replace(" $t", "").trim()
        if (cliente.isNotBlank()) t = t.replace(Regex("\\b(?:a|para)\\s+" + Regex.escape(cliente.trim()) + "\\b", RegexOption.IGNORE_CASE), " ").trim()
        // «a Ana de dos rejas», «a Ana Ruiz 3 rejas»: el nombre llega hasta la preposición o la cantidad.
        if (frase) t = t.replace(Regex("^(?:a|para)\\s+.+?\\s+(?=(?:de|por|con)\\s|\\d|(?:${NUMEROS.keys.joinToString("|")}|una|uno)\\s)", RegexOption.IGNORE_CASE), "")
        t = t.replace(Regex("^(?:de|por|con|del|para)\\s+", RegexOption.IGNORE_CASE), "").trim()
        val trozos = ArrayList<String>()
        for (p in COSTURA.split(t).map(String::trim).filter(String::isNotEmpty)) {
            val previo = trozos.lastOrNull()
            // Es otra línea si empieza por una cantidad, o si la anterior ya estaba completa.
            if (previo == null || CANTIDAD.matches(p) || PRECIO.containsMatchIn(" $previo") || conoce(concepto(previo))) trozos += p else trozos[trozos.size - 1] = "$previo y $p"
        }
        if (trozos.isEmpty()) throw ErrorHerramienta("Falta decir qué se factura.")
        return JSONArray(trozos.map(::linea))
    }

    private const val DOC = "(?:factura|presupuesto|albar[aá]n)"
    private val ANTES = Regex("\\b(?:a|para)\\s+(.+?)\\s+(?:una?|el|la|otra)\\s+$DOC\\b", RegexOption.IGNORE_CASE)
    private val DESPUES by lazy { Regex("\\b$DOC\\s+(?:a|para)\\s+(.+?)\\s+(?=(?:de|por|con)\\s|\\d|(?:${NUMEROS.keys.joinToString("|")}|una|uno)\\s)", RegexOption.IGNORE_CASE) }

    /** Para quién es, si la frase lo dice: «hazle una factura a Ana Ruiz de…», «manda a Ana una factura por…». */
    fun cliente(texto: String): String? = (ANTES.find(texto) ?: DESPUES.find(texto))?.groupValues?.get(1)?.trim()?.takeIf { it.length in 2..60 }

    /** Si un concepto empieza por una cantidad, «dos rejas», la separa. */
    fun cantidad(t: String): Pair<String, String>? = CANTIDAD.find(t.trim())?.let { m -> numero(m.groupValues[1])?.let { it.toPlainString() to m.groupValues[2] } }

    private fun concepto(p: String) = (CANTIDAD.find(p)?.groupValues?.get(2) ?: p).let { PRECIO.replace(" $it", "") }.trim()

    private fun linea(p: String): JSONObject {
        val m = CANTIDAD.find(p)
        val n = m?.let { numero(it.groupValues[1]) } ?: Dec.ONE
        val resto = " " + (m?.groupValues?.get(2) ?: p)
        val pr = PRECIO.find(resto)
        val l = JSONObject().put("concepto", concepto(p).replace(Regex("^(?:el|la|los|las)\\s+", RegexOption.IGNORE_CASE), "").replaceFirstChar(Char::uppercase)).put("cantidad", n.toPlainString())
        if (pr != null) {
            var x = numero(pr.groupValues[2]) ?: throw ErrorHerramienta("«${pr.groupValues[2]}» no es un precio.")
            val cola = Formato.llano(pr.groupValues[3])
            if (Regex("iva (incluido|inc)|con (el )?iva").containsMatchIn(cola)) x = x.divide(Dec("1.21"), 4, java.math.RoundingMode.HALF_UP)
            // «2 rejas por 500 euros» son 500 en total; «2 rejas a 500 euros», 500 cada una.
            if (pr.groupValues[1].equals("por", true) && n > Dec.ONE && !Regex("cada|unidad").containsMatchIn(cola)) x = x.divide(n, 4, java.math.RoundingMode.HALF_UP)
            l.put("precio", x.stripTrailingZeros().toPlainString())
        }
        return l
    }
}
