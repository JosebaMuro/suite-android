package app.suite.core

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/** Escribe PDF A4 con texto, tablas y líneas. Usa Helvetica, que todos los lectores traen, así que pesa muy poco. */
class Pdf(private val titulo: String) {
    private val paginas = ArrayList<StringBuilder>()
    private var y = 0f
    private val p get() = paginas.last()
    var pie: String = ""

    init { nueva() }

    private fun nueva() { paginas += StringBuilder(); y = ALTO - MARGEN }
    private fun hueco(h: Float) { if (y - h < MARGEN + 20) nueva() }

    private fun escribir(x: Float, yy: Float, t: String, tam: Float, negrita: Boolean = false) {
        p.append("BT /F${if (negrita) 2 else 1} ${n(tam)} Tf ${n(x)} ${n(yy)} Td (").append(escapar(t)).append(") Tj ET\n")
    }

    fun texto(t: String, tam: Float = 10f, negrita: Boolean = false, despues: Float = 4f, x: Float = MARGEN) {
        for (l in t.lines().flatMap { partir(it, ANCHO - MARGEN - x, tam, negrita) }) {
            hueco(tam * 1.35f)
            y -= tam * 1.35f
            escribir(x, y, l, tam, negrita)
        }
        y -= despues
    }

    fun titulo(t: String) = texto(t, 18f, true, 8f)
    fun apartado(t: String) { y -= 6f; hueco(40f); texto(t, 12f, true, 4f) }

    /** Columnas con su ancho relativo. Las que empiezan por «>» van a la derecha. */
    fun tabla(cabecera: List<String>, anchos: List<Float>, filas: List<List<String>>, total: List<String>? = null) {
        val util = ANCHO - 2 * MARGEN
        val w = anchos.map { it / anchos.sum() * util }
        fun fila(f: List<String>, negrita: Boolean) {
            val celdas = f.mapIndexed { i, t -> partir(t, w[i] - 6, 9f, negrita) }
            val h = celdas.maxOf { it.size } * 12f + 4
            hueco(h)
            var x = MARGEN
            celdas.forEachIndexed { i, ls ->
                ls.forEachIndexed { j, l ->
                    val xx = if (cabecera[i].startsWith(">")) x + w[i] - 3 - ancho(l, 9f, negrita) else x + 3
                    escribir(xx, y - 11 - j * 12, l, 9f, negrita)
                }
                x += w[i]
            }
            y -= h
            p.append("0.8 G 0.5 w ${n(MARGEN)} ${n(y)} m ${n(ANCHO - MARGEN)} ${n(y)} l S 0 G\n")
        }
        fila(cabecera.map { it.removePrefix(">") }, true)
        filas.forEach { fila(it, false) }
        total?.let { fila(it, true) }
        y -= 8
    }

    fun bytes(): ByteArray {
        val o = ByteArrayOutputStream()
        val pos = ArrayList<Int>()
        fun w(t: String) = o.write(t.toByteArray(Charsets.ISO_8859_1))
        fun obj(cuerpo: () -> Unit) { pos += o.size(); w("${pos.size} 0 obj\n"); cuerpo(); w("\nendobj\n") }
        w("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n")
        obj { w("<</Type/Catalog/Pages 2 0 R>>") }
        obj { w("<</Type/Pages/Count ${paginas.size}/Kids[${paginas.indices.joinToString(" ") { "${6 + it * 2} 0 R" }}]>>") }
        obj { w("<</Type/Font/Subtype/Type1/BaseFont/Helvetica/Encoding/WinAnsiEncoding>>") }
        obj { w("<</Type/Font/Subtype/Type1/BaseFont/Helvetica-Bold/Encoding/WinAnsiEncoding>>") }
        obj { w("<</Title(${escapar(titulo)})/Producer(Suite)>>") }
        paginas.forEachIndexed { i, c ->
            val s = StringBuilder(c)
            val t = listOf(pie, "Página ${i + 1} de ${paginas.size}").filter(String::isNotEmpty).joinToString("   ")
            s.append("BT /F1 8 Tf ${n(MARGEN)} 28 Td (").append(escapar(t)).append(") Tj ET\n")
            obj { w("<</Type/Page/Parent 2 0 R/MediaBox[0 0 ${n(ANCHO)} ${n(ALTO)}]/Resources<</Font<</F1 3 0 R/F2 4 0 R>>>>/Contents ${7 + i * 2} 0 R>>") }
            val z = ByteArrayOutputStream().also { b -> DeflaterOutputStream(b, Deflater(9)).use { it.write(s.toString().toByteArray(Charsets.ISO_8859_1)) } }.toByteArray()
            obj { w("<</Length ${z.size}/Filter/FlateDecode>>stream\n"); o.write(z); w("\nendstream") }
        }
        val xref = o.size()
        w("xref\n0 ${pos.size + 1}\n0000000000 65535 f \n")
        pos.forEach { w("%010d 00000 n \n".format(it)) }
        w("trailer<</Size ${pos.size + 1}/Root 1 0 R/Info 5 0 R>>\nstartxref\n$xref\n%%EOF\n")
        return o.toByteArray()
    }

    companion object {
        private const val ANCHO = 595f
        private const val ALTO = 842f
        private const val MARGEN = 50f
        private val CP = charset("windows-1252")
        // Anchos de Helvetica del 32 al 126, en milésimas.
        private val W = intArrayOf(278, 278, 355, 556, 556, 889, 667, 191, 333, 333, 389, 584, 278, 333, 278, 278, 556, 556, 556, 556, 556, 556, 556, 556, 556, 556, 278, 278, 584, 584, 584, 556, 1015,
            667, 667, 722, 722, 667, 611, 778, 722, 278, 500, 667, 556, 833, 722, 778, 667, 778, 722, 667, 611, 722, 667, 944, 667, 667, 611, 278, 278, 278, 469, 556, 333,
            556, 556, 500, 556, 556, 278, 556, 556, 222, 222, 500, 222, 833, 556, 556, 556, 556, 333, 500, 278, 556, 500, 722, 500, 500, 500, 334, 260, 334, 584)

        private fun n(f: Float) = "%.2f".format(java.util.Locale.ROOT, f)

        fun ancho(t: String, tam: Float, negrita: Boolean): Float {
            val base = java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD)
            return base.sumOf { c -> when { c.code in 32..126 -> W[c.code - 32]; Character.getType(c) == Character.NON_SPACING_MARK.toInt() -> 0; else -> 556 } } * tam / 1000 * if (negrita) 1.07f else 1f
        }

        private fun partir(t: String, w: Float, tam: Float, negrita: Boolean): List<String> {
            if (ancho(t, tam, negrita) <= w) return listOf(t)
            val r = ArrayList<String>()
            var l = ""
            for (p0 in t.split(' ')) {
                var p = p0
                if (l.isNotEmpty() && ancho("$l $p", tam, negrita) > w) { r += l; l = "" }
                while (ancho(p, tam, negrita) > w && p.length > 1) {
                    var k = p.length - 1
                    while (k > 1 && ancho(p.take(k), tam, negrita) > w) k--
                    r += p.take(k); p = p.drop(k)
                }
                l = if (l.isEmpty()) p else "$l $p"
            }
            return r + l
        }

        private fun escapar(t: String): String {
            val b = t.replace('\t', ' ').toByteArray(CP)
            return buildString { for (x in b) { val c = (x.toInt() and 0xFF).toChar(); if (c in "()\\") append('\\'); if (c.code >= 32) append(c) } }
        }

        private fun datosDe(d: JSONObject) = listOf(d.texto("nombre"), d.texto("nif"), d.texto("direccion"), "${d.texto("cp")} ${d.texto("localidad")}".trim(), d.texto("provincia")).filter(String::isNotEmpty).joinToString("\n")

        fun venta(v: JSONObject, empresa: JSONObject, cliente: JSONObject): ByteArray = Pdf("${v.texto("tipo")} ${v.texto("numero")}").apply {
            pie = empresa.texto("nombre")
            titulo("${if (v.has("rectifica")) "Factura rectificativa" else v.texto("tipo")} ${v.optString("numero", "(borrador)")}")
            if (v.texto("tipo") == "Factura") texto("SIN VALIDEZ FISCAL. Documento interno: emite la factura con un programa adaptado a TicketBAI o VERI*FACTU.", 9f, true)
            texto("Fecha: ${Formato.dia(v.texto("fecha"))}" + if (v.has("vence")) "    ${if (v.texto("tipo") == "Presupuesto") "Válido hasta" else "Vencimiento"}: ${Formato.dia(v.texto("vence"))}" else "", despues = 10f)
            apartado("De"); texto(datosDe(empresa).ifEmpty { "Completa los datos de tu empresa en Ajustes" })
            apartado("Para"); texto(datosDe(cliente), despues = 10f)
            val t = Gestion.totales(v)
            tabla(listOf("Concepto", ">Cantidad", ">Precio", ">Dto. %", ">IVA %", ">Importe"), listOf(44f, 12f, 14f, 10f, 9f, 15f), v.getJSONArray("lineas").objetos().map { l ->
                listOf(l.texto("concepto"), l.texto("cantidad").replace('.', ','), Formato.euros(l.dec("precio")), l.texto("descuento").replace('.', ','), l.texto("iva").replace('.', ','), Formato.euros(Gestion.importe(l)))
            })
            tabla(listOf("", ">"), listOf(80f, 20f), listOf(listOf("Base imponible", Formato.euros(t.base))) + t.ivas.map { listOf("IVA ${it.tipo.toPlainString()} % sobre ${Formato.euros(it.base)}", Formato.euros(it.cuota)) } +
                (if (t.irpf.signum() != 0) listOf(listOf("Retención IRPF ${v.texto("irpf")} %", Formato.euros(t.irpf.negate()))) else emptyList()), listOf("Total", Formato.euros(t.total)))
            if (v.texto("tipo") == "Factura" && empresa.texto("iban").isNotEmpty()) texto("Pago por transferencia: ${empresa.texto("iban")}")
            if (v.texto("nota").isNotEmpty()) texto(v.texto("nota"))
        }.bytes()

        fun nomina(n: Laboral.Nomina, empresa: JSONObject): ByteArray = Pdf("Nómina ${n.periodo}").apply {
            pie = "Cálculo orientativo. Revísalo con tu asesoría antes de pagar."
            titulo("Recibo de salarios, ${n.periodo}")
            apartado("Empresa"); texto(datosDe(empresa).ifEmpty { "Completa los datos de tu empresa en Ajustes" })
            apartado("Trabajador"); texto(listOf(Tablas.empleados.titulo(n.empleado), n.empleado.texto("nif"), "Seguridad Social: ${n.empleado.texto("naf")}", n.empleado.texto("puesto"), "Antigüedad: ${Formato.dia(n.empleado.texto("alta"))}").filter(String::isNotEmpty).joinToString("\n"), despues = 8f)
            apartado("Devengos"); tabla(listOf("Concepto", ">Importe"), listOf(80f, 20f), n.devengos.map { listOf(it.first, Formato.euros(it.second)) }, listOf("Total devengado", Formato.euros(n.devengado)))
            fun partes(l: List<Laboral.Parte>) = l.map { listOf(it.concepto, if (it.tipo.signum() == 0) "" else "${it.tipo.toPlainString().replace('.', ',')} %", Formato.euros(it.base), Formato.euros(it.cuota)) }
            val cab = listOf("Concepto", ">Tipo", ">Base", ">Importe"); val an = listOf(46f, 14f, 20f, 20f)
            apartado("Deducciones"); tabla(cab, an, partes(n.trabajador) + listOf(listOf("Retención IRPF", "${n.empleado.texto("irpf").replace('.', ',')} %", Formato.euros(n.baseIrpf), Formato.euros(n.irpf))), listOf("Total a deducir", "", "", Formato.euros(n.cuotas + n.irpf)))
            texto("Líquido a percibir: ${Formato.euros(n.liquido)}", 13f, true, 10f)
            apartado("Aportación de la empresa"); tabla(cab, an, partes(n.empresa), listOf("Total", "", "", Formato.euros(n.cuotasEmpresa)))
            texto("Coste total para la empresa: ${Formato.euros(n.coste)}")
            n.avisos.forEach { texto(it, 9f) }
        }.bytes()

        fun fiscal(b: Fiscal.Borrador, empresa: JSONObject): ByteArray = Pdf("Borrador ${b.modelo}").apply {
            pie = "Borrador interno. No es la autoliquidación oficial."
            titulo("Borrador del modelo ${b.modelo}")
            texto("${b.titulo}, ${b.periodo}\n${empresa.texto("nombre")} ${empresa.texto("nif")}".trim(), 11f, despues = 10f)
            tabla(listOf("Concepto", ">Base", ">Cuota"), listOf(60f, 20f, 20f), b.filas.map { listOf(it.concepto, Formato.euros(it.base), if (it.cuota.signum() == 0) "" else Formato.euros(it.cuota)) }, listOf("Resultado", "", Formato.euros(b.resultado)))
            texto(b.nota)
        }.bytes()

        fun documento(nombre: String, bloques: List<Bloque>): ByteArray = Pdf(nombre).apply {
            bloques.forEach { b -> when { b.estilo.startsWith("T") -> texto(b.texto, if (b.estilo == "T1") 18f else 14f, true, 6f); b.estilo == "L" -> texto("•  ${b.texto}", 11f, despues = 3f, x = MARGEN + 12); else -> texto(b.texto, 11f, despues = 8f) } }
        }.bytes()
    }
}
