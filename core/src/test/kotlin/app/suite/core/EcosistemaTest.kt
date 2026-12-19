package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Varias aplicaciones en la misma máquina, hablando como en un móvil pero sin Android por medio. */
class EcosistemaTest {
    private class Movil {
        val apps = LinkedHashMap<Seccion, Suite>()
        val correos = ArrayList<Pair<JSONObject, List<ByteArray>>>()
        val llamadas = ArrayList<String>()
        val abiertas = ArrayList<String>()
        var sinRed = false
        var sinContestar: Seccion? = null
        /** Dormidas: no reciben nada hasta que se las despierta con el paso que aquí se dice (99: no hay manera). */
        val dormidas = HashMap<Seccion, Int>()
        val despertadas = ArrayList<String>()
        private val raiz = Files.createTempDirectory("eco").toFile()

        fun instalar(vararg ss: Seccion) = ss.forEach { s ->
            val red = object : Vecinos() {
                override fun instaladas() = apps.keys - s
                override fun sello(a: Seccion) = "1-${System.identityHashCode(apps[a])}"
                override fun enviar(a: Seccion, orden: String, datos: JSONObject): JSONObject {
                    if (a in dormidas) throw SinContestar("${a.titulo} no contesta. Ábrela una vez y vuelve a intentarlo.")
                    llamadas += "$s>$a:$orden"
                    if (a == sinContestar) throw ErrorHerramienta("${a.titulo} no contesta.")
                    // Como en Android: lo que viaja es texto, en otro hilo.
                    var r = ""
                    val d = datos.toString()
                    Thread { r = responder(a, orden, JSONObject(d)).toString() }.apply { start(); join(20_000) }
                    return JSONObject(r)
                }
                override fun archivo(a: Seccion, nombre: String): InputStream = apps[a]!!.puente.archivo(nombre).inputStream()
                override fun despertar(a: Seccion, paso: Int): Boolean {
                    despertadas += "$a $paso"
                    if (paso >= (dormidas[a] ?: 0)) dormidas.remove(a)
                    return paso < 2
                }
                override fun traerDelante(a: Seccion) { abiertas += "$a ${apps[a]!!.pedido}" }
            }
            apps[s] = Suite(File(raiz, s.id), "2.0.0", PlataformaPrueba(), setOf(s), red)
            apps.values.forEach { v -> v.vecinos.alCambiar.forEach { it(s) } }
        }
        private fun responder(a: Seccion, orden: String, d: JSONObject): JSONObject {
            if (a == Seccion.CORREO && orden == "ejecutar" && d.texto("nombre") == "correo_enviar") {
                if (!d.optBoolean("confirmada")) return JSONObject().put("error", "sin confirmar")
                if (sinRed) return JSONObject().put("error", "No hay conexión.")
                val m = d.getJSONObject("datos")
                correos += m to m.texto("adjuntos").split('|').map { apps[a]!!.archivo(it).readBytes() }
                return JSONObject().put("r", JSONObject().put("hecho", "Enviado"))
            }
            return apps[a]!!.puente.atender(orden, d)
        }
        fun quitar(s: Seccion) { apps.remove(s); apps.values.forEach { v -> v.vecinos.alCambiar.forEach { it(s) } } }
        operator fun get(s: Seccion) = apps[s]!!

        /** Usa una herramienta como el asistente, aceptando o no lo que pregunte. Devuelve el resultado y lo preguntado. */
        fun agente(nombre: String, vararg p: Pair<String, Any>, acepta: Boolean = true): Pair<Any, List<String>> {
            val s = this[Seccion.ASISTENTE]; s.descubrir()
            val vistos = ArrayList<String>()
            val f: () -> Unit = { s.pendientes.forEach { vistos += it.resumen; it.responder(acepta) } }
            s.alCambiarPendientes += f
            try { return s.nucleo.ejecutar(Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR }), nombre, JSONObject().also { o -> p.forEach { (k, v) -> o.put(k, v) } }) to vistos } finally { s.alCambiarPendientes -= f }
        }
    }

    private fun contacto(m: Movil, vararg p: Pair<String, Any>) = m[Seccion.CONTACTOS].guardar(Tablas.contactos, JSONObject().also { o -> p.forEach { (k, v) -> o.put(k, v) } })
    private fun lineas(vararg l: JSONObject) = JSONArray(l.toList())
    private fun linea(c: String, n: String, p: String? = null) = JSONObject().put("concepto", c).put("cantidad", n).also { if (p != null) it.put("precio", p) }

    @Test fun `del contacto a la factura en el correo`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.INVENTARIO, Seccion.CORREO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz", "telefonos" to JSONArray(listOf("móvil: 600 111 222")), "correos" to JSONArray(listOf("ana@ejemplo.es")), "direccion" to "Calle Mayor 1")
        contacto(m, "nombre" to "Luis", "correos" to JSONArray(listOf("luis@ejemplo.es")))
        val art = m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Reja forjada").put("precio", "250").put("iva", "21"))
        m[Seccion.INVENTARIO].gestion.mover(art, Dec(5), "2026-12-01", "Entrada")

        val p = m.agente("facturacion_preparar", "cliente" to "ana ruiz", "lineas" to lineas(linea("reja", "2"), linea("Montaje", "1", "80"))).first as JSONObject
        assertEquals("701.80", p.getString("total")); assertEquals("ana@ejemplo.es", p.getString("correo")); assertTrue(p.getBoolean("cliente_nuevo"))
        assertEquals("NIF", p.getJSONArray("faltan").getString(0))
        assertTrue(p.getString("pdf").startsWith("facturacion/"))

        val id = p.getString("id")
        assertFailsWith<ErrorHerramienta> { m.agente("facturacion_enviar", "id" to id, acepta = false) }
        assertEquals("borrador", m[Seccion.FACTURACION].almacen.leer("ventas", id)!!.getString("estado")); assertTrue(m.correos.isEmpty())

        val (r, preguntas) = m.agente("facturacion_enviar", "id" to id)
        assertEquals(1, preguntas.size, "se pregunta una sola vez")
        for (x in listOf("2 × Reja forjada", "500,00 €", "Total 701,80 €", "ana@ejemplo.es", "Adjunto".lowercase(), "falta NIF")) assertTrue(x in preguntas[0], "$x no está en:\n${preguntas[0]}")
        val numero = (r as JSONObject).getString("numero")
        val (correo, adjuntos) = m.correos.single()
        assertEquals("ana@ejemplo.es", correo.getString("para")); assertTrue(numero in correo.getString("asunto")); assertTrue(numero in preguntas[0])
        assertEquals(listOf("Factura $numero.pdf"), m[Seccion.FACTURACION].documentos.list()!!.toList(), "no queda el borrador")
        assertEquals("%PDF", adjuntos.single().decodeToString(0, 4))
        assertEquals("ana@ejemplo.es", m[Seccion.FACTURACION].almacen.leer("ventas", id)!!.getJSONObject("enviado").getString("para"))
        assertEquals(Dec(3), m[Seccion.INVENTARIO].gestion.existencias()[art])
        assertTrue(m[Seccion.FACTURACION].gestion.alterados().isEmpty())

        // La siguiente ya encuentra al cliente, y no lo duplica.
        assertFalse((m.agente("facturacion_preparar", "cliente" to "Ana Ruiz", "lineas" to lineas(linea("Montaje", "1", "80"))).first as JSONObject).getBoolean("cliente_nuevo"))
        assertEquals(1, m[Seccion.FACTURACION].almacen.listar("clientes").size)
    }

    @Test fun `si el correo falla no se emite dos veces`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.CORREO) }
        contacto(m, "nombre" to "Ana", "correos" to JSONArray(listOf("ana@ejemplo.es")))
        val id = (m.agente("facturacion_preparar", "cliente" to "Ana", "lineas" to lineas(linea("Reja", "1", "100"))).first as JSONObject).getString("id")
        (m[Seccion.CORREO].plataforma as PlataformaPrueba).falta = "añade tu cuenta"
        assertTrue("su propia cuenta" in assertFailsWith<ErrorHerramienta> { m.agente("facturacion_enviar", "id" to id) }.message!!)
        assertEquals("borrador", m[Seccion.FACTURACION].almacen.leer("ventas", id)!!.getString("estado"), "sin correo no se emite")
        (m[Seccion.CORREO].plataforma as PlataformaPrueba).falta = null
        m.sinRed = true
        val e = assertFailsWith<ErrorHerramienta> { m.agente("facturacion_enviar", "id" to id) }
        assertTrue("ya tiene su número" in e.message!! && "No hay conexión" in e.message!!)
        m.sinRed = false
        m.agente("facturacion_enviar", "id" to id)
        assertEquals(1, m.correos.size); assertEquals(1, m[Seccion.FACTURACION].almacen.listar("ventas").size)
        assertTrue("F-${LocalDate.now().year}-0001" in m.correos[0].first.getString("asunto"))
    }

    @Test fun `pregunta cuando hay dudas en vez de elegir`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz"); contacto(m, "nombre" to "Ana", "apellidos" to "Gil")
        fun falla(c: String, l: JSONArray = lineas(linea("Reja", "1", "1"))) = assertFailsWith<ErrorHerramienta> { m.agente("facturacion_preparar", "cliente" to c, "lineas" to l) }.message!!
        assertTrue("Ana Ruiz" in falla("ana") && "Ana Gil" in falla("ana"))
        assertTrue("No encuentro" in falla("Pedro"))
        assertTrue("Falta el precio" in falla("ana ruiz", lineas(linea("Reja", "1"))))
        assertTrue(m[Seccion.FACTURACION].almacen.listar("clientes").isEmpty(), "no queda un cliente a medias")
        val id = (m.agente("facturacion_preparar", "cliente" to "ana gil", "lineas" to lineas(linea("Reja", "1", "1"))).first as JSONObject).getString("id")
        assertTrue("Correo" in assertFailsWith<ErrorHerramienta> { m.agente("facturacion_enviar", "id" to id) }.message!!)
    }

    @Test fun `despierta a la que no contesta y sigue con el trabajo`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.INVENTARIO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz")
        // Contactos se despierta a la primera; Inventario necesita que se la abra, que es el segundo paso.
        m.dormidas[Seccion.CONTACTOS] = 0; m.dormidas[Seccion.INVENTARIO] = 1
        val (r, _) = m.agente("contactos_buscar", "texto" to "Ana")
        assertTrue("Ruiz" in r.toString(), r.toString())
        assertEquals("2.0.0", m[Seccion.ASISTENTE].vecinos.pedir(Seccion.INVENTARIO, "estado").getString("version"))
        assertTrue("CONTACTOS 0" in m.despertadas && "INVENTARIO 0" in m.despertadas && "INVENTARIO 1" in m.despertadas, m.despertadas.toString())
        assertTrue(m.dormidas.isEmpty())
        // La orden solo llega una vez a la aplicación: lo que se repite es el intento que no llegó.
        assertEquals(1, m.llamadas.count { it.endsWith(">CONTACTOS:ejecutar") })
    }

    @Test fun `si no hay manera de despertarla lo dice y lo demas sigue`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.INVENTARIO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz")
        m[Seccion.ASISTENTE].descubrir()
        m.dormidas[Seccion.INVENTARIO] = 99
        val e = assertFailsWith<SinContestar> { m[Seccion.ASISTENTE].vecinos.pedir(Seccion.INVENTARIO, "estado") }
        assertTrue("Inventario no contesta" in e.message!!, e.message)
        assertEquals(listOf("INVENTARIO 0", "INVENTARIO 1", "INVENTARIO 2"), m.despertadas) // prueba todo lo que hay y para
        assertTrue("Ruiz" in m.agente("contactos_buscar", "texto" to "Ana").first.toString())
    }

    @Test fun `las existencias se descuentan una vez aunque Inventario no conteste`() {
        val m = Movil().apply { instalar(Seccion.FACTURACION, Seccion.INVENTARIO) }
        val f = m[Seccion.FACTURACION]; val inv = m[Seccion.INVENTARIO]
        val art = inv.guardar(Tablas.articulos, JSONObject().put("nombre", "Pletina"))
        val c = f.guardar(Tablas.clientes, JSONObject().put("nombre", "Ana"))
        fun emitir() = f.gestion.emitir(f.guardar(Tablas.ventas, JSONObject().put("tipo", "Factura").put("cliente", c).put("fecha", "2026-12-19").put("lineas", lineas(linea("Pletina", "4", "2").put("articulo", art)))))
        m.sinContestar = Seccion.INVENTARIO
        emitir()
        assertEquals(1, f.almacen.porEntregar()); assertNull(inv.gestion.existencias()[art])
        m.sinContestar = null
        f.almacen.repartir(); f.almacen.repartir()
        assertEquals(0, f.almacen.porEntregar()); assertEquals(Dec(-4), inv.gestion.existencias()[art])
        inv.almacen.recibir("x", "movimientos", JSONObject().put("articulo", art).put("cantidad", "-1")); inv.almacen.recibir("x", "movimientos", JSONObject().put("articulo", art).put("cantidad", "-1"))
        assertEquals(Dec(-5), inv.gestion.existencias()[art])
    }

    @Test fun `cada una guarda lo suyo y los ids no se repiten entre instalaciones`() {
        val m = Movil().apply { instalar(Seccion.PROVEEDORES, Seccion.INVENTARIO, Seccion.FISCAL) }
        val art = m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Pletina"))
        assertTrue(Regex("[a-z]{3}1").matches(art))
        val pr = m[Seccion.PROVEEDORES].guardar(Tablas.proveedores, JSONObject().put("nombre", "Hierros"))
        // Desde Inventario se apunta un precio, que se guarda en Proveedores.
        m[Seccion.INVENTARIO].guardar(Tablas.precios, JSONObject().put("proveedor", pr).put("articulo", art).put("precio", "3").put("fecha", "2026-12-01"))
        assertEquals(1, m[Seccion.PROVEEDORES].almacen.listar("precios").size)
        assertEquals("Hierros", m[Seccion.INVENTARIO].gestion.comparar(art).single().getString("proveedor_nombre"))
        assertFailsWith<ErrorHerramienta> { m[Seccion.INVENTARIO].borrar(Tablas.articulos, art) }
        assertFailsWith<ErrorHerramienta> { m[Seccion.PROVEEDORES].guardar(Tablas.precios, JSONObject().put("proveedor", pr).put("articulo", "zzz9").put("precio", "3").put("fecha", "2026-12-01")) }
        assertFailsWith<ErrorHerramienta> { m[Seccion.FISCAL].vecinos.pedir(Seccion.PROVEEDORES, "tabla", JSONObject().put("tabla", "cuentas")) }

        m[Seccion.PROVEEDORES].guardar(Tablas.compras, JSONObject().put("proveedor", pr).put("numero", "1").put("fecha", "2026-11-03").put("base", "100").put("iva", "21"))
        val b = m[Seccion.FISCAL].fiscal.borrador("303", 2026, 4, "Bizkaia")
        assertEquals(Dec("-21.00"), b.resultado); assertTrue("INCOMPLETO" in b.nota && "Facturación" in b.nota)
        assertFailsWith<ErrorHerramienta> { m[Seccion.FISCAL].fiscal.libro(true, 2026) }
    }

    @Test fun `Agente ofrece solo lo que hay instalado`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.TELEFONO, Seccion.DOCUMENTOS) }
        val a = m[Seccion.ASISTENTE]; a.descubrir()
        val todo = Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR })
        fun hay(n: String) = a.nucleo.visiblesPara(todo).any { it.nombre == n }
        assertTrue(hay("documentos_crear") && hay("asistente_recordar") && !hay("facturacion_enviar"))
        m.instalar(Seccion.FACTURACION); assertTrue(hay("facturacion_enviar"))
        m.llamadas.clear(); a.descubrir(); assertTrue(m.llamadas.isEmpty(), "no vuelve a preguntar lo que ya sabe")
        // Una tabla que no ha cambiado no vuelve a viajar.
        val f = m[Seccion.FACTURACION]; f.guardar(Tablas.clientes, JSONObject().put("nombre", "Ana"))
        val v = a.vecinos.pedir(Seccion.FACTURACION, "tabla", JSONObject().put("tabla", "clientes")); assertEquals(1, v.getJSONArray("filas").length())
        assertFalse(a.vecinos.pedir(Seccion.FACTURACION, "tabla", JSONObject().put("tabla", "clientes").put("version", v.getString("version"))).has("filas"))
        f.guardar(Tablas.clientes, JSONObject().put("nombre", "Luis")); assertEquals(2, a.vecinos.pedir(Seccion.FACTURACION, "tabla", JSONObject().put("tabla", "clientes").put("version", v.getString("version"))).getJSONArray("filas").length())
        m.quitar(Seccion.DOCUMENTOS); assertFalse(hay("documentos_crear"))
        // Una app nunca hace algo delicado sin que conste que se ha aceptado.
        assertTrue("aceptar" in assertFailsWith<ErrorHerramienta> { a.vecinos.pedir(Seccion.FACTURACION, "ejecutar", JSONObject().put("nombre", "facturacion_emitir").put("datos", JSONObject().put("id", "1"))) }.message!!)
    }

    @Test fun `los archivos pasan de una a otra`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.DOCUMENTOS, Seccion.FACTURACION, Seccion.CORREO) }
        val f = m[Seccion.FACTURACION].escribir("Nota.txt", "hola".toByteArray())
        assertEquals("facturacion/Nota.txt", m[Seccion.FACTURACION].ref(f))
        assertTrue("facturacion/Nota.txt" in m.agente("documentos_lista").first.toString().replace("\\/", "/"))
        assertEquals("hola", (m.agente("documentos_leer", "nombre" to "Nota.txt").first as JSONObject).getString("texto"))
        m.agente("documentos_editar", "nombre" to "facturacion/Nota.txt", "donde" to "fin", "texto" to "adios")
        assertEquals("hola", f.readText(), "se edita una copia, no el original"); assertTrue("adios" in File(m[Seccion.DOCUMENTOS].documentos, "Nota.txt").readText())
        assertFailsWith<ErrorHerramienta> { m[Seccion.CORREO].archivo("Nota.txt") } // ahora está en dos sitios
        assertFailsWith<ErrorHerramienta> { m[Seccion.CORREO].archivo("facturacion/../../datos/datos.jsonl") }
    }

    @Test fun `una copia lleva todas las aplicaciones y se reparte al recuperarla`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.FACTURACION, Seccion.NOMINAS) }
        m[Seccion.FACTURACION].guardar(Tablas.clientes, JSONObject().put("nombre", "Ana"))
        m[Seccion.NOMINAS].guardar(Tablas.empleados, JSONObject().put("nombre", "Eva").put("apellidos", "Gil").put("bruto", "20000").put("irpf", "10").put("alta", "2025-01-01"))
        m[Seccion.ASISTENTE].secretaria.recordar("Le gusta el café")
        m[Seccion.FACTURACION].empresa = JSONObject().put("nombre", "Forja Muro"); Thread.sleep(300)
        assertEquals("Forja Muro", m[Seccion.NOMINAS].empresa.getString("nombre"))
        val copia = m[Seccion.ASISTENTE].copia("una clave larga")

        val n = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.FACTURACION) }
        n[Seccion.FACTURACION].guardar(Tablas.clientes, JSONObject().put("nombre", "Otro"))
        assertEquals(listOf(Seccion.NOMINAS), n[Seccion.ASISTENTE].restaurar(copia, "una clave larga"))
        assertEquals("Ana", n[Seccion.FACTURACION].almacen.listar("clientes").single().getString("nombre"))
        assertTrue(n[Seccion.ASISTENTE].secretaria.recuerdos().size == 1 && n[Seccion.ASISTENTE].almacen.listar("clientes").size == 1)
        assertEquals("Forja Muro", n[Seccion.FACTURACION].empresa.getString("nombre"))
        m.sinContestar = Seccion.NOMINAS
        assertFailsWith<ErrorHerramienta> { m[Seccion.ASISTENTE].copia("una clave larga") }
    }

    @Test fun `entiende a un modelo pequeno que escribe mal los datos`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.INVENTARIO, Seccion.CORREO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz", "correos" to JSONArray(listOf("ana@ejemplo.es")))
        m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Reja forjada").put("precio", "250"))
        val s = m[Seccion.ASISTENTE]; s.descubrir()
        s.alCambiarPendientes += { s.pendientes.forEach { it.responder(true) } }
        // Respuestas reales de Gemma 4 E2B en el emulador: comillas sin cerrar, huecos y otros nombres.
        val dice = ArrayDeque(listOf(
            """{"herramienta":"facturacion_preparar","datos":{"cliente":"Ana Ruiz","tipo":"factura","fecha":"2026-12-19","vence":"[Fecha a definir]","nota":"1 reja forjada","lineas":[{"descripcion":"1 reja forjada","cantidad":1,"precio":"[Precio a definir]}]}<tool_call|>""",
            """{"herramienta":"facturacion_preparar","datos":{"cliente":"Ana Ruiz","lineas":[{"descripcion":"2 rejas forjadas","cantidad":2,"precio":"[Precio a definir]"}]}}<tool_call|>""",
        ))
        var visto = ""
        val modelo = ModeloTexto { i, t -> visto = i; dice.removeFirstOrNull() ?: if ("enviada" in t) """{"respuesta":"Hecho."}""" else """{"herramienta":"facturacion_enviar","datos":{"id":"${Regex("\"id\":\"(\\w+)\"").find(t)!!.groupValues[1]}"}}""" }
        val r = Asistente(s.nucleo, Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR }), modelo, 10).preguntar("Necesito que Ana Ruiz reciba una factura de 2 rejas, mándasela por correo")
        assertEquals("Hecho.", r); assertTrue("encargo" in visto && "lineas" !in visto, visto)
        val v = m[Seccion.FACTURACION].almacen.listar("ventas").first { it.texto("estado") == "emitido" }
        assertEquals("Reja forjada", v.getJSONArray("lineas").getJSONObject(0).getString("concepto")); assertEquals(Dec("605.00"), Gestion.totales(v).total)
        assertEquals(1, m.correos.size)
    }

    @Test fun `entiende el encargo con las palabras de la persona`() {
        val inventario = setOf("reja", "rejas", "reja forjada", "rejas forjadas")
        fun l(t: String, c: String = "Ana Ruiz") = Encargo.lineas(t, c) { it.lowercase() in inventario }.objetos().map { "${it.texto("cantidad")}|${it.texto("concepto")}|${it.texto("precio")}" }
        assertEquals(listOf("1|Reja forjada|"), l("1 reja forjada"))
        assertEquals(listOf("2|Rejas|"), l("dos rejas"))
        assertEquals(listOf("2|Rejas|", "1|Montaje|80"), l("2 rejas y un montaje de 80 euros"))
        assertEquals(listOf("2|Rejas|", "1|Montaje|80"), l("2 rejas y montaje a 80 euros"))
        assertEquals(listOf("2|Rejas|", "1|Montaje|80"), l("Manda a Ana Ruiz una factura por 2 rejas y un montaje de 80 euros"))
        assertEquals(listOf("3|Rejas forjadas|"), l("Factura a Ana Ruiz 3 rejas forjadas y envíasela por correo"))
        assertEquals(listOf("1|Reja forjada|"), l("Prepara y envía a Ana una factura de una reja forjada", "Ana"))
        assertEquals(listOf("2|Rejas|"), l("Hazle una factura a Ana de dos rejas y mándasela")); assertEquals(listOf("2|Rejas|"), l("hazle una factura a ana de dos rejas", "Ana Ruiz"))
        assertEquals(listOf("1|Reja forjada|"), l("haz una factura a ana ruiz de 1 reja forjada y mandasela por correo", "Ruiz, Ana"))
        assertEquals(listOf("1|Puerta y marco|300"), l("puerta y marco a 300 €"))
        assertEquals(listOf("1|Barandilla|1250"), l("una barandilla de 1.250 euros más IVA"))
        assertEquals(listOf("1|Barandilla|100"), l("una barandilla a 121 euros iva incluido"))
        assertEquals(listOf("2|Puertas|250"), l("2 puertas por 500 euros")); assertEquals(listOf("2|Puertas|500"), l("2 puertas a 500 euros cada una"))
        assertEquals(listOf("3|Horas de montaje|30.5", "1|Desplazamiento|20"), l("3 horas de montaje a 30,50 euros, 1 desplazamiento 20€"))
        assertFailsWith<ErrorHerramienta> { l("  ") }
        assertEquals("Ana Ruiz", Encargo.cliente("Haz una factura a Ana Ruiz de 1 reja forjada y mandasela")); assertEquals("Ana", Encargo.cliente("Prepara y envia a Ana una factura de una reja forjada"))
        assertEquals("Ana Ruiz", Encargo.cliente("Factura a Ana Ruiz 3 rejas forjadas")); assertEquals("Ana Ruiz", Encargo.cliente("Manda a Ana Ruiz una factura por 2 rejas")); assertNull(Encargo.cliente("qué facturas hay sin cobrar"))
    }

    @Test fun `un encargo dicho entero se hace sin esperar al modelo`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.INVENTARIO, Seccion.CORREO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz", "correos" to JSONArray(listOf("ana@ejemplo.es")))
        m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Reja forjada").put("precio", "250"))
        val s = m[Seccion.ASISTENTE]; s.descubrir()
        var veces = 0; var acepta = true; val vistos = ArrayList<String>()
        s.alCambiarPendientes += { s.pendientes.forEach { vistos += it.resumen; it.responder(acepta) } }
        val usadas = ArrayList<String>()
        val a = Asistente(s.nucleo, Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR }), ModeloTexto { _, _ -> veces++; "Eso lo miro yo." }, 10)
        val r = a.preguntar("Hazle una factura a Ana de dos rejas y un montaje de 80 euros y mándasela") { usadas += it }
        assertTrue(r.startsWith("Factura F-") && "ana@ejemplo.es" in r && "701,80" in r, r)
        assertEquals(0, veces); assertEquals(1, m.correos.size); assertEquals(1, vistos.size); assertEquals(listOf("facturacion_preparar", "facturacion_enviar"), usadas)
        acepta = false
        val r2 = a.preguntar("Manda a Ana Ruiz un presupuesto por 3 rejas"); assertTrue("No se ha mandado" in r2 && "Presupuesto" in r2, r2); assertEquals(1, m.correos.size)
        val r3 = a.preguntar("Prepara una factura a Ana Ruiz de una reja"); assertTrue(r3.startsWith("Listo") && "302,50" in r3, r3); assertEquals(0, veces)
        // Lo que no está claro lo resuelve el modelo, con el aviso delante.
        assertEquals("Eso lo miro yo.", a.preguntar("Hazle una factura a Pedro de una reja")); assertEquals(1, veces)
        assertTrue(a.mensajes.any { "No encuentro" in it.texto("content") })
        // Una factura que ya existe no es un encargo nuevo.
        a.preguntar("Manda a Ana la factura F-2026-0001"); assertEquals(2, veces); assertEquals(3, m[Seccion.FACTURACION].almacen.listar("ventas").size)
        // Con un modelo de internet, que no puede ver Facturación, no hay atajo.
        val nube = Asistente(s.nucleo, Agente("n", "", false, Seccion.entries.associateWith { Riesgo.CONFIRMAR }), ModeloTexto { _, _ -> "No puedo." }, 10)
        assertEquals("No puedo.", nube.preguntar("Hazle una factura a Ana de dos rejas")); assertEquals(3, m[Seccion.FACTURACION].almacen.listar("ventas").size)
    }

    @Test fun `si pregunta sin haberlo intentado se le pide que use la herramienta`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.INVENTARIO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz")
        m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Reja forjada").put("precio", "250"))
        val s = m[Seccion.ASISTENTE]; s.descubrir()
        val jefe = Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR })
        var veces = 0
        val a = Asistente(s.nucleo, jefe, ModeloTexto { _, t -> veces++; when { "Resultado" in t -> "Preparada."; "No me preguntes" in t -> """{"herramienta":"facturacion_preparar","datos":{"cliente":"Ana Ruiz","encargo":"dos rejas"}}"""; else -> "¿Cuál es el precio de las dos rejas?" } }, 10)
        assertEquals("Preparada.", a.preguntar("Necesito una factura de dos rejas para la clienta Ana Ruiz")); assertEquals(3, veces)
        assertEquals("605.00", Gestion.totales(m[Seccion.FACTURACION].almacen.listar("ventas").single()).total.toPlainString())
        assertFalse(a.mensajes.any { "No me preguntes" in it.texto("content") }, "no queda en la conversación")
        // Si insiste, o si no es un encargo, la pregunta llega a la persona.
        assertEquals("¿Qué?", Asistente(s.nucleo, jefe, ModeloTexto { _, _ -> "¿Qué?" }, 10).preguntar("Necesito una factura de dos rejas para la clienta Ana Ruiz"))
        veces = 0; Asistente(s.nucleo, jefe, ModeloTexto { _, _ -> veces++; "¿Qué?" }, 10).preguntar("qué facturas hay sin cobrar"); assertEquals(1, veces)
    }

    @Test fun `no deja pasar precios ni cantidades inventados`() {
        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.CONTACTOS, Seccion.FACTURACION, Seccion.INVENTARIO, Seccion.CORREO) }
        contacto(m, "nombre" to "Ana", "apellidos" to "Ruiz", "correos" to JSONArray(listOf("ana@ejemplo.es")))
        m[Seccion.INVENTARIO].guardar(Tablas.articulos, JSONObject().put("nombre", "Reja forjada").put("precio", "250"))
        fun total(vararg p: Pair<String, Any>) = (m.agente("facturacion_preparar", "cliente" to "Ana Ruiz", *p).first as JSONObject).getString("total")
        assertEquals("302.50", total("lineas" to lineas(linea("reja forjada", "1", "0"))), "un 0 es un hueco, no un precio")
        assertEquals("605.00", total("encargo" to "dos rejas", "lineas" to lineas(linea("reja", "10", "1"))), "mandan las palabras de la persona")
        assertEquals("701.80", total("encargo" to "2 rejas y un montaje de 80 euros")); assertEquals("907.50", total("lineas" to "3 rejas forjadas"))
        assertTrue("Falta el precio" in assertFailsWith<ErrorHerramienta> { total("encargo" to "un portón") }.message!!)
        assertEquals("302.50", total("encargo" to "una reja", "fecha" to "hoy", "vence" to "a definir"))
        assertTrue("no pongas fecha" in assertFailsWith<ErrorHerramienta> { total("encargo" to "una reja", "fecha" to "19 dic") }.message!!)
        assertTrue("ya existe" in assertFailsWith<ErrorHerramienta> { m.agente("facturacion_clientes_guardar", "nombre" to "ana ruiz") }.message!!)
        assertEquals(1, m[Seccion.FACTURACION].almacen.listar("clientes").size)
    }

    @Test fun `una copia de la version 1 se reparte y no vacia lo que no trae`() {
        val d = Files.createTempDirectory("v1").toFile()
        val v1 = Suite(d, "1.0.0", PlataformaPrueba())
        v1.empresa = JSONObject().put("nombre", "Forja Muro"); v1.general = JSONObject().put("territorio", "Bizkaia").put("ia", "http")
        val c = v1.guardar(Tablas.clientes, JSONObject().put("nombre", "Ana")); val a = v1.guardar(Tablas.articulos, JSONObject().put("nombre", "Reja").put("precio", "250"))
        v1.gestion.emitir(v1.guardar(Tablas.ventas, JSONObject().put("tipo", "Factura").put("cliente", c).put("fecha", "2026-12-01").put("lineas", lineas(linea("Reja", "2", "250").put("articulo", a)))))
        v1.guardar(Tablas.rutinas, JSONObject().put("nombre", "Resumen").put("peticion", "Resume").put("hora", "08:00"))
        val copia = v1.copia("una clave larga")

        val m = Movil().apply { instalar(Seccion.ASISTENTE, Seccion.FACTURACION, Seccion.INVENTARIO, Seccion.FISCAL, Seccion.NOMINAS) }
        m[Seccion.NOMINAS].guardar(Tablas.empleados, JSONObject().put("nombre", "Eva").put("apellidos", "Gil").put("bruto", "20000").put("irpf", "10").put("alta", "2025-01-01"))
        assertTrue(m[Seccion.ASISTENTE].restaurar(copia, "una clave larga").isEmpty())
        assertEquals(1, m[Seccion.NOMINAS].almacen.listar("empleados").size, "lo que la copia no trae no se borra")
        assertEquals("Bizkaia", m[Seccion.FISCAL].territorio); assertEquals("Forja Muro", m[Seccion.NOMINAS].empresa.getString("nombre"))
        assertEquals(Dec(-2), m[Seccion.INVENTARIO].gestion.existencias()[a]); assertTrue(m[Seccion.FACTURACION].gestion.alterados().isEmpty())
        assertEquals("F-2026-0002", m[Seccion.FACTURACION].gestion.proximo(JSONObject().put("tipo", "Factura").put("fecha", "2026-12-19")))
        assertEquals(1, m[Seccion.ASISTENTE].almacen.listar("rutinas").size)
        assertTrue(m[Seccion.FACTURACION].guardar(Tablas.clientes, JSONObject().put("nombre", "Luis")) != c)
    }

    @Test fun `el asistente ve las herramientas que encadenan el trabajo`() {
        val m = Movil().apply { instalar(*Seccion.entries.toTypedArray()) }
        val s = m[Seccion.ASISTENTE]; s.descubrir()
        val todas = s.nucleo.visiblesPara(Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR }))
        for (t in listOf("Hazle una factura a Ana por una reja y mándasela por correo", "factura a Ana dos rejas a 250 euros y envíasela")) {
            val l = Asistente.elegir(t, emptyList(), todas, 10).map { it.nombre }
            assertTrue("facturacion_preparar" in l && "facturacion_enviar" in l, "$t: $l")
        }
    }
}

class PlataformaPrueba : Plataforma {
    var falta: String? = null
    override fun falta() = falta
    override val nombre = "Prueba"
    override val secretos = object : Secretos { val m = HashMap<String, String>(); override fun leer(k: String) = m[k]; override fun guardar(k: String, v: String?) { if (v == null) m.remove(k) else m[k] = v } }
    override val imagenes = object : Imagenes { override fun leer(f: File) = Imagen(1, 1, intArrayOf(0)); override fun escribir(i: Imagen, f: File) = f.writeText("") }
    override val telefono = object : Telefono { override fun registro(limite: Int) = emptyList<JSONObject>(); override fun llamar(numero: String) {}; override fun mensaje(numero: String, texto: String) {} }
    override fun abrir(f: File) {}
    override fun abrirWeb(url: String) {}
}
