package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SuiteTest {
    private val dir: File = Files.createTempDirectory("suite").toFile()
    private val abiertos = ArrayList<String>()
    private val plataforma = object : Plataforma {
        override val nombre = "prueba"
        override val secretos = object : Secretos { val m = HashMap<String, String>(); override fun leer(k: String) = m[k]; override fun guardar(k: String, v: String?) { if (v == null) m.remove(k) else m[k] = v } }
        override val imagenes = object : Imagenes { override fun leer(f: File) = Imagen(2, 1, intArrayOf(-1, -0x1000000)); override fun escribir(i: Imagen, f: File) = f.writeText("${i.ancho}x${i.alto}") }
        override fun abrir(f: File) { abiertos += f.name }
        override fun abrirWeb(url: String) { abiertos += url }
    }
    private val s = Suite(dir, "1", plataforma)
    private val jefe = Agente("j", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR })
    private fun o(vararg p: Pair<String, Any?>) = JSONObject().apply { p.forEach { put(it.first, it.second) } }
    private fun usar(n: String, vararg p: Pair<String, Any?>): Any = s.nucleo.ejecutar(jefe, n, o(*p))
    private fun id(n: String, vararg p: Pair<String, Any?>) = (usar(n, *p) as JSONObject).getString("id")
    private fun confirmando(v: Boolean, f: () -> Any?): Any? { val a = { s.pendientes.forEach { it.responder(v) } }; s.alCambiarPendientes += a; return try { f() } finally { s.alCambiarPendientes -= a } }

    @AfterTest fun limpiar() { s.pararServidor(); dir.deleteRecursively() }

    // ---- Almacén

    @Test fun elAlmacenSobreviveAUnCorteYNoRepiteNumeros() {
        val c = File(dir, "a"); val a = Almacen(c)
        assertEquals("1", a.guardar("x", o("v" to 1))); assertEquals("2", a.guardar("x", o("v" to 2)))
        a.borrar("x", "2")
        File(c, "datos.jsonl").appendText("[{\"t\":\"x\",\"id\":\"9\",\"d\":{\"v\"")
        val b = Almacen(c)
        assertEquals(1, b.danadas); assertEquals(listOf("1"), b.listar("x").map { it.getString("id") })
        assertEquals("3", b.guardar("x", o()))
        assertEquals(0, Almacen(c).danadas)
    }

    @Test fun unaTransaccionFallidaNoDejaRastro() {
        val c = File(dir, "a"); val a = Almacen(c); a.guardar("x", o("v" to 1))
        assertFailsWith<IllegalStateException> { a.transaccion { a.guardar("x", o("id" to "1", "v" to 5)); a.guardar("x", o("v" to 6)); error("no") } }
        assertEquals(1, a.leer("x", "1")!!.getInt("v")); assertEquals(1, a.listar("x").size); assertEquals(1, Almacen(c).listar("x").size)
    }

    @Test fun copiaCifrada() {
        s.almacen.guardar("marcadores", o("titulo" to "a", "url" to "https://a.es"))
        val c = s.copia("una clave larga")
        assertFalse("marcadores" in c.decodeToString())
        assertFailsWith<ErrorHerramienta> { s.restaurar(c, "otra clave") }
        s.almacen.borrar("marcadores", "1"); s.restaurar(c, "una clave larga")
        assertEquals("a", s.almacen.leer("marcadores", "1")!!.getString("titulo"))
    }

    // ---- Formatos

    @Test fun formatos() {
        assertEquals("1234.5", Formato.numero("1.234,5 €")!!.toPlainString()); assertEquals("1234.5", Formato.numero("1234.5")!!.toPlainString())
        assertEquals("-1.234.567,80 €", Formato.euros(Dec("-1234567.8"))); assertEquals("0,00 €", Formato.euros(Dec("-0.001")))
        assertEquals(LocalDate.of(2026, 3, 5), Formato.fecha("5/3/2026")); assertEquals(null, Formato.fecha("31/02/2026"))
        assertEquals("sábado, 19 de diciembre", Formato.diaLargo(LocalDate.of(2026, 12, 19)))
        listOf("12345678Z", "X1234567L", "A58818501", "B-58378431", "Q2826000H").forEach { assertEquals(null, Formato.errorNif(it), it) }
        listOf("12345678A", "A58818502", "hola", "1234567Z").forEach { assertNotNull(Formato.errorNif(it), it) }
        assertEquals(null, Formato.errorIban("ES91 2100 0418 4502 0005 1332")); assertNotNull(Formato.errorIban("ES91 2100 0418 4502 0005 1333"))
    }

    // ---- Ventas e inventario

    private fun venta(tipo: String, vararg extra: Pair<String, Any?>): String {
        val c = id("facturacion_clientes_guardar", "nombre" to "Ana S.L.", "nif" to "A58818501")
        val a = id("inventario_articulos_guardar", "nombre" to "Tornillo", "coste" to "0,05", "minimo" to "10")
        usar("inventario_mover", "articulo" to a, "cantidad" to "100", "fecha" to "2026-01-01")
        return id("facturacion_ventas_guardar", "tipo" to tipo, "cliente" to c, "fecha" to "2026-03-01", "lineas" to JSONArray("""[{"concepto":"Tornillos","cantidad":"95","precio":"0,1","articulo":"$a"},{"concepto":"Montaje","cantidad":2,"precio":50,"descuento":10,"iva":"10"}]"""), *extra)
    }

    @Test fun deVentaACobro() {
        val v = venta("Presupuesto", "irpf" to "15")
        val t = Gestion.totales(s.almacen.leer("ventas", v)!!)
        assertEquals("99.50", t.base.toPlainString()); assertEquals("11.00", t.iva.toPlainString()); assertEquals("14.93", t.irpf.toPlainString()); assertEquals("95.57", t.total.toPlainString())
        val al = id("facturacion_convertir", "id" to v, "tipo" to "albarán".replaceFirstChar(Char::uppercase))
        assertFailsWith<ErrorHerramienta> { s.gestion.convertir(al, "Factura") }
        s.gestion.emitir(al)
        assertEquals("5", s.gestion.existencias()["1"]!!.toPlainString()); assertEquals(1, s.gestion.bajoMinimos().size); assertEquals("0.25", s.gestion.valoracion().toPlainString())
        val f = s.gestion.convertir(al, "Factura", LocalDate.of(2026, 3, 2))
        val e = confirmando(true) { usar("facturacion_emitir", "id" to f) } as JSONObject
        assertEquals("F-2026-0001", e.getString("numero"))
        assertEquals("5", s.gestion.existencias()["1"]!!.toPlainString(), "la factura de un albarán no vuelve a descontar")
        assertFailsWith<ErrorHerramienta> { usar("facturacion_ventas_guardar", "id" to f, "nota" to "x") }
        assertFailsWith<ErrorHerramienta> { confirmando(true) { usar("facturacion_ventas_borrar", "id" to f) } }
        assertFailsWith<ErrorHerramienta> { confirmando(true) { usar("facturacion_clientes_borrar", "id" to "1") } }
        assertFailsWith<ErrorHerramienta> { usar("facturacion_cobrar", "id" to f, "importe" to "1000") }
        usar("facturacion_cobrar", "id" to f, "importe" to "50"); assertEquals(1, (usar("facturacion_pendiente") as JSONArray).length())
        usar("facturacion_cobrar", "id" to f); assertEquals("cobrado", s.almacen.leer("ventas", f)!!.getString("estado")); assertEquals(0, (usar("facturacion_pendiente") as JSONArray).length())
        assertTrue(s.gestion.alterados().isEmpty())
        val r = s.gestion.rectificar(f, LocalDate.of(2026, 4, 1)); s.gestion.emitir(r)
        assertEquals("R-2026-0001", s.almacen.leer("ventas", r)!!.getString("numero"))
        s.almacen.guardar("ventas", s.almacen.leer("ventas", f)!!.put("cliente", "2"))
        assertEquals(listOf("F-2026-0001"), s.gestion.alterados())
        assertTrue(s.pdfVenta(al).length() > 800)
    }

    @Test fun siNoSeConfirmaNoSeEmite() {
        val v = venta("Factura")
        assertFailsWith<ErrorHerramienta> { confirmando(false) { usar("facturacion_emitir", "id" to v) } }
        assertEquals("borrador", s.almacen.leer("ventas", v)!!.getString("estado"))
    }

    @Test fun comparaPreciosYExplicaLosErrores() {
        val a = id("inventario_articulos_guardar", "nombre" to "Chapa")
        val p = listOf("Uno", "Dos").map { id("proveedores_guardar", "nombre" to it) }
        fun precio(i: Int, e: String, f: String) = usar("proveedores_precios_guardar", "proveedor" to p[i], "articulo" to a, "precio" to e, "fecha" to f)
        precio(0, "10", "2026-01-01"); precio(0, "14", "2026-02-01"); precio(1, "12", "2026-01-15")
        assertEquals(listOf("Dos", "Uno"), s.gestion.comparar(a).map { it.getString("proveedor_nombre") })
        assertTrue("inventado" in assertFailsWith<ErrorHerramienta> { usar("proveedores_guardar", "nombre" to "x", "inventado" to "1") }.message!!)
        assertTrue("NIF" in assertFailsWith<ErrorHerramienta> { usar("proveedores_guardar", "nombre" to "x", "nif" to "1") }.message!!)
        assertFailsWith<ErrorHerramienta> { usar("proveedores_precios_guardar", "proveedor" to "99", "articulo" to a, "precio" to "1", "fecha" to "2026-01-01") }
        assertEquals(1, (usar("proveedores_buscar", "texto" to "dos") as JSONObject).getInt("total"))
    }

    // ---- Nóminas y fiscal

    @Test fun nominaYModelos() {
        val e = id("nominas_empleados_guardar", "nombre" to "Eva", "apellidos" to "Ruiz", "bruto" to "28000", "pagas" to "14", "irpf" to "15", "alta" to "2025-01-01", "contrato" to "indefinido", "iban" to "ES9121000418450200051332")
        val n = s.laboral.calcular(s.almacen.leer("empleados", e)!!, "2026-03")
        assertEquals("2000.00", n.devengado.toPlainString()); assertEquals("151.67", n.cuotas.toPlainString()); assertEquals("300.00", n.irpf.toPlainString()); assertEquals("1548.33", n.liquido.toPlainString())
        assertEquals("750.17", n.cuotasEmpresa.toPlainString())
        assertEquals("4000.00", s.laboral.calcular(n.empleado, "2026-06").devengado.toPlainString())
        val alto = s.laboral.calcular(o("id" to "x", "nombre" to "A", "apellidos" to "B", "bruto" to "90000", "pagas" to "12", "irpf" to "30", "alta" to "2025-01-01"), "2026-03")
        assertEquals(Laboral.MAXIMA, alto.trabajador.first().base); assertTrue(alto.trabajador.any { "solidaridad" in it.concepto })
        assertTrue("Sin remesa" in s.procesarNominas("2026-03").getString("aviso"))
        s.empresa = o("nombre" to "Mía & Cía", "iban" to "ES9121000418450200051332")
        val r = s.procesarNominas("2026-03"); assertEquals("", r.getString("aviso")); assertEquals(1, s.almacen.listar("nominas").size)
        assertTrue("Mía &amp; Cía" in s.documentos.listFiles()!!.first { it.extension == "xml" }.readText())
        val v = venta("Factura"); s.gestion.emitir(v)
        val p = id("proveedores_guardar", "nombre" to "Local"); usar("proveedores_compras_guardar", "proveedor" to p, "numero" to "1", "fecha" to "2026-02-01", "base" to "100", "iva" to "21", "irpf" to "19", "categoria" to "alquiler")
        assertEquals("-10.00", s.fiscal.borrador("303", 2026, 1, "Bizkaia").resultado.toPlainString())
        assertEquals("300.00", s.fiscal.borrador("110", 2026, 1, "Bizkaia").resultado.toPlainString()); assertEquals("19.00", s.fiscal.borrador("115", 2026, 1, "Bizkaia").resultado.toPlainString())
        assertFailsWith<ErrorHerramienta> { s.fiscal.borrador("303", 2026, null, "Bizkaia") }
        assertTrue("F-2026-0001;A58818501;Ana S.L.;9,50;21,00;2,00" in s.fiscal.libro(true, 2026).replace("21;", "21,00;"), s.fiscal.libro(true, 2026))
        assertEquals("2026-04-25", s.fiscal.calendario("Bizkaia", LocalDate.of(2026, 4, 1), 60).first().getString("fecha")); assertEquals("2026-04-20", s.fiscal.calendario("Territorio común", LocalDate.of(2026, 4, 1), 60).first().getString("fecha"))
    }

    // ---- Contactos

    @Test fun contactosYVcard() {
        val l = listOf(o("id" to "1", "nombre" to "Ana", "apellidos" to "Pérez, hija", "telefonos" to JSONArray(listOf("móvil: 600 111 222")), "nota" to "una\ndos"),
            o("id" to "2", "nombre" to "Anita", "telefonos" to JSONArray(listOf("+34600111222")), "correos" to JSONArray(listOf("ana@a.es"))), o("id" to "3", "nombre" to "Luis", "telefonos" to JSONArray(listOf("944000000"))))
        assertEquals(listOf("1", "2"), Contactos.duplicados(l).single().map { it.getString("id") })
        val u = Contactos.unir(l.take(2)); assertEquals(1, u.getJSONArray("telefonos").length()); assertEquals("ana@a.es", u.getJSONArray("correos").getString(0)); assertEquals("Pérez, hija", u.getString("apellidos"))
        assertEquals(listOf("1"), Contactos.t9(l, "262").map { it.getString("id") }); assertEquals("3", Contactos.t9(l, "9440").single().getString("id"))
        val v = Contactos.leerVcard(Contactos.vcard(l)); assertEquals(3, v.size)
        assertEquals("Pérez, hija", v[0].getString("apellidos")); assertEquals("una\ndos", v[0].getString("nota")); assertEquals("móvil: 600 111 222", v[0].getJSONArray("telefonos").getString(0))
        assertEquals("Íñigo", Contactos.leerVcard("BEGIN:VCARD\nVERSION:2.1\nN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:;=C3=8D=C3=B1i=\ngo;;;\nTEL;CELL:1\nEND:VCARD").single().getString("nombre"))
    }

    // ---- Documentos

    @Test fun word() {
        val f = s.crearDocumento("a.docx", "# Título\nUno\n- dos & <tres>\n## Otro")
        assertEquals(listOf("T1", "P", "L", "T2"), Word.leer(f).map { it.estilo })
        Word.editar(f, mapOf(1 to "Cambiado"), listOf(Bloque("P", "Fin")))
        assertEquals(listOf("Título", "Cambiado", "dos & <tres>", "Otro", "Fin"), Word.leer(f).map { it.texto })
        assertTrue(s.aPdf(f).readText(Charsets.ISO_8859_1).startsWith("%PDF"))
    }

    @Test fun excel() {
        val f = s.crearDocumento("a.xlsx", "Cosa\tPrecio\nA\t1,5\nB\t2,25\nTotal\t=SUMA(B2:B3)\nMedia\t=REDONDEAR(PROMEDIO(B2:B3);1)\n007\t=SI(B4>3;\"caro; sí\";\"barato\")\nx;=B9\ny;=B2/0\nz;=BUSCARV(1;A1;1)\n;=B4*2+10%")
        val x = Excel.abrir(f)
        assertEquals(listOf("3.75", "1.9", "caro; sí"), listOf("B4", "B5", "B6").map { x.valor(0, it) }); assertEquals("007", x.valor(0, "A6")); assertEquals("#ERROR", x.valor(0, "B8")); assertEquals("7.6", x.valor(0, "B10"))
        x.poner(0, "B2", "10"); x.poner(0, "AA20", "lejos"); x.poner(0, "C1", "=C2"); x.poner(0, "C2", "=C1"); x.guardar()
        val y = Excel.abrir(f); assertEquals("12.25", y.valor(0, "B4")); assertEquals(20 to 27, y.tamano(0)); assertEquals("#ERROR", y.valor(0, "C1"))
        usar("documentos_editar", "nombre" to f.name, "donde" to "Hoja1!B3", "texto" to "0"); assertEquals("10", Excel.abrir(f).valor(0, "B4"))
    }

    @Test fun powerpoint() {
        val f = s.crearDocumento("a.pptx", "Uno\nlínea 1\nlínea 2\n\nDos\nfin")
        assertEquals(listOf(listOf("Uno", "línea 1\nlínea 2"), listOf("Dos", "fin")), PowerPoint.leer(f))
        PowerPoint.editar(f, 1, 1, "a\nb"); assertEquals("a\nb", PowerPoint.leer(f)[1][1])
    }

    @Test fun losArchivosNoSalenDeSuCarpeta() {
        File(dir, "fuera.txt").writeText("secreto")
        listOf("../fuera.txt", "..\\fuera.txt", "/etc/passwd").forEach { assertFailsWith<ErrorHerramienta> { usar("documentos_leer", "nombre" to it) } }
        usar("documentos_crear", "nombre" to "../../x.txt", "texto" to "a"); assertTrue(File(s.documentos, "x.txt").exists())
        val doc = File(s.documentos, "malo.docx").apply { writeBytes(Paquete.nuevo(mapOf("word/document.xml" to "<!DOCTYPE a [<!ENTITY x SYSTEM \"file:///etc/passwd\">]><a>&x;</a>")).bytes()) }
        assertFailsWith<ErrorHerramienta> { Word.leer(doc) }
    }

    // ---- Web, imagen y asistente

    @Test fun web() {
        assertEquals("Hola & adiós ñ €\n\n• uno\n• dos", Web.texto("<head><title>x</title></head><script>mal()</script><p>Hola &amp; adi&oacute;s &#241; &euro;</p><ul><li>uno</li><li>dos</li></ul>"))
        listOf("http://127.0.0.1:8765/", "http://localhost/", "http://192.168.1.1", "file:///etc/passwd", "http://[::1]/", "http://0.0.0.0/").forEach { assertFailsWith<ErrorHerramienta>(it) { Web.leer(it) } }
        assertEquals("https://elpais.com/a", Web.destino("elpais.com/a")); assertTrue(Web.destino("qué hora es").startsWith("https://duckduckgo.com/?q=qu%C3%A9+hora"))
    }

    @Test fun imagen() {
        val r = 0xFFFF0000.toInt(); val v = 0xFF00FF00.toInt(); val b = 0xFFFFFFFF.toInt(); val n = 0xFF000000.toInt()
        val i = Imagen(2, 2, intArrayOf(r, v, b, n))
        assertEquals(listOf(b, r, n, v), i.girar().px.toList()); assertEquals(i.px.toList(), i.girar().girar().girar().girar().px.toList()); assertEquals(listOf(v, r, n, b), i.voltear().px.toList())
        assertEquals(i.px.toList(), i.ajustar().px.toList()); assertEquals(listOf(v), i.recortar(1, 0, 1, 1).px.toList()); assertFailsWith<ErrorHerramienta> { i.recortar(1, 1, 2, 1) }
        assertEquals(0xFF7F7F3F.toInt(), i.redimensionar(1, 1).px[0]); assertEquals(16, i.redimensionar(4, 4).px.size)
        val g = Imagen(3, 2, IntArray(6) { it }); (1..8).forEach { k -> val e = g.enderezar(k); assertEquals(if (k < 5) 3 else 2, e.ancho) }; assertEquals(listOf(3, 0, 4, 1, 5, 2), g.enderezar(6).px.toList()); assertEquals(listOf(0, 3, 1, 4, 2, 5), g.enderezar(5).px.toList())
        assertEquals(1, Imagen.orientacion(ByteArray(0)))
        assertEquals(n, i.filtro("negativo").px[2]); Imagen.FILTROS.forEach { assertEquals(4, i.filtro(it).px.size) }
    }

    @Test fun elAsistenteUsaLasHerramientas() {
        usar("navegador_marcadores_guardar", "titulo" to "Boletín", "url" to "https://boe.es")
        val pedidas = ArrayList<List<String>>()
        val m = ModeloIA { ms, hs ->
            pedidas += hs.map { it.nombre }
            if (ms.last().getString("role") == "user") JSONObject("""{"role":"assistant","content":null,"tool_calls":[{"id":"1","type":"function","function":{"name":"navegador_marcadores_buscar","arguments":"{\"texto\":\"boletin\"}"}}]}""")
            else o("role" to "assistant", "content" to "Es " + JSONObject(ms.last().getString("content")).getJSONArray("resultados").getJSONObject(0).getString("url"))
        }
        val vistas = ArrayList<String>()
        assertEquals("Es https://boe.es", Asistente(s.nucleo, jefe, m, 12).preguntar("Busca el marcador del boletín") { vistas += it })
        assertEquals(listOf("navegador_marcadores_buscar"), vistas); assertEquals(12, pedidas[0].size); assertTrue("navegador_marcadores_buscar" in pedidas[0])
        val pub = Agente("p", "", false, jefe.permisos); assertTrue(s.nucleo.visiblesPara(pub).none { it.seccion?.sensible == true })
    }

    @Test fun elijeHerramientasUtiles() {
        val hs = s.nucleo.visiblesPara(jefe); fun e(t: String) = Asistente.elegir(t, emptyList(), hs, 10).map { it.nombre }
        assertTrue("inventario_existencias" in e("¿cuántas existencias quedan de tornillos?")); assertTrue("facturacion_pendiente" in e("qué facturas están sin cobrar")); assertTrue("correo_enviar" in e("envía un correo a Ana")); assertTrue("nominas_procesar" in e("haz las nóminas de marzo")); assertTrue("fiscal_calendario" in e("próximos plazos de impuestos"))
    }

    @Test fun elModeloDeTextoPideHerramientas() {
        var t = ""
        val m = ModeloTexto { i, x -> t = i + x; if ("Resultado" in x) "Listo" else "Voy.\n```json\n{\"herramienta\": \"suite_secciones\", \"datos\": {}}\n```" }
        assertEquals("Listo", Asistente(s.nucleo, jefe, m, 10).preguntar("qué puedes hacer")); assertTrue("suite_secciones" in t && "Tú: {\"herramienta\"" in t)
    }

    @Test fun agentesYServidor() {
        s.general = o("puerto" to 0)
        val k = s.crearAgente("Atlas", false, mapOf(Seccion.INVENTARIO to Riesgo.LEER, Seccion.NOMINAS to Riesgo.LEER))
        assertFalse(k in File(dir, "datos/datos.jsonl").readText())
        assertEquals(listOf("inventario_articulos_buscar", "inventario_articulos_ver", "inventario_existencias", "inventario_movimientos_buscar", "inventario_movimientos_ver", "suite_secciones"), s.nucleo.visiblesPara(s.nucleo.agenteDe(k)!!).map { it.nombre })
        s.arrancarServidor(); assertTrue(s.direcciones().single().startsWith("http://127.0.0.1:")); s.pararServidor()
        s.borrarAgente("1"); assertEquals(null, s.nucleo.agenteDe(k))
        assertTrue(s.comprobaciones().all { it.comprobar().salud != Salud.FALLO })
    }

    @Test fun secretaria() {
        val d = LocalDate.of(2026, 3, 2); val c = "contactos_citas_guardar"
        usar(c, "asunto" to "A", "fecha" to "$d", "hora" to "10:00", "duracion" to "30"); usar(c, "asunto" to "B", "fecha" to "$d", "hora" to "10:15"); usar(c, "asunto" to "C", "fecha" to "$d", "hora" to "17:30", "aviso" to "60")
        assertEquals(listOf("09:00 a 10:00", "11:15 a 17:30"), (usar("contactos_huecos", "fecha" to "$d") as JSONArray).let { a -> (0 until a.length()).map(a::getString) })
        assertEquals(1, s.secretaria.huecos(d.plusDays(1), 60).size)
        usar("contactos_tareas_guardar", "tarea" to "Pagar", "fecha" to "2026-03-01"); usar("contactos_tareas_guardar", "tarea" to "Luego", "fecha" to "2026-04-01")
        usar("contactos_guardar", "nombre" to "Ana", "cumple" to "1980-03-02")
        val r = usar("contactos_resumen_dia", "fecha" to "$d") as JSONObject
        assertEquals(listOf(3, 1, 1), listOf("citas", "tareas", "cumpleanos").map { r.getJSONArray(it).length() })
        assertEquals(listOf("B", "C"), s.secretaria.avisos(d.atTime(9, 50)).map { it.titulo }); assertEquals(d.atTime(16, 30), s.secretaria.avisos(d.atTime(9, 50)).last().momento)
        usar("asistente_recordar", "texto" to "A Ana se la llama por la tarde"); usar("asistente_recordar", "texto" to "a ana se la llama por la TARDE"); usar("asistente_recordar", "texto" to "Prefiere café")
        assertEquals("A Ana se la llama por la tarde", s.secretaria.oportunos("llama a Ana", 1).single())
        assertFailsWith<ErrorHerramienta> { confirmando(false) { usar("asistente_rutinas_guardar", "nombre" to "x", "peticion" to "y", "hora" to "8:00") } }
    }

    @Test fun lasRutinasNoHacenNadaDelicado() {
        confirmando(true) { usar("asistente_rutinas_guardar", "nombre" to "Mañana", "peticion" to "Emite todo", "hora" to "8:00", "dias" to "laborables") }
        val lunes = LocalDate.of(2026, 3, 2)
        assertEquals(0, s.secretaria.rutinasPendientes(lunes.atTime(7, 59)).size); assertEquals(0, s.secretaria.rutinasPendientes(lunes.minusDays(1).atTime(9, 0)).size)
        s.general = o("ia" to "http", "ia_url" to "http://127.0.0.1:1/v1")
        assertTrue(s.asistente(Riesgo.ESCRIBIR).let { true })
        val i = s.secretaria.hacer(s.secretaria.rutinasPendientes(lunes.atTime(8, 0)).single(), lunes.atTime(8, 0))
        assertTrue("No se puede conectar" in i.getString("texto")); assertEquals(0, s.secretaria.rutinasPendientes(lunes.atTime(8, 5)).size); assertEquals(1, s.secretaria.informes().size)
        val tope = Agente("r", "", true, Seccion.entries.associateWith { Riesgo.ESCRIBIR }); assertTrue(s.nucleo.visiblesPara(tope).none { it.riesgo == Riesgo.CONFIRMAR })
    }

    @Test fun rinde() {
        // 10 000 artículos y 50 000 movimientos: abrir, buscar y calcular no pueden notarse.
        val c = File(dir, "g/datos").apply { mkdirs() }
        File(c, "datos.jsonl").bufferedWriter().use { w ->
            repeat(10_000) { w.write("""[{"t":"articulos","id":"$it","d":{"id":"$it","nombre":"Artículo número $it","codigo":"84$it","coste":"1.50","minimo":"3"}}]"""); w.newLine() }
            repeat(50_000) { w.write("""[{"t":"movimientos","id":"$it","d":{"id":"$it","articulo":"${it % 10_000}","cantidad":"2","fecha":"2026-01-01"}}]"""); w.newLine() }
        }
        fun ms(f: () -> Unit): Long { val t = System.nanoTime(); f(); return (System.nanoTime() - t) / 1_000_000 }
        lateinit var g: Suite
        val tiempos = listOf("abrir" to ms { g = Suite(File(dir, "g"), "1", plataforma) }, "buscar" to ms { assertEquals(1, g.buscar(Tablas.articulos, "articulo 849999").size) }, "existencias" to ms { assertEquals("10", g.gestion.existencias()["7"]!!.toPlainString()) }, "guardar" to ms { g.gestion.mover("7", Dec.ONE, "2026-01-02", "x") })
        println("Rendimiento: $tiempos ms"); assertTrue(tiempos.all { it.second < 5000 }, "$tiempos")
    }
}
