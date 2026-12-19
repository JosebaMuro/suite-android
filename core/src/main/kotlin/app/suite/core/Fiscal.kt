package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Borradores para preparar los modelos. Agrupa por concepto, no por casilla: las casillas cambian cada año. */
class Fiscal(private val a: Datos) {
    class Fila(val concepto: String, val base: Dec, val cuota: Dec)
    class Borrador(val modelo: String, val titulo: String, val periodo: String, val filas: List<Fila>, val resultado: Dec, val nota: String) {
        fun json(): JSONObject = JSONObject().put("modelo", modelo).put("titulo", titulo).put("periodo", periodo).put("resultado", resultado.toPlainString())
            .put("filas", JSONArray(filas.map { JSONObject().put("concepto", it.concepto).put("base", it.base.toPlainString()).put("cuota", it.cuota.toPlainString()) })).put("nota", nota)
    }

    private fun rango(anio: Int, t: Int?) = if (t == null) "$anio-01-01".."$anio-12-31" else "$anio-%02d-01".format(t * 3 - 2).."$anio-%02d-31".format(t * 3)
    private fun facturas(r: ClosedRange<String>) = a.recorrer("ventas") { l -> l.filter { it.texto("tipo") == "Factura" && it.optString("estado", "borrador") != "borrador" && it.texto("fecha") in r }.toList() }
    private fun compras(r: ClosedRange<String>) = a.recorrer("compras") { l -> l.filter { it.texto("fecha") in r }.toList() }
    private fun List<Fila>.suma() = fold(Dec.ZERO) { s, f -> s + f.cuota }

    /** Si falta una aplicación, el borrador sale sin sus datos, pero lo dice: un cero no puede parecer un resultado. */
    private fun sin(modelo: String): String {
        val usa = when (modelo) { "303", "390", "347" -> listOf("ventas", "compras"); "110", "111" -> listOf("nominas", "compras"); "115" -> listOf("compras"); else -> listOf("ventas", "compras", "nominas") }
        return usa.mapNotNull(a::falta).distinct().let { f -> if (f.isEmpty()) "" else "INCOMPLETO: no incluye los datos de ${f.joinToString(" ni ") { it.titulo }}, que no ${if (f.size == 1) "está instalada" else "están instaladas"}. " }
    }

    fun borrador(modelo: String, anio: Int, trimestre: Int?, territorio: String): Borrador =
        calcular(modelo, anio, trimestre, territorio).let { b -> sin(modelo).let { s -> if (s.isEmpty()) b else Borrador(b.modelo, b.titulo, b.periodo, b.filas, b.resultado, s + b.nota) } }

    private fun calcular(modelo: String, anio: Int, trimestre: Int?, territorio: String): Borrador {
        val anual = modelo in setOf("347", "200", "390")
        if (!anual && trimestre !in 1..4) throw ErrorHerramienta("Indica el trimestre, de 1 a 4.")
        val r = rango(anio, if (anual) null else trimestre)
        val periodo = if (anual) "$anio" else "$anio, trimestre $trimestre"
        return when (modelo) {
            "303", "390" -> {
                val dev = facturas(r).flatMap { Gestion.totales(it).ivas }.groupBy { it.tipo }.toSortedMap().map { (t, l) ->
                    Fila("IVA repercutido al ${t.toPlainString()} %", l.fold(Dec.ZERO) { s, x -> s + x.base }, l.fold(Dec.ZERO) { s, x -> s + x.cuota })
                }
                val sop = compras(r).filter { !it.optBoolean("no_deducible") }.groupBy { it.dec("iva") }.toSortedMap().map { (t, l) ->
                    Fila("IVA soportado al ${t.toPlainString()} %", l.fold(Dec.ZERO) { s, x -> s + x.dec("base") }, l.fold(Dec.ZERO) { s, x -> s + x.dec("base").pct(x.dec("iva")).r2() }.negate())
                }
                (dev + sop).let { Borrador(modelo, if (modelo == "303") "IVA trimestral" else "Resumen anual de IVA", periodo, it, it.suma(), "Positivo, a ingresar; negativo, a compensar o devolver. No incluye operaciones exteriores, prorrata ni recargo de equivalencia.") }
            }
            "110", "111" -> {
                val (desde, hasta) = r.start.take(7) to r.endInclusive.take(7)
                val n = a.listar("nominas").filter { it.texto("periodo") in desde..hasta }
                val p = compras(r).filter { it.dec("irpf").signum() > 0 && it.texto("categoria") != "Alquiler" }
                val filas = listOf(
                    Fila("Trabajo, ${n.distinctBy { it.texto("empleado") }.size} perceptores", n.fold(Dec.ZERO) { s, x -> s + x.dec("devengado") }, n.fold(Dec.ZERO) { s, x -> s + x.dec("irpf") }),
                    Fila("Profesionales, ${p.distinctBy { it.texto("proveedor") }.size} perceptores", p.fold(Dec.ZERO) { s, x -> s + x.dec("base") }, p.fold(Dec.ZERO) { s, x -> s + x.dec("base").pct(x.dec("irpf")).r2() }),
                )
                Borrador(modelo, "Retenciones del trabajo y profesionales", periodo, filas, filas.suma(), "Sale de las nóminas procesadas y de las facturas recibidas con retención.")
            }
            "115" -> {
                val c = compras(r).filter { it.dec("irpf").signum() > 0 && it.texto("categoria") == "Alquiler" }
                val f = listOf(Fila("Alquileres", c.fold(Dec.ZERO) { s, x -> s + x.dec("base") }, c.fold(Dec.ZERO) { s, x -> s + x.dec("base").pct(x.dec("irpf")).r2() }))
                Borrador(modelo, "Retenciones de alquileres", periodo, f, f.suma(), "Facturas recibidas de la categoría Alquiler con retención.")
            }
            "130" -> {
                val hasta = "$anio-01-01"..r.endInclusive
                val ing = facturas(hasta); val gas = compras(hasta)
                val i = ing.fold(Dec.ZERO) { s, x -> s + Gestion.totales(x).base }
                val g = gas.fold(Dec.ZERO) { s, x -> s + x.dec("base") + if (x.optBoolean("no_deducible")) x.dec("base").pct(x.dec("iva")).r2() else Dec.ZERO } +
                    a.listar("nominas").filter { it.texto("periodo") in "$anio-01"..r.endInclusive.take(7) }.fold(Dec.ZERO) { s, x -> s + x.dec("coste") }
                val ret = ing.fold(Dec.ZERO) { s, x -> s + Gestion.totales(x).irpf }
                val cuota = (i - g).max(Dec.ZERO).pct(Dec(20)).r2()
                Borrador(modelo, "Pago fraccionado de IRPF", periodo, listOf(Fila("Ingresos del año hasta ahora", i, Dec.ZERO), Fila("Gastos del año hasta ahora", g, Dec.ZERO),
                    Fila("20 % del rendimiento", (i - g).max(Dec.ZERO), cuota), Fila("Retenciones soportadas", Dec.ZERO, ret.negate())), (cuota - ret).max(Dec.ZERO),
                    "Estimación directa en territorio común. Falta restar los pagos de los trimestres anteriores.")
            }
            "347" -> {
                fun f(l: List<Pair<String, Dec>>, t: String, de: String) = l.groupBy({ it.first }, { it.second }).mapValues { it.value.fold(Dec.ZERO, Dec::add) }
                    .filterValues { it > Dec("3005.06") }.map { (id, x) -> Fila("$t: " + (a.leer(de, id)?.let { "${it.texto("nombre")} ${it.texto("nif")}".trim() } ?: "?"), x, Dec.ZERO) }
                val filas = f(facturas(r).map { v -> v.texto("cliente") to Gestion.totales(v).let { it.base + it.iva } }, "Cliente", "clientes") +
                    f(compras(r).filter { it.dec("irpf").signum() == 0 }.map { c -> c.texto("proveedor") to c.dec("base") + c.dec("base").pct(c.dec("iva")).r2() }, "Proveedor", "proveedores")
                Borrador(modelo, "Operaciones con terceros", periodo, filas, Dec.ZERO, "Clientes y proveedores que pasan de 3.005,06 € al año, IVA incluido. Informativo.")
            }
            "200" -> {
                val i = facturas(r).fold(Dec.ZERO) { s, x -> s + Gestion.totales(x).base }
                val g = compras(r).fold(Dec.ZERO) { s, x -> s + x.dec("base") }
                val p = a.listar("nominas").filter { it.texto("periodo").startsWith("$anio-") }.fold(Dec.ZERO) { s, x -> s + x.dec("coste") }
                Borrador(modelo, "Resultado del año para Sociedades", periodo, listOf(Fila("Ingresos", i, Dec.ZERO), Fila("Compras y gastos", g.negate(), Dec.ZERO), Fila("Personal", p.negate(), Dec.ZERO)), i - g - p,
                    "Es el resultado antes de impuestos, no la cuota: faltan amortizaciones, ajustes y deducciones.")
            }
            else -> throw ErrorHerramienta("Modelos disponibles: ${modelos(territorio).joinToString()}.")
        }
    }

    /** Vencimientos desde [desde] durante [dias] días. */
    fun calendario(territorio: String, desde: LocalDate, dias: Long): List<JSONObject> = (desde.year..desde.year + 1).flatMap { anio ->
        plazos(territorio).map { (modelo, nombre, dia) -> Triple(LocalDate.parse("$anio-$dia"), modelo, nombre) }
    }.filter { it.first >= desde && it.first <= desde.plusDays(dias) }.sortedBy { it.first }
        .map { (f, m, n) -> JSONObject().put("fecha", f.toString()).put("modelo", m).put("nombre", n) }

    /** Libro registro en CSV con punto y coma, como lo abre Excel en español. */
    fun libro(emitidas: Boolean, anio: Int): String {
        a.falta(if (emitidas) "ventas" else "compras")?.let { throw ErrorHerramienta("Para ese libro hace falta instalar ${it.titulo}.") }
        fun c(t: String) = if (t.any { it in ";\"\n" }) "\"${t.replace("\"", "\"\"")}\"" else if (t.startsWith("=") || t.startsWith("+") || t.startsWith("@")) "'$t" else t
        fun n(d: Dec) = d.r2().toPlainString().replace('.', ',')
        val r = rango(anio, null)
        val filas = if (emitidas) facturas(r).sortedBy { it.texto("fecha") + it.texto("numero") }.flatMap { v ->
            val cl = a.leer("clientes", v.texto("cliente"))
            val t = Gestion.totales(v)
            t.ivas.map { i -> listOf(Formato.dia(v.texto("fecha")), v.texto("numero"), cl?.texto("nif").orEmpty(), cl?.texto("nombre").orEmpty(), n(i.base), n(i.tipo), n(i.cuota), n(i.base.pct(v.dec("irpf"))), n(i.base + i.cuota - i.base.pct(v.dec("irpf")))) }
        } else compras(r).sortedBy { it.texto("fecha") }.map { x ->
            val p = a.leer("proveedores", x.texto("proveedor"))
            listOf(Formato.dia(x.texto("fecha")), x.texto("numero"), p?.texto("nif").orEmpty(), p?.texto("nombre").orEmpty(), n(x.dec("base")), n(x.dec("iva")), n(x.dec("base").pct(x.dec("iva"))), n(x.dec("base").pct(x.dec("irpf"))), n(Gestion.totalCompra(x)))
        }
        return "\uFEFF" + (listOf(listOf("Fecha", "Número", "NIF", "Nombre", "Base", "IVA %", "Cuota IVA", "Retención", "Total")) + filas).joinToString("\r\n", postfix = "\r\n") { f -> f.joinToString(";") { c(it) } }
    }

    companion object {
        val territorios = listOf("Territorio común", "Bizkaia")
        fun modelos(t: String) = if (t == "Bizkaia") listOf("303", "390", "110", "115", "347", "200") else listOf("303", "390", "111", "115", "130", "347", "200")
        private fun plazos(t: String): List<Triple<String, String, String>> {
            val b = t == "Bizkaia"
            val d = if (b) "25" else "20"
            val ret = if (b) "110" else "111"
            val trim = listOf("303" to "IVA", ret to "Retenciones del trabajo y profesionales", "115" to "Retenciones de alquileres") + if (b) emptyList() else listOf("130" to "Pago fraccionado de IRPF")
            return trim.flatMap { (m, n) ->
                listOf("04", "07", "10").mapIndexed { i, mes -> Triple(m, "$n, trimestre ${i + 1}", "$mes-$d") } + Triple(m, "$n, trimestre 4", "01-" + if (m == "303" || m == "130") "30" else d)
            } + listOf(Triple("390", "Resumen anual de IVA", "01-30"), Triple("190", "Resumen anual de retenciones", "01-31"), Triple("347", "Operaciones con terceros", "02-28"), Triple("200", "Impuesto sobre Sociedades", "07-25"))
        }
    }
}
