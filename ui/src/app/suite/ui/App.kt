package app.suite.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.suite.core.Almacen
import app.suite.core.EstadoAvatar
import app.suite.core.Formato
import app.suite.core.Pendiente
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Seccion
import app.suite.core.Suite
import app.suite.core.Tablas
import java.math.BigDecimal
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Dónde está la persona. Cada pantalla abierta desde otra se apila encima. */
sealed interface Ruta {
    data object Inicio : Ruta
    data object Charla : Ruta
    data object Ajustes : Ruta
    data object Chequeo : Ruta
    data class De(val s: Seccion) : Ruta
    data class Pantalla(val titulo: String, val contenido: @Composable () -> Unit) : Ruta
}

class Navegacion(inicio: Ruta) {
    val pila = mutableStateListOf(inicio)
    fun abrir(r: Ruta) { pila += r }
    fun abrir(titulo: String, c: @Composable () -> Unit) { pila += Ruta.Pantalla(titulo, c) }
    fun raiz(r: Ruta) { pila.clear(); pila += Ruta.Inicio; if (r != Ruta.Inicio) pila += r }
    fun atras() { if (pila.size > 1) pila.removeAt(pila.size - 1) }
}

@Composable
fun App(v: Vista, inicio: Ruta = Ruta.Inicio, chequear: Boolean = true) {
    Tema {
        val nav = remember { Navegacion(Ruta.Inicio).also { if (inicio != Ruta.Inicio) it.abrir(inicio) } }
        val charla = remember { Charla(v.suite) }
        var arrancando by remember { mutableStateOf(chequear && v.autochequeo.ultimo.isEmpty()) }
        v.Atras(nav.pila.size > 1) { nav.atras() }
        Pedidos(v, nav)
        Scaffold { borde ->
            BoxWithConstraints(Modifier.padding(borde).fillMaxSize().imePadding()) {
                if (arrancando) { Chequeo(v, true) { arrancando = false }; return@BoxWithConstraints }
                val ancho = maxWidth >= 900.dp && !v.suite.ecosistema
                Row {
                    if (ancho && !v.suite.ecosistema) Lateral(v, nav)
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        val r = nav.pila.last()
                        if (nav.pila.size > 1) Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!ancho || nav.pila.size > 2) TextButton({ nav.atras() }) { Text("Atrás") }
                            Text(when (r) { is Ruta.De -> r.s.titulo; is Ruta.Pantalla -> r.titulo; Ruta.Charla -> "Asistente"; Ruta.Ajustes -> "Ajustes"; Ruta.Chequeo -> "Autochequeo"; Ruta.Inicio -> "" },
                                Modifier.weight(1f).padding(start = if (ancho && nav.pila.size == 2) 20.dp else 4.dp), style = MaterialTheme.typography.headlineSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        when (r) {
                            Ruta.Inicio -> sola(v.suite)?.let { x -> Sola(v, nav, x) } ?: Inicio(v, nav, charla, !ancho)
                            Ruta.Charla -> PantallaCharla(v, nav, charla)
                            Ruta.Ajustes -> Ajustes(v, nav)
                            Ruta.Chequeo -> Chequeo(v, false) { nav.atras() }
                            is Ruta.De -> ContenidoSeccion(v, nav, r.s)
                            is Ruta.Pantalla -> r.contenido()
                        }
                    }
                }
            }
        }
        Pendientes(v.suite)
    }
}

/** La sección de una aplicación que no es Agente, o null si esto es Agente o la suite completa. */
private fun sola(s: Suite): Seccion? = s.secciones.singleOrNull()?.takeIf { it != Seccion.ASISTENTE }

/** Una aplicación con una sola sección: su pantalla, y los ajustes arriba. */
@Composable
private fun Sola(v: Vista, nav: Navegacion, x: Seccion) = Column(Modifier.fillMaxSize()) {
    val e = estados(v.suite)
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(v, x.id, e[x] ?: EstadoAvatar.REPOSO, 40.dp)
        Text(x.titulo, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        TextButton({ nav.abrir(Ruta.Ajustes) }) { Text("Ajustes") }
    }
    ContenidoSeccion(v, nav, x)
}

/** Abre una sección aquí o, si es de otra aplicación, en la suya. */
fun irA(v: Vista, nav: Navegacion, s: Seccion, que: org.json.JSONObject = org.json.JSONObject()) {
    if (v.suite.tiene(s)) nav.abrir(Ruta.De(s)) else kotlin.concurrent.thread { runCatching { v.suite.vecinos.mostrar(s, que) } }
}

/** Lo que otra aplicación pide enseñar: un correo a medio escribir o una página. */
@Composable
private fun Pedidos(v: Vista, nav: Navegacion) {
    val s = v.suite
    var n by remember { mutableIntStateOf(0) }
    val ambito = rememberCoroutineScope()
    DisposableEffect(s) {
        val f: () -> Unit = { ambito.launch(Dispatchers.Main) { n++ } }
        s.alPedir += f
        onDispose { s.alPedir -= f }
    }
    LaunchedEffect(n) {
        val p = s.pedido ?: return@LaunchedEffect
        s.pedido = null
        p.optJSONObject("redactar")?.let { nav.raiz(Ruta.Inicio); escribir(v, nav, it) }
        p.t("url").takeIf { it.isNotEmpty() }?.let { u -> nav.raiz(Ruta.Inicio); nav.abrir("Página") { PantallaNavegador(v, nav, u) } }
    }
}

@Composable
private fun Lateral(v: Vista, nav: Navegacion) {
    val e = estados(v.suite)
    val actual = nav.pila.getOrNull(1)
    Surface(Modifier.width(232.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        LazyColumn(contentPadding = PaddingValues(12.dp)) {
            @Composable fun Opcion(t: String, id: String?, r: Ruta, estado: EstadoAvatar = EstadoAvatar.REPOSO) {
                Surface(shape = RoundedCornerShape(12.dp), color = if (actual == r || actual == null && r == Ruta.Inicio) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent) {
                    Row(Modifier.fillMaxWidth().clickable { nav.raiz(r) }.padding(8.dp).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (id != null) Avatar(v, id, estado, 32.dp)
                        Text(t, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            item { Opcion("Inicio", null, Ruta.Inicio) }
            item { Opcion("Asistente", "asistente", Ruta.Charla) }
            items(Seccion.deOficina) { s -> Opcion(s.titulo, s.id, Ruta.De(s), e[s] ?: EstadoAvatar.REPOSO) }
            item { Opcion("Ajustes", null, Ruta.Ajustes) }
        }
    }
}

// ---- Inicio

private const val DESCARGAS = "https://github.com/JosebaMuro/suite-android/releases/latest"

private class Hoy(val citas: List<String>, val tareas: List<String>, val cumples: List<String>, val avisos: List<Pair<String, Seccion>>)

private fun hoy(s: Suite): Hoy {
    // Cada dato puede venir de otra aplicación: si una no está o no contesta, se enseña lo demás.
    val d = runCatching { s.secretaria.dia(LocalDate.now()) }.getOrElse { org.json.JSONObject().put("citas", org.json.JSONArray()).put("tareas", org.json.JSONArray()).put("cumpleanos", org.json.JSONArray()) }
    val av = ArrayList<Pair<String, Seccion>>()
    val pend = runCatching { s.almacen.listar("ventas").map(s.gestion::pendiente).filter { it.signum() != 0 } }.getOrDefault(emptyList())
    if (pend.isNotEmpty()) av += "${pend.size} ${if (pend.size == 1) "factura" else "facturas"} sin cobrar, ${Formato.euros(pend.fold(BigDecimal.ZERO, BigDecimal::add))}" to Seccion.FACTURACION
    runCatching { s.gestion.bajoMinimos().size }.getOrDefault(0).let { if (it > 0) av += "$it ${if (it == 1) "artículo" else "artículos"} por debajo del mínimo" to Seccion.INVENTARIO }
    if (s.empresa.t("nombre").isNotEmpty() && s.alcanza(Seccion.FISCAL)) s.fiscal.calendario(s.territorio, LocalDate.now(), 20).firstOrNull()?.let { av += "Modelo ${it.t("modelo")} antes del ${Formato.dia(it.t("fecha"))}" to Seccion.FISCAL }
    return Hoy(d.getJSONArray("citas").objetos().map { "${it.t("hora")} ${it.t("asunto")}".trim() }, d.getJSONArray("tareas").objetos().map { it.t("tarea") }, (0 until d.getJSONArray("cumpleanos").length()).map { d.getJSONArray("cumpleanos").getString(it) }, av)
}

@Composable
private fun Inicio(v: Vista, nav: Navegacion, charla: Charla, rejilla: Boolean) {
    val s = v.suite
    val n = cambios(s)
    val h by calcular<Hoy?>(null, n) { hoy(s) }
    val hay = remember(n) { Seccion.deOficina.filter(s::alcanza) }
    val e = estados(s)
    var pregunta by remember { mutableStateOf("") }
    fun preguntar(t: String) { charla.globos += Charla.Globo(true, t); nav.abrir(Ruta.Charla) }
    LazyVerticalGrid(GridCells.Adaptive(if (rejilla) 104.dp else 320.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Avatar(v, "asistente", EstadoAvatar.REPOSO, 72.dp, Modifier.clickable { nav.abrir(Ruta.Charla) })
                    Text(Formato.diaLargo(LocalDate.now()).replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.headlineMedium)
                }
                OutlinedTextField(pregunta, { pregunta = it }, Modifier.fillMaxWidth(), placeholder = { Text("Pide algo a tu asistente") }, maxLines = 4,
                    trailingIcon = { Row {
                        if (pregunta.isBlank()) v.dictar?.let { d -> TextButton({ d { t -> if (t.isNotBlank()) preguntar(t) } }) { Text("Dictar") } }
                        else TextButton({ preguntar(pregunta.trim()) }) { Text("Enviar") }
                    } })
                h?.let { x ->
                    if (x.citas.isEmpty() && x.tareas.isEmpty() && x.cumples.isEmpty() && x.avisos.isEmpty()) Nota("No tienes nada pendiente para hoy.")
                    if (x.citas.isNotEmpty()) Grupo("Citas", x.citas) { irA(v, nav, Seccion.CONTACTOS) }
                    if (x.tareas.isNotEmpty()) Grupo("Tareas", x.tareas) { irA(v, nav, Seccion.CONTACTOS) }
                    if (x.cumples.isNotEmpty()) Grupo("Cumpleaños", x.cumples) { irA(v, nav, Seccion.CONTACTOS) }
                    x.avisos.forEach { (t, sec) -> Text(t, Modifier.fillMaxWidth().clickable { irA(v, nav, sec) }.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.primary) }
                }
            }
        }
        if (rejilla) items(hay, key = { it.id }) { x ->
            Column(Modifier.clickable { irA(v, nav, x) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(v, x.id, e[x] ?: EstadoAvatar.REPOSO, 92.dp)
                Text(x.titulo, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            }
        }
        if (s.ecosistema && hay.size < Seccion.deOficina.size) item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                if (hay.isEmpty()) Text("Instala las aplicaciones que necesites. El asistente trabaja con las que haya.", style = MaterialTheme.typography.bodyLarge)
                Nota("Sin instalar: ${Seccion.deOficina.filter { it !in hay }.joinToString { it.titulo }}.")
                TextButton({ s.plataforma.abrirWeb(DESCARGAS) }) { Text("Ver las descargas") }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            val mal = v.autochequeo.ultimo.values.count { it.salud != Salud.BIEN }
            Row { if (rejilla) TextButton({ nav.abrir(Ruta.Ajustes) }) { Text("Ajustes") }; TextButton({ nav.abrir(Ruta.Chequeo) }) { Text(if (mal == 0) "Autochequeo: todo bien" else "Autochequeo: $mal ${if (mal == 1) "aviso" else "avisos"}") } }
        }
    }
}

@Composable
private fun Grupo(t: String, l: List<String>, abrir: () -> Unit) = Surface(Modifier.fillMaxWidth().clickable(onClick = abrir), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(t, style = MaterialTheme.typography.titleMedium)
        l.take(5).forEach { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        if (l.size > 5) Nota("y ${l.size - 5} más")
    }
}

// ---- Asistente

@Composable
private fun PantallaCharla(v: Vista, nav: Navegacion, c: Charla) {
    var texto by remember { mutableStateOf("") }
    var haciendo by remember { mutableStateOf<String?>(null) }
    var leer by remember { mutableStateOf(false) }
    val tarea = rememberTarea()
    val lista = rememberLazyListState()
    fun enviar() {
        val t = c.globos.last().texto
        tarea.hacer({ haciendo = "Pensando"; c.preguntar(t) { h -> haciendo = v.suite.nucleo.titulo(h) } }) { r -> c.globos += Charla.Globo(false, r); if (leer) v.hablar?.invoke(r) }
    }
    // Si se llega aquí con una pregunta ya escrita, se lanza sola.
    LaunchedEffect(c.globos.size) {
        if (c.globos.isNotEmpty()) lista.animateScrollToItem(c.globos.size - 1)
        if (c.globos.lastOrNull()?.persona == true && !tarea.ocupado && tarea.mensaje.isEmpty()) enviar()
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 12.dp)) {
            TextButton({ c.nuevo(); tarea.mensaje = "" }, enabled = !tarea.ocupado) { Text("Nueva") }
            TextButton({ nav.abrir("Memoria") { Memoria(v.suite) } }) { Text("Memoria") }
            TextButton({ nav.abrir("Rutinas") { Rutinas(v, nav) } }) { Text("Rutinas") }
            if (v.hablar != null) TextButton({ leer = !leer }) { Text(if (leer) "Voz: sí" else "Voz: no") }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), lista, contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (c.globos.isEmpty()) item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Avatar(v, "asistente", EstadoAvatar.REPOSO, 120.dp)
                    Text("¿En qué te ayudo?", style = MaterialTheme.typography.headlineSmall)
                    listOf("¿Qué tengo hoy?", "Búscame un hueco de una hora mañana", "¿Qué facturas están sin cobrar?", "Resume los correos de hoy").forEach { x -> OutlinedButton({ c.globos += Charla.Globo(true, x) }) { Text(x) } }
                }
            }
            items(c.globos.size) { i ->
                val g = c.globos[i]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (g.persona) Arrangement.End else Arrangement.Start) {
                    Surface(Modifier.padding(start = if (g.persona) 48.dp else 0.dp), shape = RoundedCornerShape(18.dp), color = if (g.persona) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow) {
                        SelectionContainer { Text(g.texto, Modifier.padding(14.dp)) }
                    }
                }
            }
            if (tarea.ocupado) item { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { Avatar(v, "asistente", if (haciendo == "Pensando") EstadoAvatar.TRABAJANDO else EstadoAvatar.CREANDO, 56.dp); Nota("${haciendo.orEmpty()}…") } }
            if (tarea.mensaje.isNotEmpty()) item {
                Column { Text(tarea.mensaje, color = MaterialTheme.colorScheme.error); Row { TextButton({ enviar() }) { Text("Reintentar") }; TextButton({ nav.abrir(Ruta.Ajustes) }) { Text("Ajustes del modelo") } } }
            }
        }
        OutlinedTextField(texto, { texto = it }, Modifier.fillMaxWidth().padding(16.dp), placeholder = { Text("Escribe aquí") }, maxLines = 5, trailingIcon = {
            if (texto.isBlank() && v.dictar != null) TextButton({ v.dictar!! { t -> if (t.isNotBlank() && !tarea.ocupado) { tarea.mensaje = ""; c.globos += Charla.Globo(true, t) } } }) { Text("Dictar") }
            else TextButton({ tarea.mensaje = ""; c.globos += Charla.Globo(true, texto.trim()); texto = "" }, enabled = texto.isNotBlank() && !tarea.ocupado) { Text("Enviar") }
        })
    }
}

@Composable
private fun Memoria(s: Suite) {
    val n = cambios(s)
    val l by calcular(emptyList(), n) { s.secretaria.recuerdos().asReversed() }
    var nuevo by remember { mutableStateOf("") }
    val t = rememberTarea()
    Pagina {
        Nota("El asistente tiene en cuenta estas notas al contestar. También las guarda él si le dices «recuerda que…».")
        Entrada(nuevo, { nuevo = it }, "Algo que deba recordar", lineas = 2)
        Button({ t.hacer({ s.secretaria.recordar(nuevo) }) { nuevo = "" } }, enabled = nuevo.isNotBlank()) { Text("Guardar") }
        Estado(t)
        l.forEach { r -> Row(verticalAlignment = Alignment.CenterVertically) { Text(r.t("texto"), Modifier.weight(1f)); TextButton({ t.hacer({ s.almacen.borrar("memoria", r.t("id")) }) }) { Text("Olvidar") } } }
    }
}

@Composable
private fun Rutinas(v: Vista, nav: Navegacion) {
    val s = v.suite
    val n = cambios(s)
    val l by calcular(emptyList(), n) { s.buscar(Tablas.rutinas, "") }
    val inf by calcular(emptyList(), n) { s.secretaria.informes().take(20) }
    val t = rememberTarea()
    Pagina {
        Nota("El asistente las hace solo a su hora. Pueden leer y preparar borradores, pero nunca enviar, llamar, emitir ni borrar. Funcionan con la app abierta o con el servidor de agentes encendido.")
        l.forEach { r -> Fila(r.t("nombre"), Tablas.rutinas.resumen(r)) { nav.abrir(r.t("nombre")) { Editor(v, nav, Tablas.rutinas, r) } } }
        Button({ nav.abrir("Nueva rutina") { Editor(v, nav, Tablas.rutinas, org.json.JSONObject().put("hora", "08:00").put("dias", "Laborables")) } }) { Text("Añadir rutina") }
        if (l.isEmpty()) OutlinedButton({ t.hacer({ s.guardar(Tablas.rutinas, org.json.JSONObject().put("nombre", "Resumen de la mañana").put("hora", "08:00").put("dias", "Laborables").put("peticion", "Resume mi agenda y mis tareas de hoy, los correos sin leer importantes y lo que esté sin cobrar.")) }) }) { Text("Crear un resumen cada mañana") }
        Estado(t)
        if (inf.isNotEmpty()) Titulo("Lo que ha hecho")
        inf.forEach { i -> Dato("${i.t("rutina")}, ${i.t("momento").replace('T', ' ').take(16)}", i.t("texto")) }
    }
}

// ---- Autochequeo

@Composable
private fun Chequeo(v: Vista, alArrancar: Boolean, seguir: () -> Unit) {
    val a = v.autochequeo
    val hechos = remember { mutableStateMapOf<String, Resultado>().apply { if (!alArrancar) putAll(a.ultimo) } }
    var vez by remember { mutableIntStateOf(if (alArrancar) 1 else 0) }
    var marcha by remember { mutableStateOf(alArrancar) }
    LaunchedEffect(vez) {
        if (vez == 0) return@LaunchedEffect
        marcha = true; hechos.clear()
        val r = withContext(Dispatchers.IO) { a.ejecutar { c, x -> hechos[c.id] = x } }
        marcha = false
        if (alArrancar && vez == 1 && r.values.none { it.salud == Salud.FALLO }) { delay(300); seguir() }
    }
    Pagina {
        if (alArrancar) Text("Autochequeo", style = MaterialTheme.typography.headlineMedium)
        a.comprobaciones.forEach { c ->
            val r = hechos[c.id]
            Column(Modifier.fillMaxWidth()) {
                Row { Text(c.titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(r?.let { if (it.reparado) "Reparado" else it.salud.etiqueta }.orEmpty(), style = MaterialTheme.typography.titleMedium, color = when (r?.salud) { Salud.FALLO -> MaterialTheme.colorScheme.error; Salud.AVISO -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.primary }) }
                if (r != null) Nota(r.detalle)
            }
        }
        if (marcha) LinearProgressIndicator(Modifier.fillMaxWidth()) else {
            Button(seguir) { Text(if (alArrancar) "Continuar" else "Volver") }
            TextButton({ vez++ }) { Text("Comprobar otra vez") }
            TextButton({ v.copiar(a.texto()) }) { Text("Copiar el informe") }
        }
    }
}

// ---- Confirmaciones

@Composable
private fun Pendientes(s: Suite) {
    var p by remember { mutableStateOf<Pendiente?>(s.pendientes.firstOrNull()) }
    val ambito = rememberCoroutineScope()
    DisposableEffect(s) {
        val f: () -> Unit = { ambito.launch(Dispatchers.Main) { p = s.pendientes.firstOrNull() } }
        s.alCambiarPendientes += f
        onDispose { s.alCambiarPendientes -= f }
    }
    p?.let { x ->
        // Tocar fuera no responde: aceptar o rechazar tiene que ser a propósito.
        AlertDialog({}, title = { Text("${x.agente} quiere hacer esto") }, text = { LazyColumn(Modifier.heightIn(max = 360.dp)) { item { Text(x.resumen) } } },
            confirmButton = { Button({ x.responder(true); p = null }) { Text("Aceptar") } }, dismissButton = { TextButton({ x.responder(false); p = null }) { Text("Rechazar") } })
    }
}
