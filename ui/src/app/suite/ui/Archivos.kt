package app.suite.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.suite.core.Archivos
import app.suite.core.Bloque
import app.suite.core.Buzon
import app.suite.core.ErrorHerramienta
import app.suite.core.EstadoAvatar
import app.suite.core.Excel
import app.suite.core.Imagen
import app.suite.core.PowerPoint
import app.suite.core.Suite
import app.suite.core.Word
import java.io.File
import org.json.JSONObject

// ---- Listas de archivos

private fun peso(b: Long) = if (b < 1_000_000) "${maxOf(1, b / 1000)} kB" else "%.1f MB".format(b / 1e6)

@Composable
private fun ListaArchivos(d: File, vez: Int, abrir: (File) -> Unit, cabecera: @Composable () -> Unit) {
    val l by calcular<List<File>?>(null, vez) { d.listFiles().orEmpty().filter { it.isFile }.sortedByDescending { it.lastModified() } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
        item { Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { cabecera(); if (l?.isEmpty() == true) Nota("Esta carpeta está vacía.") } }
        items(l.orEmpty(), key = { it.name }) { f -> Fila(f.name, peso(f.length())) { abrir(f) } }
    }
}

@Composable
private fun AccionesArchivo(v: Vista, nav: Navegacion, f: File) {
    var borrando by remember { mutableStateOf(false) }
    TextButton({ v.suite.plataforma.abrir(f) }) { Text("Abrir con otra app") }
    TextButton({ v.exportar(f) }) { Text("Guardar o compartir") }
    TextButton({ borrando = true }) { Text("Borrar") }
    if (borrando) Confirmar("¿Borrar ${f.name}?", "No se puede deshacer.", "Borrar", { borrando = false }) { f.delete(); nav.atras() }
}

// ---- Documentos

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaDocumentos(v: Vista, nav: Navegacion) {
    var vez by remember { mutableIntStateOf(0) }
    var creando by remember { mutableStateOf<String?>(null) }
    val t = rememberTarea()
    val ajenos by calcular(emptyList<JSONObject>(), vez) { v.suite.archivosAjenos() }
    ListaArchivos(v.suite.documentos, vez, { f -> nav.abrir(f.name) { Documento(v, nav, f) } }) {
        if (ajenos.isNotEmpty()) Fila("De las demás aplicaciones", "${ajenos.size} ${if (ajenos.size == 1) "archivo" else "archivos"}") { nav.abrir("De las demás aplicaciones") { Ajenos(v, nav, ajenos) { vez++ } } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("docx" to "Documento", "xlsx" to "Hoja de cálculo", "pptx" to "Presentación", "txt" to "Texto").forEach { (e, n) -> FilledTonalButton({ creando = e }) { Text(n) } }
            OutlinedButton({ v.importar(v.suite.documentos) { vez++ } }) { Text("Traer archivo") }
        }
        Estado(t)
    }
    creando?.let { e ->
        var n by remember { mutableStateOf("") }
        AlertDialog({ creando = null }, title = { Text("Nombre") }, text = { Entrada(n, { n = it }, "Nombre del archivo") }, dismissButton = { TextButton({ creando = null }) { Text("Cancelar") } }, confirmButton = {
            TextButton({ creando = null; t.hacer({ v.suite.crearDocumento("$n.$e", if (e == "docx") "# $n" else if (e == "pptx") "$n\nTexto" else "") }) { f -> vez++; nav.abrir(f.name) { Documento(v, nav, f) } } }, enabled = n.isNotBlank()) { Text("Crear") }
        })
    }
}

/** Facturas, nóminas o adjuntos que están en otras aplicaciones. Aquí se abre una copia. */
@Composable
private fun Ajenos(v: Vista, nav: Navegacion, l: List<JSONObject>, alTraer: () -> Unit) {
    val t = rememberTarea()
    LazyColumn(Modifier.fillMaxSize()) {
        item { Column(Modifier.padding(horizontal = 20.dp)) { Nota("Al abrir uno se guarda una copia en Documentos."); Estado(t) } }
        items(l, key = { it.t("nombre") }) { x -> val r = x.t("nombre")
            Fila(r.substringAfter('/'), listOfNotNull(app.suite.core.Seccion.deId(r.substringBefore('/'))?.titulo, peso(x.optLong("bytes"))).joinToString(", ")) {
                t.hacer({ v.suite.archivo(r).let { o -> Archivos.libre(v.suite.documentos, o.name).also { o.copyTo(it) } } }) { f -> alTraer(); nav.abrir(f.name) { Documento(v, nav, f) } }
            }
        }
    }
}

/** Los archivos que ha creado una aplicación que no es Documentos. */
@Composable
fun Creados(v: Vista, nav: Navegacion) = ListaArchivos(v.suite.documentos, 0, { f -> nav.abrir(f.name) { Column { AccionesArchivo(v, nav, f) } } }) {}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Documento(v: Vista, nav: Navegacion, f: File) {
    val t = rememberTarea()
    Column(Modifier.fillMaxSize()) {
        FlowRow(Modifier.padding(horizontal = 12.dp)) {
            if (f.extension.lowercase() in setOf("docx", "pptx", "txt", "md", "csv")) TextButton({ t.hacer({ v.suite.aPdf(f) }) { v.exportar(it) } }) { Text("Pasar a PDF") }
            AccionesArchivo(v, nav, f)
        }
        Estado(t)
        when (f.extension.lowercase()) {
            "docx" -> EditorWord(f); "xlsx" -> EditorExcel(f); "pptx" -> EditorPowerPoint(f); "txt", "md", "csv" -> EditorTexto(f)
            "pdf" -> Pagina { Nota("Los PDF se ven con la app que tengas para ello."); Button({ v.suite.plataforma.abrir(f) }) { Text("Ver el PDF") } }
            else -> Pagina { Nota("Este tipo de archivo se abre con otra app.") }
        }
    }
}

@Composable
private fun EditorTexto(f: File) {
    val t = rememberTarea()
    var x by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(f) { t.hacer({ if (f.length() > 1_000_000) throw ErrorHerramienta("Es demasiado grande para editarlo aquí."); f.readText() }) { x = it } }
    x?.let { s -> Pagina { Entrada(s, { x = it }, "Texto", lineas = 12); Estado(t); Button({ t.hacer({ f.writeText(s) }) { t.mensaje = "Guardado" } }) { Text("Guardar") } } } ?: Pagina { Estado(t) }
}

@Composable
private fun EditorWord(f: File) {
    val t = rememberTarea()
    var b by remember { mutableStateOf<List<Bloque>>(emptyList()) }
    val c = remember { mutableStateMapOf<Int, String>() }
    val nuevos = remember { mutableStateListOf<Bloque>() }
    var sel by remember { mutableIntStateOf(-1) }
    fun cargar() = t.hacer({ Word.leer(f) }) { b = it; c.clear(); nuevos.clear(); sel = -1 }
    LaunchedEffect(f) { cargar() }
    val estilos = listOf("P" to "Párrafo", "T1" to "Título", "T2" to "Subtítulo", "L" to "Lista")
    @Composable fun letra(e: String) = when (e) { "T1" -> MaterialTheme.typography.headlineMedium; "T2" -> MaterialTheme.typography.titleLarge; else -> MaterialTheme.typography.bodyLarge }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(b.size) { i -> val x = c[i] ?: b[i].texto
            if (sel == i) Entrada(x, { c[i] = it }, "Párrafo ${i + 1}", lineas = 2) else Text((if (b[i].estilo == "L") "•  " else "") + x.ifEmpty { " " }, Modifier.fillMaxWidth().clickable { sel = i }, style = letra(b[i].estilo)) }
        items(nuevos.size) { i -> Column { Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { estilos.forEach { (e, n) -> FilterChip(nuevos[i].estilo == e, { nuevos[i] = nuevos[i].copy(estilo = e) }, { Text(n) }) } }; Entrada(nuevos[i].texto, { nuevos[i] = nuevos[i].copy(texto = it) }, "Texto nuevo", lineas = 2) } }
        item { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (b.isNotEmpty()) Nota("Toca un párrafo para cambiarlo.")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({ nuevos += Bloque("P", "") }) { Text("Añadir párrafo") }; Button({ t.hacer({ Word.editar(f, c.toMap(), nuevos.toList().filter { it.texto.isNotBlank() }); Word.leer(f) }) { b = it; c.clear(); nuevos.clear(); sel = -1; t.mensaje = "Guardado" } }, enabled = c.isNotEmpty() || nuevos.isNotEmpty()) { Text("Guardar") } }
            Estado(t)
        } }
    }
}

/** Excel guarda 1.5; aquí se enseña y se escribe 1,5. */
private val NUMERO = Regex("-?\\d+\\.\\d+")
private fun decimal(t: String) = if (NUMERO.matches(t)) t.replace('.', ',') else t

@Composable
private fun EditorExcel(f: File) {
    val t = rememberTarea()
    var x by remember { mutableStateOf<Excel?>(null) }
    var hoja by remember { mutableIntStateOf(0) }
    var vez by remember { mutableIntStateOf(0) }
    var ref by remember { mutableStateOf("A1") }
    var texto by remember { mutableStateOf("") }
    LaunchedEffect(f) { t.hacer({ Excel.abrir(f) }) { x = it; texto = it.celda(0, "A1")?.let { c -> c.formula?.let { "=$it" } ?: decimal(c.valor) }.orEmpty() } }
    val e = x ?: return Pagina { Estado(t) }
    class Vista(val filas: Int, val cols: Int, val v: Map<String, String>)
    val vis by calcular(Vista(0, 0, emptyMap()), hoja, vez) { val (a, b) = e.tamano(hoja); val fs = minOf(a + 10, 500); val cs = minOf(maxOf(b + 2, 6), 52); Vista(fs, cs, HashMap<String, String>().also { m -> for (i in 1..minOf(a, 500)) for (j in 1..minOf(b, 52)) Excel.ref(i, j).let { r -> e.valor(hoja, r).let { v -> if (v.isNotEmpty()) m[r] = decimal(v) } } }) }
    fun elegir(r: String) { ref = r; texto = e.celda(hoja, r)?.let { c -> c.formula?.let { "=$it" } ?: decimal(c.valor) }.orEmpty() }
    Column {
        Pestanas(e.hojas, hoja) { hoja = it; elegir("A1") }
        Row(Modifier.padding(horizontal = 12.dp)) {
            Entrada(texto, { texto = it }, ref, Modifier.weight(1f), ayuda = "Las fórmulas empiezan por =. Por ejemplo, =SUMA(A1:A5)")
            TextButton({ t.hacer({ e.poner(hoja, ref, texto); e.guardar() }) { vez++; val (a, b) = Excel.pos(ref); elegir(Excel.ref(a + 1, b)) } }) { Text("Poner") }
        }
        Estado(t)
        val h = rememberScrollState()
        LazyColumn(Modifier.fillMaxSize()) {
            items(vis.filas + 1) { i ->
                Row(Modifier.horizontalScroll(h)) {
                    Text(if (i == 0) "" else "$i", Modifier.width(44.dp).padding(8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    for (j in 1..vis.cols) { val r = Excel.ref(maxOf(i, 1), j)
                        if (i == 0) Text(r.trimEnd('1'), Modifier.width(112.dp).padding(8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Surface(Modifier.width(112.dp).clickable { elegir(r) }, color = if (r == ref) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) { Text(vis.v[r].orEmpty(), Modifier.padding(8.dp).heightIn(min = 22.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium) } }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun EditorPowerPoint(f: File) {
    val t = rememberTarea()
    var d by remember { mutableStateOf<List<List<String>>>(emptyList()) }
    val c = remember { mutableStateMapOf<Pair<Int, Int>, String>() }
    LaunchedEffect(f) { t.hacer({ PowerPoint.leer(f) }) { d = it } }
    Pagina {
        d.forEachIndexed { i, ts -> Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerLow, shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("Diapositiva ${i + 1}", style = MaterialTheme.typography.labelLarge); ts.forEachIndexed { j, x -> Entrada(c[i to j] ?: x, { c[i to j] = it }, if (j == 0) "Título" else "Texto", lineas = if (j == 0) 1 else 3) } } } }
        Estado(t)
        Button({ t.hacer({ c.forEach { (k, x) -> PowerPoint.editar(f, k.first, k.second, x) }; PowerPoint.leer(f) }) { d = it; c.clear(); t.mensaje = "Guardado" } }, enabled = c.isNotEmpty()) { Text("Guardar") }
    }
}

// ---- Multimedia

private val IMAGENES = setOf("jpg", "jpeg", "png", "webp")
private val MEDIOS = setOf("mp4", "mov", "mkv", "webm", "m4a", "mp3", "aac", "wav", "ogg", "3gp")

@Composable
fun PantallaMultimedia(v: Vista, nav: Navegacion) {
    var vez by remember { mutableIntStateOf(0) }
    ListaArchivos(v.suite.multimedia, vez, { f -> nav.abrir(f.name) { when (f.extension.lowercase()) { in IMAGENES -> EditorImagen(v, nav, f); in MEDIOS -> EditorMedio(v, nav, f); else -> Column { AccionesArchivo(v, nav, f) } } } }) {
        Button({ v.importar(v.suite.multimedia) { vez++ } }) { Text("Traer fotos, audio o vídeo") }
        Nota("Los originales no se tocan: cada cambio se guarda en un archivo nuevo.")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorImagen(v: Vista, nav: Navegacion, f: File) {
    val s = v.suite
    val t = rememberTarea()
    val pasos = remember { mutableStateListOf<Imagen>() }
    var bri by remember { mutableFloatStateOf(0f) }; var con by remember { mutableFloatStateOf(0f) }; var sat by remember { mutableFloatStateOf(0f) }
    var recorte by remember { mutableStateOf("") }; var ancho by remember { mutableStateOf("") }
    LaunchedEffect(f) { t.hacer({ s.plataforma.imagenes.leer(f) }) { pasos += it } }
    val actual = pasos.lastOrNull()
    // La vista previa se calcula en pequeño: los deslizadores responden aunque la foto sea enorme.
    val previa by calcular(null, actual) { actual?.let { i -> val m = maxOf(i.ancho, i.alto); if (m > 900) i.redimensionar(maxOf(1, i.ancho * 900 / m), maxOf(1, i.alto * 900 / m)) else i } }
    val mapa by calcular(null, previa, bri.toInt(), con.toInt(), sat.toInt()) { previa?.let { v.dibujar(if (bri == 0f && con == 0f && sat == 0f) it else it.ajustar(bri.toInt(), con.toInt(), sat.toInt())) } }
    fun paso(x: (Imagen) -> Imagen) { val i = actual ?: return; t.hacer({ x(i) }) { pasos += it; if (pasos.size > 6) pasos.removeAt(1) } }
    Pagina {
        FlowRow { AccionesArchivo(v, nav, f) }
        mapa?.let { Image(it, f.name, Modifier.fillMaxWidth().heightIn(max = 420.dp)) }
        actual?.let { Nota("${it.ancho} × ${it.alto} píxeles") }
        Estado(t)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton({ paso { it.girar() } }) { Text("Girar") }; OutlinedButton({ paso { it.voltear() } }) { Text("Espejo") }
            Imagen.FILTROS.forEach { n -> OutlinedButton({ paso { it.filtro(n) } }) { Text(n.replaceFirstChar(Char::uppercase)) } }
            if (pasos.size > 1) TextButton({ pasos.removeAt(pasos.size - 1) }) { Text("Deshacer") }
        }
        listOf(Triple("Brillo", bri) { x: Float -> bri = x }, Triple("Contraste", con) { x: Float -> con = x }, Triple("Saturación", sat) { x: Float -> sat = x }).forEach { (n, x, f2) -> Column { Text("$n: ${x.toInt()}", style = MaterialTheme.typography.labelLarge); Slider(x, f2, valueRange = -100f..100f) } }
        if (bri != 0f || con != 0f || sat != 0f) OutlinedButton({ val (a, b, c) = Triple(bri.toInt(), con.toInt(), sat.toInt()); paso { it.ajustar(a, b, c) }; bri = 0f; con = 0f; sat = 0f }) { Text("Aplicar ajustes") }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Entrada(recorte, { recorte = it }, "Recortar bordes %", Modifier.weight(1f), ayuda = "izquierda arriba derecha abajo"); TextButton({ paso { i -> val b = recorte.split(Regex("[ ,;]+")).mapNotNull { it.toIntOrNull() }; if (b.size != 4 || b.any { it !in 0..95 } || b[0] + b[2] > 95 || b[1] + b[3] > 95) throw ErrorHerramienta("Escribe cuatro porcentajes, por ejemplo: 10 0 10 0"); i.recortar(i.ancho * b[0] / 100, i.alto * b[1] / 100, maxOf(1, i.ancho * (100 - b[0] - b[2]) / 100), maxOf(1, i.alto * (100 - b[1] - b[3]) / 100)) } }) { Text("Recortar") } }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Entrada(ancho, { ancho = it }, "Ancho nuevo en píxeles", Modifier.weight(1f)); TextButton({ paso { i -> val w = ancho.toIntOrNull() ?: throw ErrorHerramienta("Escribe un número."); i.redimensionar(w, maxOf(1, i.alto * w / i.ancho)) } }) { Text("Cambiar") } }
        Button({ val (a, b, c) = Triple(bri.toInt(), con.toInt(), sat.toInt()); t.hacer({ Archivos.libre(s.multimedia, f.name).also { d -> s.plataforma.imagenes.escribir(actual!!.ajustar(a, b, c), d) } }) { t.mensaje = "Guardada como ${it.name}" } }, enabled = actual != null && !t.ocupado) { Text("Guardar copia") }
    }
}

@Composable
private fun EditorMedio(v: Vista, nav: Navegacion, f: File) {
    val s = v.suite
    val t = rememberTarea()
    var a by remember { mutableStateOf("0") }; var b by remember { mutableStateOf("") }
    val sel = remember { mutableStateListOf(f.name) }
    Pagina {
        Column { AccionesArchivo(v, nav, f) }
        Button({ s.plataforma.abrir(f) }) { Text("Reproducir") }
        val m = s.plataforma.medios
        if (m == null) Nota("Para editar audio y vídeo, instala ffmpeg y vuelve a abrir la Suite. En Windows: winget install ffmpeg. En Linux: sudo apt install ffmpeg.")
        else {
            fun hacer(accion: String, fs: List<File> = listOf(f)) = t.hacer({ s.editarMedio(m, accion, fs, a.replace(',', '.').toDoubleOrNull() ?: 0.0, b.replace(',', '.').toDoubleOrNull() ?: 0.0) }) { t.mensaje = "Guardado como ${it.name}" }
            Titulo("Recortar")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Entrada(a, { a = it }, "Desde el segundo", Modifier.weight(1f)); Entrada(b, { b = it }, "Hasta el segundo", Modifier.weight(1f)) }
            OutlinedButton({ hacer("recortar") }, enabled = !t.ocupado) { Text("Recortar") }
            if (f.extension.lowercase() in setOf("mp4", "mov", "mkv", "webm", "3gp")) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { OutlinedButton({ hacer("extraer_audio") }, enabled = !t.ocupado) { Text("Sacar el audio") }; OutlinedButton({ hacer("quitar_audio") }, enabled = !t.ocupado) { Text("Quitar el audio") } }
            Titulo("Unir")
            s.multimedia.listFiles().orEmpty().filter { it.extension.equals(f.extension, true) }.forEach { x -> FilterChip(x.name in sel, { if (x.name in sel) sel -= x.name else sel += x.name }, { Text(if (x.name in sel) "${sel.indexOf(x.name) + 1}. ${x.name}" else x.name) }) }
            OutlinedButton({ hacer("unir", sel.map { File(s.multimedia, it) }) }, enabled = sel.size > 1 && !t.ocupado) { Text("Unir en ese orden") }
        }
        Estado(t)
    }
}

// ---- Correo

fun escribir(v: Vista, nav: Navegacion, m: JSONObject) {
    if (v.suite.tiene(app.suite.core.Seccion.CORREO)) nav.abrir(if (m.has("en_respuesta_a")) "Responder" else "Correo nuevo") { if (v.suite.cuentas().isEmpty()) Pagina { Text("Antes de escribir, añade una cuenta de correo.") } else Redactar(v, nav, m) }
    else irA(v, nav, app.suite.core.Seccion.CORREO, JSONObject().put("redactar", m))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaCorreo(v: Vista, nav: Navegacion) {
    val s = v.suite
    val n = cambios(s)
    val cs = remember(n) { s.cuentas() }
    if (cs.isEmpty()) return Pagina { Avatar(v, "correo", EstadoAvatar.REPOSO, 120.dp); Text("Añade una cuenta para empezar. Funciona con cualquier correo que admita IMAP."); Button({ nav.abrir("Cuenta de correo") { Cuenta(v, nav, JSONObject()) } }) { Text("Añadir cuenta") } }
    var cuenta by rememberSaveable { mutableStateOf("") } // vacía: todas las bandejas juntas
    var carpeta by rememberSaveable { mutableStateOf("INBOX") }
    var busca by rememberSaveable { mutableStateOf("") }
    var vez by remember { mutableIntStateOf(0) }
    var l by remember { mutableStateOf<List<JSONObject>>(emptyList()) }
    var cuantos by remember { mutableIntStateOf(50) }
    val t = rememberTarea()
    LaunchedEffect(cuenta, carpeta, vez, cuantos) {
        while (t.ocupado) kotlinx.coroutines.delay(50)
        t.hacer({
            val errores = ArrayList<String>()
            val r = (if (cuenta.isEmpty()) cs.map { it.t("id") } else listOf(cuenta)).flatMap { c -> try { s.buzon(c).listar(carpeta, busca, cuantos) } catch (e: ErrorHerramienta) { errores += e.message!!; emptyList() } }.sortedByDescending { it.t("fecha") }
            r to errores.joinToString("\n")
        }) { (r, e) -> l = r; t.mensaje = e }
    }
    val carpetas by calcular(listOf("INBOX"), cuenta) { if (cuenta.isEmpty()) listOf("INBOX") else s.buzon(cuenta).carpetas() }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pestanas(listOf("Todas") + cs.map { it.t("correo") } + "+", cs.indexOfFirst { it.t("id") == cuenta } + 1) { i -> if (i == cs.size + 1) nav.abrir("Cuenta de correo") { Cuenta(v, nav, JSONObject()) } else { cuenta = if (i == 0) "" else cs[i - 1].t("id"); carpeta = "INBOX" } }
                    if (cuenta.isNotEmpty()) Pestanas(carpetas.map { if (it.equals("INBOX", true)) "Recibidos" else it }, carpetas.indexOf(carpeta)) { carpeta = carpetas[it] }
                    Row(Modifier.padding(horizontal = 16.dp)) { Entrada(busca, { busca = it }, "Buscar en la carpeta", Modifier.weight(1f)); TextButton({ vez++ }) { Text(if (busca.isBlank()) "Actualizar" else "Buscar") } }
                    if (cuenta.isNotEmpty()) TextButton({ nav.abrir("Cuenta de correo") { Cuenta(v, nav, cs.first { it.t("id") == cuenta }) } }, Modifier.padding(horizontal = 8.dp)) { Text("Ajustes de la cuenta") }
                    Box(Modifier.padding(horizontal = 16.dp)) { Estado(t) }
                }
            }
            items(l, key = { it.t("cuenta") + it.t("carpeta") + it.t("id") }) { m ->
                Column(Modifier.fillMaxWidth().clickable { nav.abrir(m.t("asunto")) { Mensaje(v, nav, m) { vez++ } } }.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    val p = if (m.optBoolean("leido")) FontWeight.Normal else FontWeight.Bold
                    Row { Text((if (m.optBoolean("destacado")) "★ " else "") + m.t("de").substringBefore(" <"), Modifier.weight(1f), fontWeight = p, maxLines = 1, overflow = TextOverflow.Ellipsis); Text(m.t("fecha").take(10).let { app.suite.core.Formato.dia(it) }, style = MaterialTheme.typography.bodySmall) }
                    Text(m.t("asunto") + if (m.optBoolean("adjuntos")) " (con adjuntos)" else "", maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = p, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (l.size >= cuantos) item { TextButton({ cuantos += 50 }, Modifier.padding(horizontal = 12.dp)) { Text("Ver más") } }
        }
        androidx.compose.material3.ExtendedFloatingActionButton({ escribir(v, nav, JSONObject().put("cuenta", cuenta)) }, Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(20.dp)) { Text("Escribir") }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Mensaje(v: Vista, nav: Navegacion, m: JSONObject, alCambiar: () -> Unit) {
    val s = v.suite
    val t = rememberTarea()
    var x by remember { mutableStateOf<JSONObject?>(null) }
    var moviendo by remember { mutableStateOf<List<String>?>(null) }
    val c = m.t("cuenta"); val car = m.t("carpeta"); val id = m.t("id")
    LaunchedEffect(id) { t.hacer({ s.buzon(c).leer(car, id) }) { x = it; if (!m.optBoolean("leido")) alCambiar() } }
    Pagina {
        Estado(t)
        x?.let { r ->
            Dato("De", r.t("de")); Dato("Para", r.t("para")); Dato("Copia", r.t("cc"))
            fun citar() = "\n\n${r.t("de")} escribió:\n" + r.t("texto").lines().joinToString("\n") { "> $it" }
            fun re(p: String) = if (r.t("asunto").startsWith(p, true)) r.t("asunto") else "$p ${r.t("asunto")}"
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ escribir(v, nav, JSONObject().put("cuenta", c).put("para", r.t("responder_a").ifEmpty { r.t("de") }).put("asunto", re("Re:")).put("texto", citar()).put("en_respuesta_a", r.t("message_id"))) }) { Text("Responder") }
                if (r.t("cc").isNotEmpty() || ',' in r.t("para")) OutlinedButton({ escribir(v, nav, JSONObject().put("cuenta", c).put("para", r.t("de")).put("cc", listOf(r.t("para"), r.t("cc")).flatMap { it.split(", ") }.filter { it.isNotBlank() && !it.contains(c, true) }.joinToString(", ")).put("asunto", re("Re:")).put("texto", citar()).put("en_respuesta_a", r.t("message_id"))) }) { Text("A todos") }
                OutlinedButton({ escribir(v, nav, JSONObject().put("cuenta", c).put("asunto", re("Fwd:")).put("texto", citar())) }) { Text("Reenviar") }
                OutlinedButton({ val d = !r.optBoolean("destacado"); t.hacer({ s.buzon(c).marcar(car, id, destacado = d) }) { x = JSONObject(r.toString()).put("destacado", d); alCambiar() } }) { Text(if (r.optBoolean("destacado")) "Quitar estrella" else "Destacar") }
                OutlinedButton({ t.hacer({ s.buzon(c).marcar(car, id, leido = false) }) { alCambiar(); nav.atras() } }) { Text("No leído") }
                OutlinedButton({ t.hacer({ s.buzon(c).carpetas() - car }) { moviendo = it } }) { Text("Mover") }
                OutlinedButton({ t.hacer({ s.buzon(c).borrar(car, id) }) { alCambiar(); nav.atras() } }) { Text("Borrar") }
            }
            r.optJSONArray("adjuntos")?.objetos()?.forEachIndexed { i, a -> TextButton({ t.hacer({ s.buzon(c).adjunto(car, id, i, s.documentos) }) { f -> t.mensaje = "Guardado en Documentos: ${f.name}" } }) { Text("Guardar ${a.t("nombre")} (${peso(a.optLong("bytes"))})") } }
            HorizontalDivider()
            androidx.compose.foundation.text.selection.SelectionContainer { Text(r.t("texto").ifEmpty { "(sin texto)" }) }
        }
    }
    moviendo?.let { cs -> AlertDialog({ moviendo = null }, title = { Text("Mover a") }, confirmButton = { TextButton({ moviendo = null }) { Text("Cancelar") } }, text = { LazyColumn(Modifier.heightIn(max = 320.dp)) { items(cs) { d -> Fila(d) { moviendo = null; t.hacer({ s.buzon(c).mover(car, id, d) }) { alCambiar(); nav.atras() } } } } }) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Redactar(v: Vista, nav: Navegacion, m: JSONObject) {
    val s = v.suite
    val t = rememberTarea()
    val cs = remember { s.cuentas() }
    var cuenta by remember { mutableStateOf(cs.find { it.t("id") == m.t("cuenta") || it.t("correo") == m.t("cuenta") } ?: cs.first()) }
    val c = remember { mutableStateMapOf("para" to m.t("para"), "cc" to m.t("cc"), "cco" to "", "asunto" to m.t("asunto"), "texto" to m.t("texto")) }
    val adj = remember { mutableStateListOf<File>() }
    LaunchedEffect(m) { m.t("adjuntos").split('|').filter(String::isNotBlank).takeIf { it.isNotEmpty() }?.let { l -> t.hacer({ l.map { s.archivo(it.trim()) } }) { adj += it } } }
    fun hecho() = JSONObject().also { o -> c.forEach { (k, x) -> o.put(k, x) } }.put("en_respuesta_a", m.t("en_respuesta_a"))
    Pagina {
        if (cs.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { cs.forEach { x -> FilterChip(cuenta.t("id") == x.t("id"), { cuenta = x }, { Text(x.t("correo")) }) } }
        listOf("para" to "Para", "cc" to "Copia", "cco" to "Copia oculta", "asunto" to "Asunto").forEach { (k, e) -> Entrada(c[k]!!, { c[k] = it }, e) }
        Entrada(c["texto"]!!, { c["texto"] = it }, "Mensaje", lineas = 10)
        adj.forEach { f -> Row { Text(f.name, Modifier.weight(1f)); TextButton({ adj -= f }) { Text("Quitar") } } }
        OutlinedButton({ v.importar(s.documentos) { adj += it } }) { Text("Adjuntar") }
        Estado(t)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button({ val x = hecho(); t.hacer({ s.buzon(cuenta.t("id")).enviar(x, adj.toList()) }) { nav.atras() } }, enabled = !t.ocupado && c["para"]!!.isNotBlank()) { Text("Enviar") }
            OutlinedButton({ val x = hecho(); t.hacer({ s.buzon(cuenta.t("id")).borrador(x, adj.toList()) }) { nav.atras() } }, enabled = !t.ocupado) { Text("Guardar borrador") }
        }
    }
}

@Composable
private fun Cuenta(v: Vista, nav: Navegacion, x: JSONObject) {
    val c = remember { mutableStateMapOf<String, String>().apply { listOf("correo", "nombre", "usuario", "imap", "imap_puerto", "smtp", "smtp_puerto").forEach { put(it, x.t(it)) } } }
    var clave by remember { mutableStateOf("") }
    var mas by remember { mutableStateOf(x.has("id")) }
    var quitando by remember { mutableStateOf(false) }
    val t = rememberTarea()
    Pagina {
        Entrada(c["correo"]!!, { c["correo"] = it; if ('@' in it) Buzon.servidores(it.trim()).let { s -> s.keys().forEach { k -> c[k] = s.t(k) } } }, "Dirección de correo")
        Entrada(c["nombre"]!!, { c["nombre"] = it }, "Tu nombre")
        Entrada(clave, { clave = it }, "Contraseña", clave = true, ayuda = "Gmail, Outlook y Yahoo piden una contraseña de aplicación, que se crea en la web de tu cuenta")
        if (!mas) TextButton({ mas = true }) { Text("Ver servidores") } else {
            Entrada(c["usuario"]!!, { c["usuario"] = it }, "Usuario", ayuda = "Vacío si es la propia dirección")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Entrada(c["imap"]!!, { c["imap"] = it }, "Servidor de entrada (IMAP)", Modifier.weight(2f)); Entrada(c["imap_puerto"]!!, { c["imap_puerto"] = it }, "Puerto", Modifier.weight(1f)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Entrada(c["smtp"]!!, { c["smtp"] = it }, "Servidor de salida (SMTP)", Modifier.weight(2f)); Entrada(c["smtp_puerto"]!!, { c["smtp_puerto"] = it }, "Puerto", Modifier.weight(1f)) }
        }
        Estado(t)
        Button({ t.hacer({
            val o = JSONObject().put("id", x.t("id")); c.forEach { (k, y) -> o.put(k, if (k.endsWith("puerto")) y.trim().toIntOrNull() ?: throw ErrorHerramienta("El puerto tiene que ser un número.") else y.trim()) }
            v.suite.guardarCuenta(o, clave.ifEmpty { v.suite.plataforma.secretos.leer("correo:${x.t("id")}").orEmpty() })
        }) { nav.atras() } }, enabled = !t.ocupado && c["correo"]!!.contains('@') && (clave.isNotEmpty() || x.has("id"))) { Text("Comprobar y guardar") }
        if (x.has("id")) TextButton({ quitando = true }) { Text("Quitar esta cuenta") }
    }
    if (quitando) Confirmar("¿Quitar ${x.t("correo")}?", "Los mensajes siguen en el servidor.", "Quitar", { quitando = false }) { t.hacer({ v.suite.borrarCuenta(x.t("id")) }) { nav.atras() } }
}
