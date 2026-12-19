package app.suite.escritorio

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import app.suite.core.Dec
import app.suite.core.Seccion
import app.suite.core.Suite
import app.suite.core.Tablas
import app.suite.ui.App
import app.suite.ui.Ruta
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Rellena una suite con datos inventados y guarda una imagen de cada pantalla. Sirve para el manual y para revisar el diseño. */
fun capturas(destino: File) {
    destino.mkdirs()
    val dir = Files.createTempDirectory("capturas").toFile()
    val s = Suite(dir, VERSION, PlataformaPc(dir))
    val hoy = LocalDate.now()
    fun p(t: app.suite.core.Tabla, j: String) = s.guardar(t, JSONObject(j))
    s.empresa = JSONObject("""{"nombre":"Talleres Ejemplo S.L.","nif":"A58818501","direccion":"Calle Mayor 1","cp":"48001","localidad":"Bilbao","iban":"ES9121000418450200051332"}""")
    s.general = JSONObject("""{"territorio":"Bizkaia"}""")
    listOf("Ane Etxebarria|móvil: 600 111 222|1", "Iker Solano|trabajo: 944 000 111|0", "Marta Gil|móvil: 611 222 333|1", "Óscar Peña|casa: 946 000 222|0").forEach { val (n, t, f) = it.split('|'); p(Tablas.contactos, """{"nombre":"${n.substringBefore(' ')}","apellidos":"${n.substringAfter(' ')}","telefonos":["$t"],"favorito":${f == "1"}}""") }
    p(Tablas.citas, """{"asunto":"Reunión con Marta","fecha":"$hoy","hora":"10:00","lugar":"Oficina"}"""); p(Tablas.citas, """{"asunto":"Visita de obra","fecha":"$hoy","hora":"16:30"}""")
    p(Tablas.tareas, """{"tarea":"Pedir presupuesto de chapa","fecha":"$hoy"}"""); p(Tablas.tareas, """{"tarea":"Renovar el seguro","fecha":"${hoy.plusDays(6)}"}""")
    listOf("Aceros del Norte", "Suministros Duranguesado").forEach { p(Tablas.proveedores, """{"nombre":"$it","telefono":"944 123 456"}""") }
    listOf("Tornillo M8|0.12|200|500", "Chapa galvanizada 2 mm|18.50|20|12", "Perfil en L 40 mm|9.90|30|44").forEach { val (n, c, m, h) = it.split('|'); val a = p(Tablas.articulos, """{"nombre":"$n","coste":"$c","precio":"${Dec(c) * Dec("1.6")}","minimo":"$m","iva":"21"}"""); s.gestion.mover(a, Dec(h), "$hoy", "Inventario inicial") }
    p(Tablas.precios, """{"proveedor":"1","articulo":"2","precio":"18.5","fecha":"$hoy"}"""); p(Tablas.precios, """{"proveedor":"2","articulo":"2","precio":"17.9","fecha":"$hoy"}""")
    listOf("Construcciones Íñigo", "Comunidad Gran Vía 12").forEach { p(Tablas.clientes, """{"nombre":"$it","nif":"12345678Z"}""") }
    listOf("Factura|1", "Presupuesto|2", "Factura|2").forEach { val (t, c) = it.split('|'); s.gestion.emitir(p(Tablas.ventas, """{"tipo":"$t","cliente":"$c","fecha":"$hoy","lineas":[{"concepto":"Barandilla de acero","cantidad":"1","precio":"1250"},{"concepto":"Montaje","cantidad":"6","precio":"38"}]}""")) }
    p(Tablas.compras, """{"proveedor":"1","numero":"A-310","fecha":"$hoy","base":"420","iva":"21","categoria":"Mercancía"}""")
    p(Tablas.empleados, """{"nombre":"Eva","apellidos":"Ruiz","bruto":"28000","pagas":"14","irpf":"15","alta":"2025-01-01","puesto":"Oficial de primera","contrato":"Indefinido"}""")
    p(Tablas.marcadores, """{"titulo":"Boletín Oficial de Bizkaia","url":"https://www.bizkaia.eus"}""")
    s.crearDocumento("Informe de obra.docx", "# Informe de obra\nLa obra avanza según lo previsto.\n- Estructura terminada\n- Falta pintura"); s.crearDocumento("Gastos.xlsx", "Concepto\tImporte\nMaterial\t420\nMontaje\t228\nTotal\t=SUMA(B2:B3)"); s.crearDocumento("Propuesta.pptx", "Propuesta\nBarandilla de acero")
    s.secretaria.recordar("A Marta se la llama por la tarde")
    s.crearAgente("Atlas", true, mapOf(Seccion.CONTACTOS to app.suite.core.Riesgo.LEER, Seccion.INVENTARIO to app.suite.core.Riesgo.ESCRIBIR))
    val v = VistaPc(s); v.autochequeo.ejecutar()

    fun foto(n: String, r: Ruta, w: Int, h: Int, chequear: Boolean = false) {
        val e = ImageComposeScene(w, h, Density(if (w < 1000) 2f else 1f)) { App(v, r, chequear) }
        try {
            // Las pantallas cargan en segundo plano: se deja pasar un momento real entre fotogramas.
            var t = 0L
            repeat(25) { e.render(t); Thread.sleep(40); t += 40_000_000 }
            File(destino, "$n.png").writeBytes(e.render(t).encodeToData()!!.bytes)
            println("captura $n")
        } finally { e.close() }
    }
    foto("movil-inicio", Ruta.Inicio, 820, 1700); foto("movil-asistente", Ruta.Charla, 820, 1700); foto("pc-inicio", Ruta.Inicio, 1280, 860)
    Seccion.deOficina.forEach { foto("pc-${it.id}", Ruta.De(it), 1280, 860) }
    foto("movil-facturacion", Ruta.De(Seccion.FACTURACION), 820, 1700); foto("pc-ajustes", Ruta.Ajustes, 1280, 860); foto("pc-chequeo", Ruta.Chequeo, 1280, 860)
    dir.deleteRecursively()
}
