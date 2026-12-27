package app.suite.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.suite.core.Contactos
import app.suite.core.EstadoAvatar
import app.suite.core.Fiscal
import app.suite.core.Formato
import app.suite.core.Laboral
import app.suite.core.Pdf
import app.suite.core.Proyecto
import app.suite.core.Seccion
import app.suite.core.Suite
import app.suite.core.Tabla
import app.suite.core.Tablas
import app.suite.core.Web
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import org.json.JSONObject

@Composable
fun ContenidoSeccion(v: Vista, nav: Navegacion, x: Seccion) {
    var vez by remember(x) { mutableIntStateOf(0) }
    val falta = remember(x, vez) { v.falta(x) }
    if (falta != null) return Pagina {
        Avatar(v, x.id, EstadoAvatar.REPOSO, 120.dp)
        Text(falta, style = MaterialTheme.typography.bodyLarge)
        Button({ v.pedir(x) { vez++ } }) { Text("Dar permiso") }
    }
    when (x) {
        Seccion.CONTACTOS -> Agenda(v, nav)
        Seccion.TELEFONO -> PantallaTelefono(v, nav)
        Seccion.ASISTENTE -> {}
        // Los precios son por artículo: sin Inventario no hay a qué ponérselos.
        Seccion.PROVEEDORES -> Tablero(v, nav, x, *listOfNotNull(Tablas.proveedores, Tablas.compras, Tablas.precios.takeIf { v.suite.alcanza(Seccion.INVENTARIO) }).toTypedArray())
        Seccion.INVENTARIO -> Inventario(v, nav)
        Seccion.FACTURACION -> Facturacion(v, nav)
        Seccion.CORREO -> PantallaCorreo(v, nav)
        Seccion.DOCUMENTOS -> PantallaDocumentos(v, nav)
        Seccion.FISCAL -> PantallaFiscal(v, nav)
        Seccion.NOMINAS -> PantallaNominas(v, nav)
        Seccion.NAVEGADOR -> PantallaNavegador(v, nav)
        Seccion.MULTIMEDIA -> PantallaMultimedia(v, nav)
        Seccion.PROYECTOS -> PantallaProyectos(v, nav)
    }
}

// ---- Fichas

@Composable
fun Editor(v: Vista, nav: Navegacion, t: Tabla, f: JSONObject) {
    var borrando by remember { mutableStateOf(false) }
    val tarea = rememberTarea()
    Column {
        if (f.t("id").isNotEmpty()) Row(Modifier.padding(horizontal = 12.dp)) { TextButton({ borrando = true }) { Text("Borrar") } }
        Estado(tarea)
        Formulario(v.suite, t, f) { nav.atras() }
    }
    if (borrando) Confirmar("¿Borrar ${t.titulo(f)}?", "No se puede deshacer.", "Borrar", { borrando = false }) { tarea.hacer({ v.suite.borrar(t, f.t("id")) }) { nav.atras(); if ((nav.pila.lastOrNull() as? Ruta.Pantalla)?.titulo == t.titulo(f)) nav.atras() } }
}

fun nueva(v: Vista, nav: Navegacion, t: Tabla, con: JSONObject = JSONObject()) = nav.abrir("Añadir ${t.singular}") { Editor(v, nav, t, con) }

/** Una ficha abierta, con sus botones propios. */
fun abrirFicha(v: Vista, nav: Navegacion, t: Tabla, id: String, titulo: String, propios: (@Composable (JSONObject, Tarea) -> Unit)? = null) = nav.abrir(titulo) {
    val n = cambios(v.suite)
    val f by calcular<JSONObject?>(null, n) { v.suite.fuente(t).leer(id) }
    val tarea = rememberTarea()
    f?.let { x ->
        Pagina {
            propios?.invoke(x, tarea)
            Estado(tarea)
            Detalle(v.suite, t, x)
            if (t.editable && x.optString("estado", "borrador") == "borrador") OutlinedButton({ nav.abrir("Cambiar ${t.singular}") { Editor(v, nav, t, x) } }) { Text("Cambiar") }
        }
    }
}

/** Una sección que solo son listas. */
@Composable
private fun Tablero(v: Vista, nav: Navegacion, x: Seccion, vararg ts: Tabla) {
    var i by rememberSaveable(x) { mutableIntStateOf(0) }
    val t = ts[i]
    Column { Pestanas(ts.map { it.plural.replaceFirstChar(Char::uppercase) }, i) { i = it }; Lista(v.suite, t, nuevo = { nueva(v, nav, t) }) { abrirFicha(v, nav, t, it.t("id"), t.titulo(it)) { f, _ -> AccionesEmpresa(v, nav, f) } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AccionesEmpresa(v: Vista, nav: Navegacion, f: JSONObject) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    if (f.t("telefono").isNotEmpty() && v.suite.plataforma.telefono != null) FilledTonalButton({ v.suite.plataforma.telefono!!.llamar(f.t("telefono")) }) { Text("Llamar") }
    if (f.t("correo").isNotEmpty() && v.suite.puedeEscribir) FilledTonalButton({ escribir(v, nav, JSONObject().put("para", f.t("correo"))) }) { Text("Escribir") }
}

// ---- Contactos, agenda y tareas

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Agenda(v: Vista, nav: Navegacion) {
    val s = v.suite
    var i by rememberSaveable { mutableIntStateOf(0) }
    var hechas by remember { mutableStateOf(false) }
    val tarea = rememberTarea()
    val hoy = LocalDate.now().toString()
    Column {
        Pestanas(listOf("Contactos", "Citas", "Tareas"), i) { i = it }
        val t = listOf(Tablas.contactos, Tablas.citas, Tablas.tareas)[i]
        Lista(s, t, filtro = if (i == 0 || hechas) null else if (i == 1) ({ !it.optBoolean("hecha") && it.t("fecha") >= hoy }) else ({ !it.optBoolean("hecha") }), cabecera = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (i == 0) {
                    OutlinedButton({ v.importar(s.documentos) { fs -> tarea.hacer({ var n = 0; fs.forEach { f -> Contactos.leerVcard(f.readText()).forEach { c -> s.guardar(Tablas.contactos, Tablas.contactos.let { tb -> JSONObject().also { o -> tb.campos.forEach { k -> c.opt(k.id)?.let { x -> o.put(k.id, x) } } } }); n++ }; f.delete() }; n }) { tarea.mensaje = "Contactos añadidos: $it" } } }) { Text("Importar vCard") }
                    OutlinedButton({ tarea.hacer({ s.escribir("Contactos.vcf", Contactos.vcard(s.fuente(Tablas.contactos).listar()).toByteArray()) }) { v.exportar(it) } }) { Text("Exportar") }
                    OutlinedButton({ nav.abrir("Duplicados") { Duplicados(s) } }) { Text("Duplicados") }
                } else FilterChip(hechas, { hechas = !hechas }, { Text(if (i == 1) "También pasadas y hechas" else "También hechas") })
            }
            Estado(tarea)
        }, nuevo = { nueva(v, nav, t) }) { f ->
            abrirFicha(v, nav, t, f.t("id"), t.titulo(f)) { x, tr ->
                if (i == 0) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    x.lineas("telefonos").lines().filter(String::isNotBlank).forEach { n ->
                        val (et, num) = Contactos.partes(n)
                        s.plataforma.telefono?.let { tel -> Button({ tr.hacer({ tel.llamar(num) }) }) { Text("Llamar${if (et.isEmpty()) "" else " ($et)"}") }; OutlinedButton({ tr.hacer({ tel.mensaje(num, "") }) }) { Text("SMS") } }
                        OutlinedButton({ s.plataforma.abrirWeb("https://wa.me/" + Contactos.cifras(n).let { c -> if (c.startsWith("+")) c.drop(1) else if (c.length == 9) "34$c" else c }) }) { Text("WhatsApp") }
                    }
                    x.lineas("correos").lines().filter(String::isNotBlank).forEach { c -> if (s.puedeEscribir) OutlinedButton({ escribir(v, nav, JSONObject().put("para", Contactos.partes(c).second)) }) { Text("Escribir") } }
                    OutlinedButton({ nueva(v, nav, Tablas.citas, JSONObject().put("con", Tablas.contactos.titulo(x))) }) { Text("Poner cita") }
                } else Button({ tr.hacer({ s.guardar(t, JSONObject(x.toString()).put("hecha", !x.optBoolean("hecha"))) }) }) { Text(if (x.optBoolean("hecha")) "Volver a pendiente" else "Marcar como hecha") }
            }
        }
    }
}

@Composable
private fun Duplicados(s: Suite) {
    val n = cambios(s)
    var vez by remember { mutableIntStateOf(0) }
    val g by calcular<List<List<JSONObject>>?>(null, n, vez) { Contactos.duplicados(s.fuente(Tablas.contactos).listar()) }
    var uno by remember { mutableStateOf<List<JSONObject>?>(null) }
    val t = rememberTarea()
    Pagina {
        Estado(t)
        g?.let { l -> if (l.isEmpty()) Nota("No hay contactos repetidos.") else Nota("Comparten teléfono, correo o nombre completo.") }
        g.orEmpty().forEach { d -> Column { d.forEach { Dato(Tablas.contactos.titulo(it), (it.lineas("telefonos") + "\n" + it.lineas("correos")).trim()) }; OutlinedButton({ uno = d }) { Text("Unir") }; HorizontalDivider(Modifier.padding(top = 12.dp)) } }
    }
    uno?.let { d -> Confirmar("¿Unir ${d.size} contactos?", "Quedará uno con todos los teléfonos y correos. Los demás se borran.", "Unir", { uno = null }) { t.hacer({ val f = s.fuente(Tablas.contactos); f.guardar(Contactos.unir(d)); d.drop(1).forEach { f.borrar(it.t("id")) } }) { vez++ } } }
}

// ---- Teléfono

@Composable
private fun PantallaTelefono(v: Vista, nav: Navegacion) {
    val s = v.suite
    val tel = s.plataforma.telefono ?: return Pagina {
        Avatar(v, "telefono", EstadoAvatar.REPOSO, 120.dp)
        Text("Para llamar hace falta un móvil. En el ordenador, los números de tus contactos se abren con el programa de llamadas que tengas.")
    }
    var i by rememberSaveable { mutableIntStateOf(0) }
    Column {
        Pestanas(listOfNotNull("Marcador", "Recientes", if (v.tonos != null) "Tonos y ajustes" else null), i) { i = it }
        val t = rememberTarea()
        when (i) {
            0 -> {
                var num by rememberSaveable { mutableStateOf("") }
                val todos by calcular(emptyList()) { s.fuente(Tablas.contactos).listar() }
                val l = remember(num, todos) { Contactos.t9(todos, num, 4) }
                Column(Modifier.fillMaxSize().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth()) { items(l) { c -> val n = c.lineas("telefonos").lines().first(); Fila(Tablas.contactos.titulo(c), n) { num = Contactos.cifras(n) } } }
                    Text(num, style = MaterialTheme.typography.displaySmall, maxLines = 1)
                    listOf("1" to "", "2" to "abc", "3" to "def", "4" to "ghi", "5" to "jkl", "6" to "mno", "7" to "pqrs", "8" to "tuv", "9" to "wxyz", "*" to "", "0" to "+", "#" to "").chunked(3).forEach { f ->
                        Row(Modifier.widthIn(max = 340.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            f.forEach { (k, a) -> TextButton({ num += k }, Modifier.weight(1f).heightIn(min = 60.dp)) { Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(k, style = MaterialTheme.typography.headlineSmall); if (a.isNotEmpty()) Text(a, style = MaterialTheme.typography.labelSmall) } } }
                        }
                    }
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton({ num = if (num.isEmpty()) "+" else num.dropLast(1) }) { Text(if (num.isEmpty()) "+" else "Borrar") }
                        Button({ t.hacer({ tel.llamar(num) }) }, enabled = num.isNotEmpty()) { Text("Llamar") }
                        TextButton({ nueva(v, nav, Tablas.contactos, JSONObject().put("telefonos", org.json.JSONArray().put(num))) }, enabled = num.length > 2) { Text("Guardar") }
                    }
                    Estado(t)
                }
            }
            1 -> {
                val l by calcular<List<JSONObject>?>(null) { tel.registro(200) }
                LazyColumn(Modifier.fillMaxSize()) {
                    if (l?.isEmpty() == true) item { Box(Modifier.padding(20.dp)) { Nota("No hay llamadas.") } }
                    items(l.orEmpty()) { c -> Fila(c.t("nombre").ifEmpty { c.t("numero").ifEmpty { "Número oculto" } }, "${c.t("tipo")}, ${c.t("fecha").replace('T', ' ').take(16)}", c.t("duracion")) { if (c.t("numero").isNotEmpty()) t.hacer({ tel.llamar(c.t("numero")) }) } }
                }
            }
            else -> v.tonos?.invoke()
        }
    }
}

// ---- Inventario

@Composable
private fun Inventario(v: Vista, nav: Navegacion) {
    val s = v.suite
    var i by rememberSaveable { mutableIntStateOf(0) }
    val n = cambios(s)
    val ex by calcular(emptyMap<String, BigDecimal>(), n) { s.gestion.existencias() }
    fun num(b: BigDecimal?) = (b ?: BigDecimal.ZERO).stripTrailingZeros().toPlainString().replace('.', ',')
    Column {
        Pestanas(listOf("Artículos", "Por reponer", "Movimientos"), i) { i = it }
        if (i == 2) Lista(s, Tablas.movimientos, nuevo = null) { abrirFicha(v, nav, Tablas.movimientos, it.t("id"), "Movimiento") }
        else Lista(s, Tablas.articulos, filtro = if (i == 1) ({ f -> f.has("minimo") && (ex[f.t("id")] ?: BigDecimal.ZERO) < f.t("minimo").toBigDecimal() }) else null, extra = { num(ex[it.t("id")]) }, cabecera = {
            val valor by calcular(BigDecimal.ZERO, n) { s.gestion.valoracion() }
            if (i == 0 && valor.signum() > 0) Nota("Valor a precio de coste: ${Formato.euros(valor)}")
        }, nuevo = { nueva(v, nav, Tablas.articulos) }) { a ->
            abrirFicha(v, nav, Tablas.articulos, a.t("id"), a.t("nombre")) { f, t ->
                val m = cambios(s)
                val hay by calcular(BigDecimal.ZERO, m) { s.gestion.existencias()[f.t("id")] ?: BigDecimal.ZERO }
                val precios by calcular(emptyList(), m) { s.gestion.comparar(f.t("id")) }
                var cant by remember { mutableStateOf("") }
                Text("${num(hay)} ${f.t("unidad")}".trim(), style = MaterialTheme.typography.displaySmall)
                Entrada(cant, { cant = it }, "Cantidad")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fun mover(signo: Int, motivo: String) = t.hacer({ s.gestion.mover(f.t("id"), (Formato.numero(cant) ?: throw app.suite.core.ErrorHerramienta("Escribe una cantidad.")).abs() * BigDecimal(signo), LocalDate.now().toString(), motivo) }) { cant = "" }
                    Button({ mover(1, "Entrada") }) { Text("Entrada") }; OutlinedButton({ mover(-1, "Salida") }) { Text("Salida") }
                }
                if (precios.isNotEmpty()) { Titulo("Precios de proveedores"); precios.forEach { p -> Importe("${p.t("proveedor_nombre")}, ${Formato.dia(p.t("fecha"))}", Formato.euros(p.t("precio").toBigDecimal())) } }
                if (s.alcanza(Seccion.PROVEEDORES)) OutlinedButton({ nueva(v, nav, Tablas.precios, JSONObject().put("articulo", f.t("id"))) }) { Text("Añadir precio de proveedor") }
            }
        }
    }
}

// ---- Facturación

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Facturacion(v: Vista, nav: Navegacion) {
    val s = v.suite
    var i by rememberSaveable { mutableIntStateOf(0) }
    Column {
        Pestanas(listOf("Documentos", "Sin cobrar", "Clientes"), i) { i = it }
        if (i == 2) Lista(s, Tablas.clientes, cabecera = { DesdeContactos(s) }, nuevo = { nueva(v, nav, Tablas.clientes) }) { abrirFicha(v, nav, Tablas.clientes, it.t("id"), it.t("nombre")) { f, _ -> AccionesEmpresa(v, nav, f) } }
        else Lista(s, Tablas.ventas, filtro = if (i == 1) ({ s.gestion.pendiente(it).signum() != 0 }) else null, cabecera = { if (i == 0) Nota("Las facturas de la suite son de gestión interna y no tienen validez fiscal.") }, nuevo = { nueva(v, nav, Tablas.ventas, JSONObject().put("tipo", "Presupuesto")) }) { x ->
            abrirFicha(v, nav, Tablas.ventas, x.t("id"), "Documento de venta") { f, t ->
                val id = f.t("id")
                var emitiendo by remember { mutableStateOf(false) }
                var envio by remember { mutableStateOf<String?>(null) }
                val estado = f.optString("estado", "borrador")
                Titulo(Tablas.ventas.titulo(f) + ", $estado")
                val pend = s.gestion.pendiente(f)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (estado == "borrador") Button({ emitiendo = true }) { Text("Emitir") }
                    if (pend.signum() != 0) Button({ t.hacer({ s.gestion.cobrar(id, null, LocalDate.now().toString()) }) }) { Text("Cobrar ${Formato.euros(pend)}") }
                    OutlinedButton({ t.hacer({ s.pdfVenta(id) }) { v.exportar(it) } }) { Text("PDF") }
                    if (s.puedeEscribir) OutlinedButton({ t.hacer({ s.resumenEnvio(id) }) { envio = it } }) { Text("Mandar por correo") }
                    val orden = listOf("Presupuesto", "Albarán", "Factura")
                    if (f.t("tipo") == "Presupuesto" || estado != "borrador") orden.drop(orden.indexOf(f.t("tipo")) + 1).forEach { d -> OutlinedButton({ t.hacer({ s.gestion.convertir(id, d) }) { n -> nav.atras(); abrirFicha(v, nav, Tablas.ventas, n, "Documento de venta") } }) { Text("Pasar a ${d.lowercase()}") } }
                    if (f.t("tipo") == "Factura" && estado != "borrador" && !f.has("rectifica")) OutlinedButton({ t.hacer({ s.gestion.rectificar(id) }) { n -> nav.atras(); nav.abrir("Rectificativa") { s.almacen.leer("ventas", n)?.let { r -> Editor(v, nav, Tablas.ventas, r) } } } }) { Text("Rectificar") }
                }
                f.optJSONArray("cobros")?.objetos()?.forEach { c -> Importe("Cobrado el ${Formato.dia(c.t("fecha"))}", Formato.euros(c.t("importe").toBigDecimal())) }
                f.optJSONObject("enviado")?.let { Nota("Enviado a ${it.t("para")} el ${Formato.dia(it.t("fecha"))}") }
                envio?.let { Confirmar("¿Mandar?", it, "Mandar", { envio = null }) { t.hacer({ s.enviarVenta(id) }) { m -> t.mensaje = m } } }
                if (emitiendo) Confirmar("¿Emitir ${f.t("tipo").lowercase()}?", "Tomará su número y ya no se podrá cambiar.", "Emitir", { emitiendo = false }) { t.hacer({ s.gestion.emitir(id) }) }
            }
        }
    }
}

/** Crea un cliente con los datos de un contacto, sin volver a escribirlos. */
@Composable
private fun DesdeContactos(s: Suite) {
    var eligiendo by remember { mutableStateOf(false) }
    val t = rememberTarea()
    if (s.alcanza(Seccion.CONTACTOS)) OutlinedButton({ eligiendo = true }) { Text("Traer de Contactos") }
    Estado(t)
    if (eligiendo) Elegir(s, Tablas.contactos, { eligiendo = false }) { c -> t.hacer({ s.clienteDesde(c) }) }
}

// ---- Fiscal

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PantallaFiscal(v: Vista, nav: Navegacion) {
    val s = v.suite
    val n = cambios(s)
    val hoy = LocalDate.now()
    // De entrada, el trimestre que toca presentar: el anterior al actual.
    val previo = hoy.minusMonths(3)
    var modelo by rememberSaveable { mutableStateOf("303") }
    var anio by rememberSaveable { mutableIntStateOf(previo.year) }
    var tri by rememberSaveable { mutableIntStateOf((previo.monthValue + 2) / 3) }
    val t = rememberTarea()
    val anual = modelo in setOf("347", "200", "390")
    val b by calcular<Fiscal.Borrador?>(null, modelo, anio, tri, n, s.territorio) { s.fiscal.borrador(modelo, anio, if (anual) null else tri, s.territorio) }
    Pagina {
        Nota("Borradores calculados con tus facturas, compras y nóminas, para ${s.territorio}. No sustituyen a la declaración oficial.")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Fiscal.modelos(s.territorio).forEach { m -> FilterChip(modelo == m, { modelo = m }, { Text(m) }) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { (hoy.year downTo hoy.year - 2).forEach { a -> FilterChip(anio == a, { anio = a }, { Text("$a") }) }; if (!anual) (1..4).forEach { q -> FilterChip(tri == q, { tri = q }, { Text("T$q") }) } }
        b?.let { x ->
            Titulo("${x.titulo}, ${x.periodo}")
            if (x.nota.startsWith("INCOMPLETO")) Text(x.nota.substringBefore(". ") + ".", color = MaterialTheme.colorScheme.error)
            x.filas.forEach { f -> Importe(f.concepto + if (f.base.signum() != 0 && f.cuota.signum() != 0) "\nBase ${Formato.euros(f.base)}" else "", Formato.euros(if (f.cuota.signum() != 0) f.cuota else f.base)) }
            if (x.filas.isEmpty()) Nota("No hay datos en ese periodo.")
            HorizontalDivider()
            if (modelo != "347") Importe("Resultado", Formato.euros(x.resultado), true)
            Nota(x.nota)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ t.hacer({ s.escribir("Modelo $modelo ${x.periodo}.pdf", Pdf.fiscal(x, s.empresa)) }) { v.exportar(it) } }) { Text("PDF") }
                OutlinedButton({ t.hacer({ s.escribir("Facturas emitidas $anio.csv", s.fiscal.libro(true, anio).toByteArray()) }) { v.exportar(it) } }) { Text("Libro de emitidas") }
                OutlinedButton({ t.hacer({ s.escribir("Facturas recibidas $anio.csv", s.fiscal.libro(false, anio).toByteArray()) }) { v.exportar(it) } }) { Text("Libro de recibidas") }
            }
        }
        Estado(t)
        Titulo("Próximos plazos")
        s.fiscal.calendario(s.territorio, hoy, 120).forEach { Importe("${it.t("modelo")}. ${it.t("nombre")}", Formato.dia(it.t("fecha"))) }
        Nota("Los días pueden moverse por festivos: confírmalos en el calendario oficial.")
    }
}

// ---- Nóminas

@Composable
private fun PantallaNominas(v: Vista, nav: Navegacion) {
    val s = v.suite
    var i by rememberSaveable { mutableIntStateOf(0) }
    Column {
        Pestanas(listOf("Empleados", "Nóminas"), i) { i = it }
        if (i == 0) Lista(s, Tablas.empleados, nuevo = { nueva(v, nav, Tablas.empleados) }) { e ->
            abrirFicha(v, nav, Tablas.empleados, e.t("id"), Tablas.empleados.titulo(e)) { f, t ->
                val nom by calcular<Laboral.Nomina?>(null, f.toString()) { s.laboral.calcular(f, Suite.mesActual()) }
                nom?.let { x -> Titulo("Nómina de este mes"); Importe("Devengado", Formato.euros(x.devengado)); Importe("Seguridad Social", Formato.euros(x.cuotas.negate())); Importe("IRPF", Formato.euros(x.irpf.negate())); Importe("Líquido", Formato.euros(x.liquido), true); Importe("Coste para la empresa", Formato.euros(x.coste)); x.avisos.forEach { Nota(it) }
                    OutlinedButton({ t.hacer({ s.escribir("Nómina ${x.periodo} ${Tablas.empleados.titulo(f)}.pdf", Pdf.nomina(x, s.empresa)) }) { v.exportar(it) } }) { Text("Recibo en PDF") } }
            }
        } else {
            var mes by rememberSaveable { mutableStateOf(Suite.mesActual()) }
            val n = cambios(s)
            val l by calcular(emptyList(), mes, n) { s.almacen.listar("nominas").filter { it.t("periodo") == mes } }
            val t = rememberTarea()
            var hecho by remember { mutableStateOf("") }
            Pagina {
                Nota("Cálculo orientativo del régimen general con los tipos de 2026. No contempla pluses de convenio, bajas médicas, embargos ni altas o bajas a mitad de mes. Revísalo con tu asesoría antes de pagar.")
                Entrada(mes, { mes = it }, "Mes", ayuda = "AAAA-MM")
                Button({ hecho = ""; t.hacer({ s.procesarNominas(mes) }) { r -> hecho = "Guardado: ${r.lineas("archivos").replace("\n", ", ")}. ${r.t("aviso")}" } }, enabled = !t.ocupado) { Text(if (l.isEmpty()) "Procesar nóminas" else "Volver a procesar") }
                Estado(t)
                if (hecho.isNotEmpty()) Text(hecho)
                l.forEach { x -> Importe(x.t("nombre"), Formato.euros(x.t("liquido").toBigDecimal())) }
                fun suma(k: String): String = Formato.euros(l.fold(BigDecimal.ZERO) { a, x -> a + x.t(k).toBigDecimal() })
                if (l.isNotEmpty()) { HorizontalDivider(); Importe("Líquido total", suma("liquido"), true); Importe("IRPF a ingresar", suma("irpf")); Importe("Coste total", suma("coste")) }
            }
        }
    }
}

// ---- Navegador

@Composable
fun PantallaNavegador(v: Vista, nav: Navegacion, inicial: String = "") {
    val s = v.suite
    class Pest(var url: String, var titulo: String)
    val ps = remember { mutableStateListOf(Pest("", "Nueva")) }
    var i by remember { mutableIntStateOf(0) }
    var barra by remember { mutableStateOf("") }
    var leyendo by remember { mutableStateOf<JSONObject?>(null) }
    val t = rememberTarea()
    val motor = v.navegador
    val foco = androidx.compose.ui.platform.LocalFocusManager.current
    fun ir(x: String) {
        if (x.isBlank()) return
        foco.clearFocus() // cierra el teclado para que se vea la página
        val d = Web.destino(x); barra = d; leyendo = null
        if (motor != null) ps[i] = Pest(d, d.substringAfter("://")) else t.hacer({ Web.leer(d) }) { leyendo = it; barra = it.t("url"); ps[i] = Pest(it.t("url"), it.t("titulo")) }
    }
    LaunchedEffect(inicial) { if (inicial.isNotEmpty()) ir(inicial) }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Entrada(barra, { barra = it }, "Dirección o búsqueda", Modifier.weight(1f)); TextButton({ ir(barra) }) { Text("Ir") }
        }
        Pestanas(ps.map { it.titulo.take(18) } + "+", i) { k -> if (k == ps.size) { ps += Pest("", "Nueva") }; i = k; barra = ps[k].url; leyendo = null }
        Row(Modifier.padding(horizontal = 12.dp)) {
            if (ps.size > 1) TextButton({ ps.removeAt(i); i = maxOf(0, i - 1); barra = ps[i].url; leyendo = null }) { Text("Cerrar") }
            if (ps[i].url.isNotEmpty()) {
                if (motor != null) TextButton({ if (leyendo == null) t.hacer({ Web.leer(ps[i].url) }) { leyendo = it } else leyendo = null }) { Text(if (leyendo == null) "Modo lectura" else "Ver página") }
                else TextButton({ s.plataforma.abrirWeb(ps[i].url) }) { Text("Abrir en Firefox o tu navegador") }
                TextButton({ t.hacer({ s.guardar(Tablas.marcadores, JSONObject().put("titulo", ps[i].titulo.ifBlank { ps[i].url }).put("url", ps[i].url)) }) { t.mensaje = "Guardado en marcadores" } }) { Text("Guardar") }
            }
        }
        Estado(t)
        val l = leyendo
        when {
            l != null -> Pagina { Titulo(l.t("titulo")); Dato("", l.t("texto")); Titulo("Enlaces"); l.optJSONArray("enlaces")?.objetos()?.forEach { e -> TextButton({ ir(e.t("url")) }) { Text(e.t("texto")) } } }
            ps[i].url.isEmpty() || motor == null -> Lista(s, Tablas.marcadores, nuevo = null) { ir(it.t("url")) }
            else -> motor(ps[i].url, { u, ti -> ps[i] = Pest(u, ti.ifBlank { u.substringAfter("://") }); barra = u }, Modifier.weight(1f).fillMaxWidth())
        }
    }
}

// ---- Proyectos: el panel de todos los programas

/** Megas con una cifra, para decir cuánto ocupa o cuánto lleva una descarga. */
private fun megas(b: Long) = if (b >= 1_000_000_000) "%.1f GB".format(b / 1e9) else "${(b + 500_000) / 1_000_000} MB"

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PantallaProyectos(v: Vista, nav: Navegacion) {
    val s = v.suite
    val n = cambios(s)
    var vez by remember { mutableIntStateOf(0) }
    var carpeta by remember { mutableStateOf(s.general.t("datos_proyectos")) }
    var clave by remember { mutableStateOf("") }
    var ajustes by rememberSaveable { mutableStateOf(false) }
    val t = rememberTarea()
    // Mirar qué está instalado o en marcha toca disco y procesos: fuera del hilo de la pantalla.
    val l by calcular(emptyList<Pair<Proyecto, JSONObject>>(), n, vez) { s.proyectos.todos().map { it to s.estadoProyecto(it) } }
    val datos by calcular<Pair<Int, List<String>>?>(null, vez) { s.proyectos.volumenes()?.let { it.proyectos.size to it.faltan() } }
    // Lo que está en marcha puede cerrarse solo: se vuelve a mirar cada pocos segundos.
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(4000); if (l.any { it.second.optBoolean("en_marcha") }) vez++ } }
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Nota("Todos tus programas para ${s.proyectos.nombreSistema()}, en un solo panel: se traen, se abren y se cierran desde aquí. Cada uno sigue siendo su propio programa.")
                val d = datos
                Nota(when {
                    d == null -> "Sin datos sin conexión: cada proyecto se descarga de GitHub cuando lo pides."
                    d.second.isNotEmpty() -> "Datos sin conexión incompletos. Falta: ${d.second.joinToString()}."
                    else -> "Datos sin conexión: ${d.first} proyectos listos para instalar sin internet."
                })
                Estado(t)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({ v.importar(s.proyectos.datos) { vez++ } }) { Text("Traer volúmenes .dat") }
                    OutlinedButton({ nav.abrir("Proyectos propios") { Lista(s, Tablas.propios, nuevo = { nueva(v, nav, Tablas.propios) }) { f -> abrirFicha(v, nav, Tablas.propios, f.t("id"), Tablas.propios.titulo(f)) { _, _ -> } } } }) { Text("Proyectos propios") }
                    TextButton({ ajustes = !ajustes }) { Text(if (ajustes) "Ocultar ajustes" else "Ajustes") }
                }
                if (ajustes) {
                    if (!s.ecosistema) Entrada(carpeta, { carpeta = it }, "Carpeta de los volúmenes .dat", ayuda = "Si están en Descargas no hace falta: se encuentran solos")
                    Entrada(clave, { clave = it }, "Clave de GitHub", clave = true, ayuda = if (s.plataforma.secretos.leer("github") != null) "Ya hay una guardada. Déjalo vacío para no cambiarla" else "Solo hace falta para los proyectos privados")
                    Button({ t.hacer({ s.general = s.general.put("datos_proyectos", carpeta.trim()); if (clave.isNotBlank()) s.plataforma.secretos.guardar("github", clave.trim()) }) { clave = ""; vez++; t.mensaje = "Guardado" } }) { Text("Guardar") }
                }
            }
        }
        items(l, key = { it.first.id }) { (p, e) ->
            val estado = when { e.optBoolean("en_marcha") -> "En marcha"; e.optBoolean("instalado") -> "Instalado"; e.t("descargada").isNotEmpty() -> "Descargado"; p.privado -> "Privado"; p.soloFuente -> "Código"; else -> "" }
            Fila(p.nombre, p.resumen, estado) { nav.abrir(p.nombre) { FichaProyecto(v, p) { vez++ } } }
            HorizontalDivider()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FichaProyecto(v: Vista, p: Proyecto, alCambiar: () -> Unit) {
    val s = v.suite
    var vez by remember { mutableIntStateOf(0) }
    var avance by remember { mutableStateOf("") }
    var borrando by remember { mutableStateOf(false) }
    val t = rememberTarea()
    val e by calcular<JSONObject?>(null, vez) { s.estadoProyecto(p) }
    val hay by calcular<Result<JSONObject?>?>(null, vez) { runCatching { s.proyectos.publicado(p)?.json() } }
    fun hecho(m: String) { avance = ""; t.mensaje = m; vez++; alCambiar() }
    Pagina {
        Titulo(p.nombre); Text(p.resumen, style = MaterialTheme.typography.bodyLarge)
        if (p.lenguaje.isNotEmpty()) Dato("Hecho en", p.lenguaje)
        if (p.privado) Dato("Repositorio", "Privado: necesita tu clave de GitHub, en Ajustes de Proyectos")
        val h = hay
        Dato("Para ${s.proyectos.nombreSistema()}", when {
            p.soloFuente -> "Solo está su código"
            h == null -> "Mirando…"
            h.isFailure -> h.exceptionOrNull()?.message ?: "No se ha podido mirar"
            h.getOrNull() == null -> "No tiene versión para este sistema"
            else -> h.getOrNull()!!.let { "${it.t("version")}, ${megas(it.optLong("megas") * 1_000_000)}, de ${it.t("origen")}" }
        })
        e?.let { x ->
            if (x.t("descargada").isNotEmpty()) Dato("En este equipo", x.t("descargada") + if (x.optBoolean("en_marcha")) ", en marcha" else "")
            Estado(t); if (avance.isNotEmpty()) Nota(avance)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val puede = h?.getOrNull() != null
                if (x.optBoolean("en_marcha")) Button({ t.hacer({ s.plataforma.programas?.parar(p.id) }) { hecho("Cerrado") } }) { Text("Cerrar") }
                else if (x.optBoolean("instalado") || x.t("descargada").isNotEmpty()) Button({ t.hacer({ s.abrirProyecto(p.id) }) { hecho(it) } }, enabled = !t.ocupado) { Text("Abrir") }
                if (puede && x.t("descargada") != h?.getOrNull()?.t("version")) (if (x.t("descargada").isEmpty() && !x.optBoolean("instalado")) "Traer" else "Actualizar").let { que ->
                    Button({ t.hacer({ s.proyectos.descargar(p) { llevo, total -> avance = "${megas(llevo)} de ${megas(total)}" } }) { hecho("Listo. Ya se puede abrir") } }, enabled = !t.ocupado) { Text(que) }
                }
                OutlinedButton({ s.plataforma.abrirWeb(p.pagina) }) { Text("Página y manuales") }
                if (x.t("descargada").isNotEmpty() && !x.optBoolean("en_marcha")) TextButton({ borrando = true }, enabled = !t.ocupado) { Text("Borrar la descarga") }
            }
        }
        if (borrando) Confirmar("Borrar la descarga", "Se borra de este equipo lo descargado de ${p.nombre}. Lo que ya esté instalado no se toca.", "Borrar", { borrando = false }) { borrando = false; t.hacer({ s.proyectos.quitar(p) }) { hecho("Borrado") } }
    }
}
