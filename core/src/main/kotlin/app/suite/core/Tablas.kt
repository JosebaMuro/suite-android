package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException

enum class Tipo { TEXTO, LARGO, NUMERO, DINERO, FECHA, HORA, SI_NO, OPCION, LISTA, REFERENCIA, LINEAS }

/** [destino] es la tabla a la que apunta una REFERENCIA. */
class Campo(
    val id: String, val etiqueta: String, val tipo: Tipo = Tipo.TEXTO, val obligatorio: Boolean = false,
    val opciones: List<String> = emptyList(), val destino: String? = null, val ayuda: String = "",
    val comprobar: ((String) -> String?)? = null,
)

/**
 * Describe un tipo de ficha. De aquí salen el formulario, la validación y las herramientas del agente, así
 * que añadir un campo en un solo sitio lo añade en todas partes.
 */
class Tabla(
    val id: String, val seccion: Seccion, val singular: String, val plural: String, val campos: List<Campo>,
    val editable: Boolean = true, val resumen: (JSONObject) -> String = { "" }, val titulo: (JSONObject) -> String,
) {
    fun campo(id: String) = campos.find { it.id == id }

    /** Devuelve la ficha con los valores en su formato, o explica qué está mal. Los campos que no conoce se rechazan. */
    fun validar(f: JSONObject): JSONObject {
        val r = JSONObject()
        f.texto("id").takeIf { it.isNotEmpty() }?.let { r.put("id", it) }
        f.keys().asSequence().find { it != "id" && campo(it) == null }?.let {
            throw ErrorHerramienta("«$it» no es un campo de $singular. Campos: ${campos.joinToString { c -> c.id }}.")
        }
        for (c in campos) {
            if (f.isNull(c.id)) { if (c.obligatorio) throw ErrorHerramienta("Falta ${c.etiqueta.lowercase()}."); continue }
            val v: Any = when (c.tipo) {
                Tipo.LISTA -> {
                    val l = f.optJSONArray(c.id)?.let { a -> (0 until a.length()).map { a.get(it).toString() } } ?: f.texto(c.id).lines()
                    JSONArray(l.map(String::trim).filter(String::isNotEmpty))
                }
                Tipo.LINEAS -> Gestion.validarLineas(f.optJSONArray(c.id) ?: throw ErrorHerramienta("${c.etiqueta}: se espera una lista."))
                Tipo.SI_NO -> f.get(c.id).let { it == true || it.toString().lowercase() in setOf("true", "sí", "si", "1") }
                else -> valor(c, f.texto(c.id).trim())
            }
            if (c.obligatorio && (v == "" || v is JSONArray && v.length() == 0)) throw ErrorHerramienta("Falta ${c.etiqueta.lowercase()}.")
            if (v is String && v.isNotEmpty()) c.comprobar?.invoke(v)?.let { throw ErrorHerramienta("${c.etiqueta}: $it") }
            if (v != "" && v != false && !(v is JSONArray && v.length() == 0)) r.put(c.id, v)
        }
        return r
    }

    private fun valor(c: Campo, t: String): String = if (t.isEmpty()) "" else when (c.tipo) {
        Tipo.NUMERO, Tipo.DINERO -> Formato.numero(t)?.let { if (c.tipo == Tipo.DINERO) it.setScale(2, RoundingMode.HALF_UP) else it.stripTrailingZeros() }
            ?.toPlainString() ?: throw ErrorHerramienta("${c.etiqueta}: «$t» no es un número.")
        Tipo.FECHA -> Formato.fecha(t)?.toString() ?: throw ErrorHerramienta("${c.etiqueta}: «$t» no es una fecha. Usa AAAA-MM-DD.")
        Tipo.HORA -> Regex("([01]?\\d|2[0-3]):([0-5]\\d)").matchEntire(t)?.let { "%02d:%s".format(it.groupValues[1].toInt(), it.groupValues[2]) }
            ?: throw ErrorHerramienta("${c.etiqueta}: «$t» no es una hora. Usa HH:MM.")
        Tipo.OPCION -> c.opciones.find { it.equals(t, true) } ?: throw ErrorHerramienta("${c.etiqueta}: elige entre ${c.opciones.joinToString()}.")
        else -> t
    }

    /** El JSON Schema que ve el agente. */
    fun esquema(obligatorios: Boolean): JSONObject {
        val p = JSONObject()
        for (c in campos) p.put(c.id, JSONObject().apply {
            when (c.tipo) {
                Tipo.LISTA -> put("type", "array").put("items", JSONObject().put("type", "string"))
                Tipo.LINEAS -> put("type", "array").put("items", Gestion.esquemaLinea())
                Tipo.SI_NO -> put("type", "boolean")
                Tipo.OPCION -> put("type", "string").put("enum", JSONArray(c.opciones))
                else -> put("type", "string")
            }
            val pista = when (c.tipo) { Tipo.FECHA -> "AAAA-MM-DD"; Tipo.HORA -> "HH:MM"; Tipo.DINERO -> "euros, con punto decimal"; Tipo.REFERENCIA -> "id de ${c.destino}"; else -> "" }
            put("description", listOf(c.etiqueta, c.ayuda, pista, if (c.obligatorio) "Obligatorio al crear" else "").filter(String::isNotEmpty).joinToString(". "))
        })
        return JSONObject().put("type", "object").put("properties", p).also { e ->
            if (obligatorios) e.put("required", JSONArray(campos.filter { it.obligatorio }.map { it.id }))
        }
    }
}

object Formato {
    private val MARCAS = Regex("\\p{M}+")

    /** Sin tildes ni mayúsculas, para buscar. */
    fun llano(t: String): String = if (t.all { it.code < 128 }) t.lowercase() else MARCAS.replace(Normalizer.normalize(t, Normalizer.Form.NFD), "").lowercase()

    fun numero(t: String): BigDecimal? {
        val s = t.replace("€", "").replace(" ", "").replace("\u00a0", "")
        // «1.234,50» y «1234.50» significan lo mismo.
        return (if (',' in s) s.replace(".", "").replace(',', '.') else s).toBigDecimalOrNull()
    }

    fun fecha(t: String): LocalDate? = try {
        Regex("(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})").matchEntire(t)?.destructured?.let { (d, m, a) -> LocalDate.of(a.toInt(), m.toInt(), d.toInt()) }
            ?: LocalDate.parse(t)
    } catch (_: DateTimeParseException) { null } catch (_: java.time.DateTimeException) { null }

    fun euros(n: BigDecimal): String {
        val s = n.setScale(2, RoundingMode.HALF_UP).abs().toPlainString()
        val enteros = s.substringBefore('.').reversed().chunked(3).joinToString(".").reversed()
        return (if (n.setScale(2, RoundingMode.HALF_UP).signum() < 0) "-" else "") + enteros + "," + s.substringAfter('.') + " €"
    }

    fun dia(t: String): String = fecha(t)?.let { "%02d/%02d/%d".format(it.dayOfMonth, it.monthValue, it.year) } ?: t

    private val DIAS = listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")
    private val MESES = listOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto", "septiembre", "octubre", "noviembre", "diciembre")

    /** «sábado, 19 de diciembre». Sin depender de los idiomas del sistema, que la versión de escritorio no lleva. */
    fun diaLargo(d: LocalDate): String = "${DIAS[d.dayOfWeek.value - 1]}, ${d.dayOfMonth} de ${MESES[d.monthValue - 1]}"

    fun errorNif(t: String): String? {
        val n = t.uppercase().replace(Regex("[ .-]"), "").removePrefix("ES")
        val letras = "TRWAGMYFPDXBNJZSQVHLCKE"
        Regex("([XYZ]?)(\\d{7,8})([A-Z])").matchEntire(n)?.let { m ->
            val (p, d, l) = m.destructured
            if (p.isEmpty() && d.length != 8 || p.isNotEmpty() && d.length != 7) return "no es un NIF válido"
            val num = ((if (p.isEmpty()) "" else "XYZ".indexOf(p).toString()) + d).toInt()
            return if (letras[num % 23] == l[0]) null else "la letra del NIF no coincide"
        }
        Regex("[ABCDEFGHJNPQRSUVW](\\d{7})([0-9A-J])").matchEntire(n)?.let { m ->
            val d = m.groupValues[1].map { it - '0' }
            val suma = d.withIndex().sumOf { (i, x) -> if (i % 2 == 1) x else (x * 2).let { it / 10 + it % 10 } }
            val c = (10 - suma % 10) % 10
            return if (m.groupValues[2] == c.toString() || m.groupValues[2] == "JABCDEFGHI"[c].toString()) null else "el dígito de control del NIF no coincide"
        }
        return "no es un NIF válido"
    }

    fun errorIban(t: String): String? {
        val n = t.uppercase().replace(" ", "")
        if (!Regex("[A-Z]{2}\\d{2}[A-Z0-9]{11,30}").matches(n) || n.startsWith("ES") && n.length != 24) return "no es un IBAN válido"
        val num = (n.drop(4) + n.take(4)).map { if (it.isDigit()) it.toString() else (it - 'A' + 10).toString() }.joinToString("")
        return if (num.toBigInteger().mod(97.toBigInteger()).toInt() == 1) null else "los dígitos de control del IBAN no coinciden"
    }

    fun errorCorreo(t: String): String? = if (Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+").matches(t)) null else "no es un correo válido"
}

/** Todas las fichas de la suite. */
object Tablas {
    private val nif = Campo("nif", "NIF", comprobar = Formato::errorNif)
    private val iban = Campo("iban", "IBAN", comprobar = Formato::errorIban)
    private val nota = Campo("nota", "Notas", Tipo.LARGO)
    private val empresa = listOf(
        Campo("nombre", "Nombre o razón social", obligatorio = true), nif, Campo("persona", "Persona de contacto"),
        Campo("telefono", "Teléfono"), Campo("correo", "Correo", comprobar = Formato::errorCorreo),
        Campo("direccion", "Dirección"), Campo("cp", "Código postal"), Campo("localidad", "Localidad"), Campo("provincia", "Provincia"),
    )

    val contactos = Tabla("contactos", Seccion.CONTACTOS, "contacto", "contactos", listOf(
        Campo("nombre", "Nombre", obligatorio = true), Campo("apellidos", "Apellidos"),
        Campo("telefonos", "Teléfonos", Tipo.LISTA, ayuda = "Uno por línea, por ejemplo «móvil: 600 111 222»"),
        Campo("correos", "Correos", Tipo.LISTA, ayuda = "Uno por línea"),
        Campo("empresa", "Empresa"), Campo("cargo", "Cargo"), Campo("direccion", "Dirección"),
        Campo("cumple", "Cumpleaños", Tipo.FECHA), Campo("web", "Web"),
        Campo("favorito", "Favorito", Tipo.SI_NO), nota,
    ), resumen = { it.textos("telefonos").firstOrNull() ?: it.textos("correos").firstOrNull() ?: it.texto("empresa") }) {
        "${it.texto("nombre")} ${it.texto("apellidos")}".trim()
    }

    val citas = Tabla("citas", Seccion.CONTACTOS, "cita", "citas", listOf(
        Campo("asunto", "Asunto", obligatorio = true), Campo("fecha", "Fecha", Tipo.FECHA, true), Campo("hora", "Hora", Tipo.HORA),
        Campo("duracion", "Duración en minutos", Tipo.NUMERO), Campo("aviso", "Avisar minutos antes", Tipo.NUMERO, ayuda = "15 si no se indica"),
        Campo("lugar", "Lugar"), Campo("con", "Con quién"), Campo("hecha", "Hecha", Tipo.SI_NO), nota,
    ), resumen = { "${Formato.dia(it.texto("fecha"))} ${it.texto("hora")} ${it.texto("lugar")}".trim() }) { it.texto("asunto") }

    val tareas = Tabla("tareas", Seccion.CONTACTOS, "tarea", "tareas", listOf(
        Campo("tarea", "Tarea", obligatorio = true), Campo("fecha", "Para el día", Tipo.FECHA), Campo("hora", "Avisar a las", Tipo.HORA),
        Campo("prioridad", "Prioridad", Tipo.OPCION, opciones = listOf("Alta", "Normal", "Baja")), Campo("hecha", "Hecha", Tipo.SI_NO), nota,
    ), resumen = { listOf(Formato.dia(it.texto("fecha")), it.texto("hora"), if (it.optBoolean("hecha")) "hecha" else "").filter(String::isNotEmpty).joinToString(", ") }) { it.texto("tarea") }

    val rutinas = Tabla("rutinas", Seccion.ASISTENTE, "rutina", "rutinas", listOf(
        Campo("nombre", "Nombre", obligatorio = true), Campo("peticion", "Qué tiene que hacer el asistente", Tipo.LARGO, true),
        Campo("hora", "Hora", Tipo.HORA, true), Campo("dias", "Días", Tipo.OPCION, opciones = listOf("Todos", "Laborables", "Lunes")), Campo("parada", "En pausa", Tipo.SI_NO),
    ), resumen = { "${it.optString("dias", "Todos")}, ${it.texto("hora")}" + if (it.optBoolean("parada")) ", en pausa" else "" }) { it.texto("nombre") }

    val proveedores = Tabla("proveedores", Seccion.PROVEEDORES, "proveedor", "proveedores",
        empresa + listOf(iban, Campo("condiciones", "Condiciones de pago"), Campo("plazo", "Plazo de entrega en días", Tipo.NUMERO), nota),
        resumen = { listOf(it.texto("persona"), it.texto("telefono")).filter(String::isNotEmpty).joinToString(", ") }) { it.texto("nombre") }

    val precios = Tabla("precios", Seccion.PROVEEDORES, "precio", "precios", listOf(
        Campo("proveedor", "Proveedor", Tipo.REFERENCIA, true, destino = "proveedores"),
        Campo("articulo", "Artículo", Tipo.REFERENCIA, true, destino = "articulos"),
        Campo("precio", "Precio sin IVA", Tipo.DINERO, true), Campo("fecha", "Fecha", Tipo.FECHA, true),
        Campo("minimo", "Cantidad mínima", Tipo.NUMERO), Campo("referencia", "Referencia del proveedor"),
    ), resumen = { "${Formato.dia(it.texto("fecha"))} ${it.texto("referencia")}".trim() }) { "${it.texto("precio").replace('.', ',')} €" }

    val compras = Tabla("compras", Seccion.PROVEEDORES, "factura recibida", "facturas recibidas", listOf(
        Campo("proveedor", "Proveedor", Tipo.REFERENCIA, true, destino = "proveedores"),
        Campo("numero", "Número de factura", obligatorio = true), Campo("fecha", "Fecha", Tipo.FECHA, true),
        Campo("base", "Base imponible", Tipo.DINERO, true), Campo("iva", "IVA %", Tipo.NUMERO, true),
        Campo("irpf", "Retención IRPF %", Tipo.NUMERO),
        Campo("categoria", "Categoría", Tipo.OPCION, opciones = listOf("Mercancía", "Servicios", "Profesionales", "Alquiler", "Suministros", "Otros")),
        Campo("no_deducible", "IVA no deducible", Tipo.SI_NO), Campo("vence", "Vencimiento", Tipo.FECHA), Campo("pagada", "Pagada", Tipo.SI_NO), nota,
    ), resumen = { "${Formato.dia(it.texto("fecha"))}, ${Formato.euros(Gestion.totalCompra(it))}" + if (it.optBoolean("pagada")) ", pagada" else "" }) { "Factura ${it.texto("numero")}" }

    val articulos = Tabla("articulos", Seccion.INVENTARIO, "artículo", "artículos", listOf(
        Campo("nombre", "Nombre", obligatorio = true), Campo("codigo", "Código o código de barras"), Campo("categoria", "Categoría"),
        Campo("unidad", "Unidad", ayuda = "Por ejemplo unidad, kg o metro"), Campo("coste", "Coste", Tipo.DINERO), Campo("precio", "Precio de venta sin IVA", Tipo.DINERO),
        Campo("iva", "IVA %", Tipo.NUMERO), Campo("minimo", "Existencias mínimas", Tipo.NUMERO), Campo("ubicacion", "Ubicación"), nota,
    ), resumen = { listOf(it.texto("codigo"), it.texto("ubicacion")).filter(String::isNotEmpty).joinToString(", ") }) { it.texto("nombre") }

    val movimientos = Tabla("movimientos", Seccion.INVENTARIO, "movimiento", "movimientos", listOf(
        Campo("articulo", "Artículo", Tipo.REFERENCIA, true, destino = "articulos"),
        Campo("cantidad", "Cantidad", Tipo.NUMERO, true, ayuda = "Positiva si entra, negativa si sale"),
        Campo("fecha", "Fecha", Tipo.FECHA, true), Campo("motivo", "Motivo"),
    ), editable = false, resumen = { "${Formato.dia(it.texto("fecha"))} ${it.texto("motivo")}" }) { it.texto("cantidad") }

    val clientes = Tabla("clientes", Seccion.FACTURACION, "cliente", "clientes", empresa + listOf(iban, Campo("irpf", "Retención IRPF %", Tipo.NUMERO), nota),
        resumen = { listOf(it.texto("persona"), it.texto("telefono")).filter(String::isNotEmpty).joinToString(", ") }) { it.texto("nombre") }

    val ventas = Tabla("ventas", Seccion.FACTURACION, "documento de venta", "presupuestos, albaranes y facturas", listOf(
        Campo("tipo", "Tipo", Tipo.OPCION, true, opciones = listOf("Presupuesto", "Albarán", "Factura")),
        Campo("cliente", "Cliente", Tipo.REFERENCIA, true, destino = "clientes"), Campo("fecha", "Fecha", Tipo.FECHA, true),
        Campo("lineas", "Líneas", Tipo.LINEAS, true), Campo("irpf", "Retención IRPF %", Tipo.NUMERO), Campo("vence", "Vencimiento o validez", Tipo.FECHA), nota,
    ), resumen = { "${Formato.dia(it.texto("fecha"))}, ${Formato.euros(Gestion.totales(it).total)}, ${it.optString("estado", "borrador")}" }) {
        "${it.texto("tipo")} ${it.optString("numero", "sin emitir")}"
    }

    val empleados = Tabla("empleados", Seccion.NOMINAS, "empleado", "empleados", listOf(
        Campo("nombre", "Nombre", obligatorio = true), Campo("apellidos", "Apellidos", obligatorio = true), nif,
        Campo("naf", "Número de la Seguridad Social"), Campo("puesto", "Puesto"),
        Campo("grupo", "Grupo de cotización", Tipo.OPCION, opciones = (1..11).map(Int::toString)),
        Campo("contrato", "Contrato", Tipo.OPCION, opciones = listOf("Indefinido", "Temporal")),
        Campo("bruto", "Salario bruto anual", Tipo.DINERO, true), Campo("pagas", "Número de pagas", Tipo.OPCION, opciones = listOf("12", "14")),
        Campo("jornada", "Jornada %", Tipo.NUMERO), Campo("irpf", "Retención IRPF %", Tipo.NUMERO, true),
        Campo("alta", "Fecha de alta", Tipo.FECHA, true), Campo("baja", "Fecha de baja", Tipo.FECHA), iban,
        Campo("telefono", "Teléfono"), Campo("correo", "Correo", comprobar = Formato::errorCorreo), nota,
    ), resumen = { it.texto("puesto") + if (it.texto("baja").isNotEmpty()) " (de baja)" else "" }) { "${it.texto("nombre")} ${it.texto("apellidos")}" }

    val marcadores = Tabla("marcadores", Seccion.NAVEGADOR, "marcador", "marcadores", listOf(
        Campo("titulo", "Título", obligatorio = true), Campo("url", "Dirección", obligatorio = true, comprobar = { if (Regex("https?://\\S+").matches(it)) null else "tiene que empezar por http:// o https://" }), nota,
    ), resumen = { it.texto("url") }) { it.texto("titulo") }

    /** Repositorios de GitHub que la persona añade al panel, como los suyos privados. */
    val propios = Tabla("propios", Seccion.PROYECTOS, "proyecto propio", "proyectos propios", listOf(
        Campo("nombre", "Nombre", obligatorio = true),
        Campo("repo", "Repositorio", obligatorio = true, ayuda = "Como aparece en GitHub: usuario/repositorio", comprobar = { if (Regex("[\\w.-]+/[\\w.-]+").matches(it)) null else "tiene que ser usuario/repositorio" }), nota,
    ), resumen = { it.texto("repo") }) { it.texto("nombre") }

    val todas = listOf(contactos, citas, tareas, rutinas, proveedores, precios, compras, articulos, movimientos, clientes, ventas, empleados, marcadores, propios)
    fun de(id: String) = todas.first { it.id == id }

    private val duenas = todas.associate { it.id to it.seccion } + mapOf("nominas" to Seccion.NOMINAS, "cuentas" to Seccion.CORREO,
        "memoria" to Seccion.ASISTENTE, "informes" to Seccion.ASISTENTE, "agentes" to Seccion.ASISTENTE, "catalogo" to Seccion.ASISTENTE)

    /** La sección que guarda una tabla; null si cada aplicación tiene la suya, como los ajustes. */
    fun duena(tabla: String): Seccion? = duenas[tabla]
}
