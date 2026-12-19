package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.security.MessageDigest
import java.time.LocalDate

typealias Dec = BigDecimal

internal fun JSONObject.dec(k: String): Dec = texto(k).toBigDecimalOrNull() ?: Dec.ZERO
internal fun Dec.r2(): Dec = setScale(2, RoundingMode.HALF_UP)
internal fun Dec.pct(p: Dec): Dec = (this * p).divide(CIEN, 10, RoundingMode.HALF_UP)
private val CIEN = Dec(100)

/** Ventas, existencias y precios. */
class Gestion(private val a: Datos) {

    class Cuota(val tipo: Dec, val base: Dec, val cuota: Dec)
    class Totales(val ivas: List<Cuota>, val base: Dec, val iva: Dec, val irpf: Dec) { val total: Dec get() = base + iva - irpf }

    private fun venta(id: String) = a.leer("ventas", id) ?: throw ErrorHerramienta("No existe ese documento.")

    /** Guarda un borrador. Los documentos emitidos no se pueden cambiar. */
    fun guardarBorrador(f: JSONObject): String {
        val id = f.texto("id")
        if (id.isNotEmpty() && venta(id).optString("estado", "borrador") != "borrador") throw ErrorHerramienta("Ya está emitido y no se puede cambiar.")
        a.leer("clientes", f.texto("cliente")) ?: throw ErrorHerramienta("No existe ese cliente.")
        return a.guardar("ventas", f.put("estado", "borrador"))
    }

    private fun serie(v: JSONObject) = (if (v.has("rectifica")) "R" else v.texto("tipo").take(1)) + "-" + v.texto("fecha").take(4)

    /** El número que tomaría un borrador si se emitiera ahora. */
    fun proximo(v: JSONObject): String = serie(v).let { s -> "$s-%04d".format(a.recorrer("ventas") { l -> l.filter { it.texto("serie") == s }.maxOfOrNull { it.getInt("orden") } ?: 0 } + 1) }

    /** Le da número, lo bloquea y, si es un albarán o una factura directa, descuenta las existencias. */
    fun emitir(id: String): JSONObject = a.transaccion {
        val v = venta(id)
        if (v.optString("estado", "borrador") != "borrador") throw ErrorHerramienta("Ya está emitido.")
        val tipo = v.texto("tipo")
        val serie = serie(v)
        // Se recorre sin copiar: con miles de facturas, copiarlas todas para mirar la última se nota.
        val (ultimaFecha, ultimo) = a.recorrer("ventas") { l ->
            var f: String? = null; var u: JSONObject? = null
            for (x in l) if (x.texto("serie") == serie) { if (f == null || x.texto("fecha") > f) f = x.texto("fecha"); if (u == null || x.getInt("orden") > u.getInt("orden")) u = x }
            f to u?.let { it.getInt("orden") to it.texto("huella") }
        }
        if (tipo == "Factura" && ultimaFecha != null && v.texto("fecha") < ultimaFecha) throw ErrorHerramienta("La fecha no puede ser anterior a la de la última factura (${Formato.dia(ultimaFecha)}).")
        val n = (ultimo?.first ?: 0) + 1
        v.put("serie", serie).put("orden", n).put("numero", "$serie-%04d".format(n)).put("estado", "emitido")
        // Cada documento guarda la huella del anterior de su serie: si alguien cambia uno, se nota.
        v.put("huella_anterior", ultimo?.second ?: "")
        v.put("huella", huella(v))
        if (tipo == "Albarán" || tipo == "Factura" && a.leer("ventas", v.texto("origen"))?.texto("tipo") != "Albarán") {
            for (l in v.getJSONArray("lineas").objetos()) if (l.texto("articulo").isNotEmpty())
                a.entregar("movimientos", movimiento(l.texto("articulo"), l.dec("cantidad").negate(), v.texto("fecha"), "$tipo ${v.texto("numero")}"))
        }
        a.guardar("ventas", v)
        v
    }

    private fun huella(v: JSONObject): String {
        val t = totales(v)
        val s = listOf(v.texto("numero"), v.texto("fecha"), v.texto("cliente"), t.base.r2(), t.iva, t.irpf, v.getJSONArray("lineas").objetos().joinToString(";") { l ->
            listOf("concepto", "cantidad", "precio", "descuento", "iva").joinToString(",") { l.texto(it) }
        }, v.texto("huella_anterior")).joinToString("|")
        return MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /** Los documentos emitidos cuyo contenido no coincide con su huella. */
    fun alterados(): List<String> = a.recorrer("ventas") { l -> l.filter { it.has("huella") }.toList() }.groupBy { it.texto("serie") }.values.flatMap { serie ->
        var previa = ""
        serie.sortedBy { it.getInt("orden") }.filter { v -> (v.texto("huella_anterior") != previa || huella(v) != v.texto("huella")).also { previa = v.texto("huella") } }
    }.map { it.texto("numero") }

    /** Pasa un presupuesto a albarán o factura, o un albarán a factura, como borrador nuevo. */
    fun convertir(id: String, tipo: String, hoy: LocalDate = LocalDate.now()): String {
        val v = venta(id)
        val orden = listOf("Presupuesto", "Albarán", "Factura")
        if (tipo !in orden || orden.indexOf(tipo) <= orden.indexOf(v.texto("tipo"))) throw ErrorHerramienta("No se puede pasar de ${v.texto("tipo")} a $tipo.")
        if (v.texto("tipo") == "Albarán" && v.texto("estado") != "emitido") throw ErrorHerramienta("Emite antes el albarán.")
        if (a.recorrer("ventas") { s -> s.any { it.texto("origen") == id && it.texto("tipo") == tipo } }) throw ErrorHerramienta("Ya se ha pasado a $tipo.")
        return guardarBorrador(JSONObject().put("tipo", tipo).put("cliente", v.texto("cliente")).put("fecha", hoy.toString())
            .put("lineas", v.getJSONArray("lineas")).put("irpf", v.opt("irpf")).put("nota", v.opt("nota")).put("origen", id))
    }

    /** Prepara una factura rectificativa que anula entera la original. */
    fun rectificar(id: String, hoy: LocalDate = LocalDate.now()): String {
        val v = venta(id)
        if (v.texto("tipo") != "Factura" || v.texto("estado") == "borrador" || v.has("rectifica")) throw ErrorHerramienta("Solo se rectifican facturas emitidas.")
        if (a.recorrer("ventas") { s -> s.any { it.texto("rectifica") == id } }) throw ErrorHerramienta("Ya tiene una rectificativa.")
        val lineas = JSONArray(v.getJSONArray("lineas").objetos().map { Almacen.copia(it).put("cantidad", it.dec("cantidad").negate().toPlainString()) })
        return guardarBorrador(JSONObject().put("tipo", "Factura").put("cliente", v.texto("cliente")).put("fecha", hoy.toString())
            .put("lineas", lineas).put("irpf", v.opt("irpf")).put("rectifica", id).put("nota", "Rectifica la factura ${v.texto("numero")}"))
    }

    fun cobrado(v: JSONObject): Dec = v.optJSONArray("cobros")?.objetos().orEmpty().fold(Dec.ZERO) { s, c -> s + c.dec("importe") }
    fun pendiente(v: JSONObject): Dec = if (v.texto("tipo") == "Factura" && v.texto("estado") in setOf("emitido", "cobrado")) totales(v).total - cobrado(v) else Dec.ZERO

    fun cobrar(id: String, importe: Dec?, fecha: String): JSONObject = a.transaccion {
        val v = venta(id)
        val falta = pendiente(v)
        if (falta.signum() == 0) throw ErrorHerramienta("No tiene nada pendiente de cobro.")
        val x = (importe ?: falta).r2()
        if (x.signum() != falta.signum() || x.abs() > falta.abs()) throw ErrorHerramienta("El importe no puede pasar de lo pendiente: ${Formato.euros(falta)}.")
        v.put("cobros", (v.optJSONArray("cobros") ?: JSONArray()).put(JSONObject().put("fecha", fecha).put("importe", x.toPlainString())))
        if (pendiente(v).signum() == 0) v.put("estado", "cobrado")
        a.guardar("ventas", v)
        v
    }

    fun mover(articulo: String, cantidad: Dec, fecha: String, motivo: String): String {
        a.leer("articulos", articulo) ?: throw ErrorHerramienta("No existe ese artículo.")
        if (cantidad.signum() == 0) throw ErrorHerramienta("La cantidad no puede ser cero.")
        return a.guardar("movimientos", movimiento(articulo, cantidad, fecha, motivo))
    }

    private fun movimiento(articulo: String, cantidad: Dec, fecha: String, motivo: String) =
        JSONObject().put("articulo", articulo).put("cantidad", cantidad.stripTrailingZeros().toPlainString()).put("fecha", fecha).put("motivo", motivo)

    /** Existencias de todos los artículos en una sola pasada. */
    fun existencias(): Map<String, Dec> = synchronized(this) {
        val m = a.marca("movimientos")
        if (m !== marcaEx) { ex = a.recorrer("movimientos") { s -> HashMap<String, Dec>().also { r -> s.forEach { x -> r.merge(x.texto("articulo"), x.dec("cantidad"), Dec::add) } } }; marcaEx = m }
        ex
    }
    private var marcaEx: Any? = null
    private var ex: Map<String, Dec> = emptyMap()

    /** Cuántas facturas quedan por cobrar y cuánto suman. */
    fun sinCobrar(): Pair<Int, Dec> = synchronized(this) {
        val m = a.marca("ventas")
        if (m !== marcaCobro) { cobro = a.recorrer("ventas") { l -> var n = 0; var t = Dec.ZERO; for (v in l) pendiente(v).let { if (it.signum() != 0) { n++; t += it } }; n to t }; marcaCobro = m }
        cobro
    }
    private var marcaCobro: Any? = null
    private var cobro: Pair<Int, Dec> = 0 to Dec.ZERO
    fun pendientes(): List<JSONObject> = a.recorrer("ventas") { l -> l.filter { pendiente(it).signum() != 0 }.map(Almacen::copia).toList() }

    fun bajoMinimos(): List<JSONObject> {
        val e = existencias()
        return a.recorrer("articulos") { l -> l.filter { it.has("minimo") && (e[it.texto("id")] ?: Dec.ZERO) < it.dec("minimo") }.map(Almacen::copia).toList() }
    }

    fun valoracion(): Dec = existencias().let { e -> a.recorrer("articulos") { s -> s.fold(Dec.ZERO) { t, x -> t + (e[x.texto("id")] ?: Dec.ZERO).max(Dec.ZERO) * x.dec("coste") } }.r2() }

    /** El último precio de cada proveedor para un artículo, del más barato al más caro. */
    fun comparar(articulo: String): List<JSONObject> = a.listar("precios").filter { it.texto("articulo") == articulo }
        .groupBy { it.texto("proveedor") }.values.map { p -> p.maxBy { it.texto("fecha") } }.sortedBy { it.dec("precio") }
        .onEach { it.put("proveedor_nombre", a.leer("proveedores", it.texto("proveedor"))?.texto("nombre") ?: "?") }

    companion object {
        fun esquemaLinea(): JSONObject = JSONObject("""{"type":"object","required":["concepto","cantidad","precio"],"properties":{
            "concepto":{"type":"string"},"cantidad":{"type":"string"},"precio":{"type":"string","description":"euros por unidad, sin IVA"},
            "descuento":{"type":"string","description":"%"},"iva":{"type":"string","description":"%, 21 si no se indica"},"articulo":{"type":"string","description":"id de articulos, si es del inventario"}}}""")

        fun validarLineas(l: JSONArray): JSONArray = JSONArray((0 until l.length()).map { i ->
            val x = l.optJSONObject(i) ?: throw ErrorHerramienta("La línea ${i + 1} no es válida.")
            fun num(k: String, defecto: String) = Formato.numero(x.texto(k).ifBlank { defecto })?.stripTrailingZeros()?.toPlainString() ?: throw ErrorHerramienta("Línea ${i + 1}: «${x.texto(k)}» no es un número.")
            if (x.texto("concepto").isBlank()) throw ErrorHerramienta("Línea ${i + 1}: falta el concepto.")
            JSONObject().put("concepto", x.texto("concepto").trim()).put("cantidad", num("cantidad", "1")).put("precio", num("precio", "0"))
                .put("descuento", num("descuento", "0")).put("iva", num("iva", "21")).also { if (x.texto("articulo").isNotEmpty()) it.put("articulo", x.texto("articulo")) }
        })

        fun importe(l: JSONObject): Dec = (l.dec("cantidad") * l.dec("precio")).let { it - it.pct(l.dec("descuento")) }.r2()

        fun totales(v: JSONObject): Totales {
            val ivas = v.optJSONArray("lineas")?.objetos().orEmpty().groupBy { it.dec("iva") }.toSortedMap().map { (t, l) ->
                val b = l.fold(Dec.ZERO) { s, x -> s + importe(x) }
                Cuota(t, b, b.pct(t).r2())
            }
            val base = ivas.fold(Dec.ZERO) { s, x -> s + x.base }
            return Totales(ivas, base, ivas.fold(Dec.ZERO) { s, x -> s + x.cuota }, base.pct(v.dec("irpf")).r2())
        }

        fun totalCompra(c: JSONObject): Dec = c.dec("base").let { it + it.pct(c.dec("iva")).r2() - it.pct(c.dec("irpf")).r2() }
    }
}
