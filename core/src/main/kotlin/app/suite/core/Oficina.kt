package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Trabajos de oficina que pasan por varias secciones, o por varias aplicaciones, y que el agente pide de una vez. */
class Oficina(private val s: Suite, private val usar: (Seccion, String, JSONObject) -> Any) {
    /** La única ficha que coincide. Si hay varias y ninguna se llama exactamente así, las enseña para que elijan. */
    private fun una(t: Tabla, texto: String): JSONObject? {
        val l = s.buscar(t, texto)
        if (l.size <= 1) return l.firstOrNull()
        l.filter { Formato.llano(t.titulo(it)) == Formato.llano(texto) }.singleOrNull()?.let { return it }
        throw ErrorHerramienta("Hay varios ${t.plural} que coinciden con «$texto»: ${l.take(6).joinToString { "${t.titulo(it)} (${t.resumen(it)}${if (t.id == "clientes") ", id ${it.texto("id")}" else ""})" }}. Pregunta cuál es.")
    }

    fun clienteDe(contacto: JSONObject): JSONObject {
        val persona = Tablas.contactos.titulo(contacto)
        val empresa = contacto.texto("empresa")
        fun primero(k: String) = contacto.textos(k).firstOrNull()?.let { Contactos.partes(it).second }.orEmpty()
        return JSONObject().put("nombre", empresa.ifEmpty { persona }).put("persona", if (empresa.isEmpty()) "" else persona)
            .put("telefono", primero("telefonos")).put("correo", primero("correos").takeIf { Formato.errorCorreo(it) == null }.orEmpty()).put("direccion", contacto.texto("direccion"))
    }

    fun preparar(a: JSONObject, fecha: String): JSONObject {
        val quien = a.texto("cliente").trim().removePrefix("a ")
        if (quien.isEmpty()) throw ErrorHerramienta("Di para quién es.")
        // Primero las líneas: si algo falla, que no quede un cliente creado a medias.
        // Las palabras de la persona mandan sobre las líneas que haya escrito el modelo.
        val encargo = a.texto("encargo").ifBlank { a.opt("lineas") as? String ?: "" }
        val lineas = lineas(if (encargo.isNotBlank()) Encargo.lineas(encargo, quien) { runCatching { s.alcanza(Seccion.INVENTARIO) && articulo(it) != null }.getOrDefault(true) }
            else a.optJSONArray("lineas")?.takeIf { it.length() > 0 } ?: throw ErrorHerramienta("Falta decir qué se factura, en encargo."))
        var nuevo = false
        val c = s.almacen.leer("clientes", quien) ?: una(Tablas.clientes, quien) ?: run {
            val k = (if (s.alcanza(Seccion.CONTACTOS)) una(Tablas.contactos, quien) else null)
                ?: throw ErrorHerramienta("No encuentro a «$quien» ${if (s.alcanza(Seccion.CONTACTOS)) "ni en Clientes ni en Contactos" else "en Clientes, y Contactos no está instalada"}. Pide sus datos y créalo con facturacion_clientes_guardar.")
            val datos = clienteDe(k)
            // El contacto puede ser la persona de una empresa que ya es cliente.
            s.buscar(Tablas.clientes, datos.texto("nombre")).find { Formato.llano(it.texto("nombre")) == Formato.llano(datos.texto("nombre")) }
                ?: s.almacen.leer("clientes", s.guardar(Tablas.clientes, datos))!!.also { nuevo = true }
        }
        val id = s.guardar(Tablas.ventas, JSONObject().put("tipo", a.texto("tipo").ifEmpty { "Factura" }).put("cliente", c.texto("id")).put("fecha", fecha)
            .put("lineas", lineas).put("vence", a.texto("vence")).put("nota", a.texto("nota")).put("irpf", c.texto("irpf")))
        val v = s.almacen.leer("ventas", id)!!
        val t = Gestion.totales(v)
        return JSONObject().put("id", id).put("documento", Tablas.ventas.titulo(v)).put("cliente", c.texto("nombre")).put("cliente_id", c.texto("id")).put("cliente_nuevo", nuevo)
            .put("correo", c.texto("correo")).put("base", t.base.toPlainString()).put("iva", t.iva.toPlainString()).put("total", t.total.toPlainString())
            .put("pdf", s.ref(s.pdfVenta(id))).put("faltan", JSONArray(faltan(c))).put("siguiente", "Para emitirla y mandarla por correo usa facturacion_enviar con id $id.")
    }

    /** Completa con el inventario las líneas que no llevan precio. Admite otros nombres habituales para los campos. */
    private fun lineas(l: JSONArray): JSONArray = JSONArray(l.objetos().map { x ->
        val n = JSONObject()
        fun poner(k: String, vararg de: String) { (listOf(k) + de).map(x::texto).firstOrNull(String::isNotBlank)?.let { n.put(k, it.trim()) } }
        poner("concepto", "descripcion", "nombre", "producto", "servicio"); poner("cantidad", "unidades"); poner("precio", "precio_unitario", "importe"); poner("iva"); poner("descuento"); poner("articulo")
        // «2 rejas» con cantidad 2 es una reja, no un artículo que se llame «2 rejas».
        Regex("(\\d+)\\s*(?:x|uds?\\.?|unidades de)?\\s+(.+)").matchEntire(n.texto("concepto"))?.let { m -> if (n.texto("cantidad").let { it.isEmpty() || Formato.numero(it)?.compareTo(Dec(m.groupValues[1])) == 0 }) n.put("cantidad", m.groupValues[1]).put("concepto", m.groupValues[2]) }
        if (n.texto("concepto").isEmpty()) throw ErrorHerramienta("Cada línea necesita un concepto: {\"concepto\":\"…\",\"cantidad\":\"1\",\"precio\":\"…\"}.")
        val precio = n.texto("precio")
        // Un precio de 0 casi siempre es un hueco sin rellenar: se busca el de verdad.
        if (precio.any { it in '1'..'9' }) Formato.numero(precio.replace(Regex("(?i)\\s*euros?"), ""))?.let { n.put("precio", it.toPlainString()) } ?: throw ErrorHerramienta("«$precio» no es un precio.")
        else {
            val art = if (s.alcanza(Seccion.INVENTARIO)) n.texto("articulo").ifEmpty { null }?.let { s.almacen.leer("articulos", it) } ?: articulo(n.texto("concepto")) else null
            if (art == null || art.texto("precio").isEmpty()) throw ErrorHerramienta("Falta el precio de «${n.texto("concepto")}», y no está en Inventario. Pregúntalo.")
            n.put("articulo", art.texto("id")).put("concepto", art.texto("nombre")).put("precio", art.texto("precio"))
            if (n.texto("iva").isBlank() && art.has("iva")) n.put("iva", art.texto("iva"))
        }
        n
    })

    /** El artículo que se parece a lo que se ha dicho, también en plural: «rejas forjadas» es «Reja forjada». */
    private fun articulo(t: String): JSONObject? {
        val c = t.replace(Regex("^(?:metros?|kilos?|kg|m|horas?|unidades)\\s+de\\s+", RegexOption.IGNORE_CASE), "")
        fun sin(fin: String) = c.split(' ').joinToString(" ") { if (it.length > 3 && it.endsWith(fin)) it.dropLast(fin.length) else it }
        return listOf(t, c, sin("s"), sin("es")).distinct().firstNotNullOfOrNull { una(Tablas.articulos, it) }
    }

    private fun faltan(c: JSONObject) = listOf("nif" to "NIF", "direccion" to "dirección", "correo" to "correo").filter { c.texto(it.first).isEmpty() }.map { it.second }

    private class Envio(val v: JSONObject, val cliente: JSONObject, val para: String, val asunto: String, val texto: String, val borrador: Boolean)

    private fun envio(a: JSONObject): Envio {
        val v = s.almacen.leer("ventas", a.texto("id")) ?: throw ErrorHerramienta("No existe ese documento.")
        val c = s.almacen.leer("clientes", v.texto("cliente")) ?: JSONObject()
        s.faltaCorreo()?.let { throw ErrorHerramienta(it) }
        val para = a.texto("para").ifEmpty { c.texto("correo") }
        if (Gestion.totales(v).total.signum() == 0) throw ErrorHerramienta("El total es 0 €. Corrige los precios antes de mandarla.")
        if (para.isEmpty()) throw ErrorHerramienta("${c.texto("nombre")} no tiene correo. Pregúntalo.")
        val tipo = v.texto("tipo").lowercase(); val yo = s.empresa.texto("nombre")
        val borrador = v.optString("estado", "borrador") == "borrador"
        return Envio(v, c, para, a.texto("asunto").ifEmpty { v.texto("tipo") + " " + (if (borrador) s.gestion.proximo(v) else v.texto("numero")) + if (yo.isEmpty()) "" else " de $yo" },
            a.texto("texto").ifEmpty { "Hola:\n\nTe mando ${if (tipo == "factura") "la factura" else "el $tipo"} en el archivo adjunto. Si tienes cualquier duda, dímelo.\n\nUn saludo.${if (yo.isEmpty()) "" else "\n$yo"}" }, borrador)
    }

    /** Todo lo que va a pasar, para aceptarlo de una vez: el documento entero y el correo entero. */
    fun resumenEnvio(a: JSONObject): String {
        val e = envio(a); val t = Gestion.totales(e.v)
        val lineas = e.v.getJSONArray("lineas").objetos().joinToString("\n") { l -> "${l.texto("cantidad").replace('.', ',')} × ${l.texto("concepto")}: ${Formato.euros(Gestion.importe(l))}" }
        val faltan = faltan(e.cliente).filter { it != "correo" }
        return (if (e.borrador) "Emitir y mandar" else "Mandar") + " por correo: ${e.v.texto("tipo").lowercase()} ${if (e.borrador) s.gestion.proximo(e.v) else e.v.texto("numero")}\nCliente: ${e.cliente.texto("nombre")}\nFecha: ${Formato.dia(e.v.texto("fecha"))}\n\n$lineas\n" +
            "Base ${Formato.euros(t.base)}, IVA ${Formato.euros(t.iva)}${if (t.irpf.signum() != 0) ", retención ${Formato.euros(t.irpf)}" else ""}\nTotal ${Formato.euros(t.total)}" +
            (if (faltan.isEmpty()) "" else "\n\nAtención: falta ${faltan.joinToString(" y ")} del cliente.") +
            (if (s.empresa.texto("nombre").isEmpty()) "\n\nAtención: faltan los datos de tu empresa. Escríbelos en Ajustes." else "") +
            "\n\nPara: ${e.para}\nAsunto: ${e.asunto}\n\n${e.texto}"
    }

    fun enviar(a: JSONObject): JSONObject {
        val e = envio(a)
        val v = if (e.borrador) s.gestion.emitir(e.v.texto("id")) else e.v
        val pdf = s.ref(s.pdfVenta(v.texto("id")))
        try {
            usar(Seccion.CORREO, "correo_enviar", JSONObject().put("para", e.para).put("asunto", e.asunto).put("texto", e.texto).put("adjuntos", pdf))
        } catch (x: ErrorHerramienta) {
            throw ErrorHerramienta("${Tablas.ventas.titulo(v)} ya tiene su número, pero el correo no ha salido: ${x.message} Al volver a intentarlo no se emitirá otra vez.")
        }
        s.almacen.guardar("ventas", s.almacen.leer("ventas", v.texto("id"))!!.put("enviado", JSONObject().put("fecha", LocalDate.now().toString()).put("para", e.para)))
        return JSONObject().put("hecho", "${Tablas.ventas.titulo(v)} ${if (v.texto("tipo") == "Factura") "enviada" else "enviado"} a ${e.para}").put("numero", v.texto("numero")).put("archivo", pdf)
    }
}
