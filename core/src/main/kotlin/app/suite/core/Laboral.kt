package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * Nóminas del régimen general, con los mismos parámetros de 2026 que mekari-oficina-ia. Es un cálculo
 * orientativo: no contempla pluses de convenio, incapacidad, embargos ni altas o bajas a mitad de mes.
 */
class Laboral(private val a: Almacen) {
    class Parte(val concepto: String, val base: Dec, val tipo: Dec, val cuota: Dec)
    class Nomina(
        val empleado: JSONObject, val periodo: String, val devengos: List<Pair<String, Dec>>, val trabajador: List<Parte>, val empresa: List<Parte>,
        val irpf: Dec, val baseIrpf: Dec, val avisos: List<String>,
    ) {
        val devengado: Dec = devengos.fold(Dec.ZERO) { s, x -> s + x.second }
        val cuotas: Dec = trabajador.fold(Dec.ZERO) { s, x -> s + x.cuota }
        val liquido: Dec = devengado - cuotas - irpf
        val cuotasEmpresa: Dec = empresa.fold(Dec.ZERO) { s, x -> s + x.cuota }
        val coste: Dec = devengado + cuotasEmpresa
        fun json(): JSONObject = JSONObject().put("empleado", empleado.texto("id")).put("nombre", Tablas.empleados.titulo(empleado)).put("periodo", periodo)
            .put("devengado", devengado.toPlainString()).put("seguridad_social", cuotas.toPlainString()).put("irpf", irpf.toPlainString())
            .put("liquido", liquido.toPlainString()).put("seguridad_social_empresa", cuotasEmpresa.toPlainString()).put("coste", coste.toPlainString())
            .put("avisos", JSONArray(avisos))
    }

    fun calcular(e: JSONObject, periodo: String, incentivos: Dec = Dec.ZERO, extras: Dec = Dec.ZERO): Nomina {
        val mes = mes(periodo).monthValue
        val anual = e.dec("bruto")
        val pagas = Dec(e.texto("pagas").ifEmpty { "14" })
        val dev = mutableListOf("Salario base" to anual.entre(pagas))
        if (pagas.toInt() == 14 && mes in setOf(6, 12)) dev += "Paga extraordinaria" to anual.entre(pagas)
        if (incentivos.signum() > 0) dev += "Incentivos" to incentivos.r2()
        if (extras.signum() > 0) dev += "Horas extraordinarias" to extras.r2()

        val avisos = mutableListOf<String>()
        if (periodo.take(4) != "2026") avisos += "Se han usado los tipos de cotización de 2026: revisa los de ${periodo.take(4)}."
        var base = anual.entre(Dec(12)) + incentivos.r2()
        val minima = (MINIMA * Dec(e.texto("jornada").ifEmpty { "100" }).movePointLeft(2)).r2()
        val exceso = (base - MAXIMA).max(Dec.ZERO)
        if (base < minima) { avisos += "Base elevada a la mínima (${Formato.euros(minima)}). Comprueba la de su grupo de cotización."; base = minima }
        base = base.min(MAXIMA)
        val cp = (base + extras.r2()).min(MAXIMA)
        val temporal = e.texto("contrato") == "Temporal"
        fun parte(c: String, b: Dec, t: String) = Parte(c, b, Dec(t), b.pct(Dec(t)).r2())
        val trab = mutableListOf(parte("Contingencias comunes", base, "4.70"), parte("MEI", base, "0.15"),
            parte("Desempleo", cp, if (temporal) "1.60" else "1.55"), parte("Formación profesional", cp, "0.10"))
        val emp = mutableListOf(parte("Contingencias comunes", base, "23.60"), parte("MEI", base, "0.75"), parte("Accidentes de trabajo", cp, "1.50"),
            parte("Desempleo", cp, if (temporal) "6.70" else "5.50"), parte("FOGASA", cp, "0.20"), parte("Formación profesional", cp, "0.60"))
        if (extras.signum() > 0) { trab += parte("Horas extraordinarias", extras.r2(), "4.70"); emp += parte("Horas extraordinarias", extras.r2(), "23.60") }
        if (exceso.signum() > 0) {
            var resto = exceso; var desde = Dec.ZERO; var cuota = Dec.ZERO
            for ((hasta, tipo) in listOf("10" to "1.15", "50" to "1.25", null to "1.46")) {
                val tope = hasta?.let { MAXIMA.pct(Dec(it)) }
                val tramo = if (tope == null) resto else resto.min(tope - desde)
                cuota += tramo.pct(Dec(tipo)); resto -= tramo; desde = tope ?: desde
                if (resto.signum() <= 0) break
            }
            val suya = cuota.divide(Dec(6), 2, java.math.RoundingMode.HALF_UP)
            trab += Parte("Cotización de solidaridad", exceso.r2(), Dec.ZERO, suya)
            emp += Parte("Cotización de solidaridad", exceso.r2(), Dec.ZERO, cuota.r2() - suya)
        }
        val devengado = dev.fold(Dec.ZERO) { s, x -> s + x.second }
        if (anual > Dec(20000) && e.dec("irpf") < Dec(2)) avisos += "La retención de IRPF parece baja para ese salario."
        return Nomina(e, periodo, dev, trab, emp, devengado.pct(e.dec("irpf")).r2(), devengado, avisos)
    }

    private fun deAlta(periodo: String): List<JSONObject> {
        val m = mes(periodo)
        return a.listar("empleados").filter { it.texto("alta") <= m.atEndOfMonth().toString() && (it.texto("baja").isEmpty() || it.texto("baja") >= m.atDay(1).toString()) }
    }

    /** Calcula y guarda las nóminas del mes. Repetirlo sustituye las anteriores. */
    fun procesar(periodo: String): List<Nomina> {
        val todos = deAlta(periodo)
        if (todos.isEmpty()) throw ErrorHerramienta("No hay empleados de alta en ese mes.")
        val n = todos.map { calcular(it, periodo) }
        a.transaccion { n.forEach { a.guardar("nominas", it.json().put("id", "$periodo-${it.empleado.texto("id")}")) } }
        return n
    }

    fun finiquito(empleado: String, baja: String, indemnizacionPorAnio: Dec): JSONObject {
        val e = a.leer("empleados", empleado) ?: throw ErrorHerramienta("No existe ese empleado.")
        val alta = LocalDate.parse(e.texto("alta")); val fin = LocalDate.parse(baja)
        if (fin < alta) throw ErrorHerramienta("La baja es anterior al alta.")
        val diario = e.dec("bruto").divide(Dec(365), 10, java.math.RoundingMode.HALF_UP)
        val dias = ChronoUnit.DAYS.between(alta, fin) + 1
        val salario = e.dec("bruto").entre(Dec(e.texto("pagas").ifEmpty { "14" })).let { (it * Dec(minOf(fin.dayOfMonth, 30))).entre(Dec(30)) }
        val desde = maxOf(alta, LocalDate.of(fin.year, 1, 1))
        val vacaciones = (diario * Dec(30) * Dec(ChronoUnit.DAYS.between(desde, fin) + 1)).entre(Dec(365))
        val indemnizacion = (diario * indemnizacionPorAnio * Dec(dias)).entre(Dec(365))
        return JSONObject().put("empleado", Tablas.empleados.titulo(e)).put("dias_trabajados", dias).put("salario_del_mes", salario.toPlainString())
            .put("vacaciones_sin_disfrutar_si_no_ha_tomado_ninguna", vacaciones.toPlainString()).put("indemnizacion", indemnizacion.toPlainString())
            .put("aviso", "Orientativo: faltan la parte de pagas extra, los días de vacaciones ya disfrutados y las retenciones.")
    }

    /** Transferencias SEPA (pain.001.001.03) para subir a la banca online. */
    fun remesa(nominas: List<Nomina>, empresa: JSONObject, fecha: String, ahora: LocalDateTime = LocalDateTime.now()): String {
        Formato.errorIban(empresa.texto("iban"))?.let { throw ErrorHerramienta("Datos de tu empresa, IBAN: $it.") }
        val pagos = nominas.filter { it.liquido.signum() > 0 }
        pagos.find { Formato.errorIban(it.empleado.texto("iban")) != null }?.let { throw ErrorHerramienta("Falta el IBAN de ${Tablas.empleados.titulo(it.empleado)}.") }
        fun x(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").take(70)
        fun cuenta(t: String) = t.replace(" ", "").uppercase()
        val suma = pagos.fold(Dec.ZERO) { s, p -> s + p.liquido }
        val id = "NOM" + ahora.toString().filter(Char::isDigit).take(17)
        val tx = pagos.joinToString("") { p ->
            "<CdtTrfTxInf><PmtId><EndToEndId>NOM${p.periodo.replace("-", "")}E${x(p.empleado.texto("id")).take(20)}</EndToEndId></PmtId><Amt><InstdAmt Ccy=\"EUR\">${p.liquido}</InstdAmt></Amt>" +
                "<Cdtr><Nm>${x(Tablas.empleados.titulo(p.empleado))}</Nm></Cdtr><CdtrAcct><Id><IBAN>${cuenta(p.empleado.texto("iban"))}</IBAN></Id></CdtrAcct>" +
                "<Purp><Cd>SALA</Cd></Purp><RmtInf><Ustrd>Nomina ${p.periodo}</Ustrd></RmtInf></CdtTrfTxInf>"
        }
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<Document xmlns=\"urn:iso:std:iso:20022:tech:xsd:pain.001.001.03\"><CstmrCdtTrfInitn><GrpHdr><MsgId>$id</MsgId>" +
            "<CreDtTm>${ahora.withNano(0)}</CreDtTm><NbOfTxs>${pagos.size}</NbOfTxs><CtrlSum>$suma</CtrlSum><InitgPty><Nm>${x(empresa.texto("nombre"))}</Nm></InitgPty></GrpHdr>" +
            "<PmtInf><PmtInfId>$id-1</PmtInfId><PmtMtd>TRF</PmtMtd><NbOfTxs>${pagos.size}</NbOfTxs><CtrlSum>$suma</CtrlSum><PmtTpInf><SvcLvl><Cd>SEPA</Cd></SvcLvl><CtgyPurp><Cd>SALA</Cd></CtgyPurp></PmtTpInf>" +
            "<ReqdExctnDt>$fecha</ReqdExctnDt><Dbtr><Nm>${x(empresa.texto("nombre"))}</Nm></Dbtr><DbtrAcct><Id><IBAN>${cuenta(empresa.texto("iban"))}</IBAN></Id></DbtrAcct>" +
            "<DbtrAgt><FinInstnId><Othr><Id>NOTPROVIDED</Id></Othr></FinInstnId></DbtrAgt><ChrgBr>SLEV</ChrgBr>$tx</PmtInf></CstmrCdtTrfInitn></Document>\n"
    }

    companion object {
        val MAXIMA = Dec("5101.20")
        val MINIMA = Dec("1424.40")
        private fun Dec.entre(n: Dec): Dec = divide(n, 2, java.math.RoundingMode.HALF_UP)
        fun mes(t: String): YearMonth = try { YearMonth.parse(t) } catch (_: Exception) { throw ErrorHerramienta("El mes tiene que ser AAAA-MM.") }
    }
}
