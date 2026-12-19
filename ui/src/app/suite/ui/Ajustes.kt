package app.suite.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.suite.core.Campo
import app.suite.core.ErrorHerramienta
import app.suite.core.Fiscal
import app.suite.core.Formato
import app.suite.core.ModeloHttp
import app.suite.core.Riesgo
import app.suite.core.Seccion
import app.suite.core.Suite
import java.io.File
import java.time.LocalDate
import org.json.JSONObject

@Composable
fun Ajustes(v: Vista, nav: Navegacion) {
    val s = v.suite
    androidx.compose.foundation.lazy.LazyColumn {
        item {
            val agente = s.tiene(Seccion.ASISTENTE)
            if (agente) Fila("Asistente", "Qué modelo usa: ${when (s.modeloElegido()) { "local" -> "el local"; "incluido" -> "el FreeLLMAPI incluido"; else -> s.general.optString("ia_url", "FreeLLMAPI") }}") { nav.abrir("Modelo del asistente") { AjustesIA(v, nav) } }
            if (agente) Fila("Agentes externos", if (s.puerto == null) "Servidor apagado" else "Servidor encendido, ${s.nucleo.agentes.size} agentes") { nav.abrir("Agentes externos") { Agentes(v, nav) } }
            if (s.usaEmpresa) Fila("Tu empresa", s.empresa.t("nombre").ifEmpty { "Datos para facturas, nóminas e impuestos" }) { nav.abrir("Tu empresa") { Empresa(v, nav) } }
            if (s.ecosistema && !agente && !s.tiene(Seccion.DOCUMENTOS) && !s.tiene(Seccion.MULTIMEDIA)) Fila("Archivos creados", "Los que guarda esta aplicación") { nav.abrir("Archivos creados") { Creados(v, nav) } }
            if (s.ecosistema && !agente) Fila("Agente", if (s.alcanza(Seccion.ASISTENTE)) "Abrir el asistente, que trabaja con todas tus aplicaciones" else "Instálalo para que una IA te ayude con esta y las demás") { if (s.alcanza(Seccion.ASISTENTE)) irA(v, nav, Seccion.ASISTENTE) }
            Fila("Copias de seguridad", if (s.ecosistema && agente) "De todas las aplicaciones, cifradas con contraseña" else "Cifradas con contraseña") { nav.abrir("Copias de seguridad") { PantallaCopias(v) } }
            Fila("Autochequeo", "Estado de la app") { nav.abrir(Ruta.Chequeo) }
            Column(Modifier.padding(20.dp)) { Nota("${s.secciones.singleOrNull()?.titulo ?: "Suite"} ${s.version} para ${s.plataforma.nombre}. Software libre con licencia MIT.") }
        }
    }
}

@Composable
private fun Interruptor(t: String, detalle: String, v: Boolean, cambiar: (Boolean) -> Unit) = Row(Modifier.clickable { cambiar(!v) }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f)) { Text(t, style = MaterialTheme.typography.bodyLarge); if (detalle.isNotEmpty()) Nota(detalle) }; Switch(v, cambiar)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Empresa(v: Vista, nav: Navegacion) {
    val s = v.suite
    val c = remember { mutableStateMapOf<String, String>().apply { val e = s.empresa; CAMPOS.forEach { put(it.id, e.t(it.id)) } } }
    var terr by remember { mutableStateOf(s.territorio) }
    val t = rememberTarea()
    Pagina {
        if (s.ecosistema) Nota("Se comparten con Facturación, Nóminas, Fiscal y Agente.")
        CAMPOS.forEach { k -> Entrada(c[k.id]!!, { c[k.id] = it }, k.etiqueta) }
        Text("Hacienda", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Fiscal.territorios.forEach { x -> FilterChip(terr == x, { terr = x }, { Text(x) }) } }
        Estado(t)
        Button({ t.hacer({
            CAMPOS.forEach { k -> c[k.id]!!.takeIf(String::isNotBlank)?.let { x -> k.comprobar?.invoke(x)?.let { throw ErrorHerramienta("${k.etiqueta}: $it") } } }
            s.empresa = JSONObject().also { o -> c.forEach { (k, x) -> o.put(k, x.trim()) } }.put("territorio", terr)
        }) { nav.atras() } }) { Text("Guardar") }
    }
}

private val CAMPOS = listOf(Campo("nombre", "Nombre o razón social"), Campo("nif", "NIF", comprobar = Formato::errorNif), Campo("direccion", "Dirección"), Campo("cp", "Código postal"), Campo("localidad", "Localidad"), Campo("provincia", "Provincia"), Campo("iban", "IBAN", comprobar = Formato::errorIban))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AjustesIA(v: Vista, nav: Navegacion) {
    val s = v.suite
    val g = remember { s.general }
    val hay = v.modeloLocal != null
    val dentro = v.freellm != null
    var ia by remember { mutableStateOf(s.modeloElegido()) }
    var url by remember { mutableStateOf(g.optString("ia_url", "http://127.0.0.1:3001/v1")) }
    var modelo by remember { mutableStateOf(g.t("ia_modelo")) }
    var clave by remember { mutableStateOf("") }
    var propia by remember { mutableStateOf(g.optBoolean("ia_propia")) }
    var sensible by remember { mutableStateOf(s.incluidoVeSensible) }
    var permitir by remember { mutableStateOf(false) }
    var modelos by remember { mutableStateOf(emptyList<String>()) }
    val t = rememberTarea()
    fun guardar() { s.general = s.general.put("ia", ia).put("ia_url", url.trim()).put("ia_modelo", modelo.trim()).put("ia_propia", propia); if (clave.isNotEmpty()) s.plataforma.secretos.guardar("ia", clave.trim()); if (ia != "incluido") s.plataforma.freellm?.parar() }
    Pagina {
        if (hay || dentro) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (hay) FilterChip(ia == "local", { ia = "local"; t.hacer({ guardar() }) }, { Text("Dentro del móvil") })
            if (dentro) FilterChip(ia == "incluido", { ia = "incluido"; t.hacer({ guardar() }) }, { Text("FreeLLMAPI incluido") })
            FilterChip(ia == "http", { ia = "http" }, { Text("Otro servidor") })
        }
        if (ia == "local" && hay) v.modeloLocal!!() else if (ia == "incluido" && dentro) {
            v.freellm!!()
            // Apagado mientras la persona no lo encienda, y solo tras leer adónde van sus datos.
            Interruptor(
                "Dejar que vea también los datos personales y fiscales",
                if (sensible) "Activado: lo que el asistente consulte de contactos, teléfono, correo, facturas, impuestos y nóminas viaja al proveedor de internet que conteste."
                else "Apagado: con FreeLLMAPI el asistente no ve contactos, teléfono, correo, facturas, impuestos ni nóminas, porque saldrían a internet.",
                sensible,
            ) { if (it) { permitir = true } else { sensible = false; t.hacer({ s.incluidoVeSensible = false }) } }
            if (permitir) Confirmar(
                "¿Dejar que FreeLLMAPI vea tus datos?",
                "Lo que el asistente consulte para ayudarte (contactos, llamadas, correos, facturas, impuestos y nóminas, también de otras personas) se enviará a proveedores de internet, algunos sin cuenta ni contrato contigo. Pueden guardarlo y usarlo para entrenar sus modelos. Puedes apagarlo cuando quieras; lo ya enviado no se puede recuperar.",
                "Permitir", { permitir = false },
            ) { sensible = true; t.hacer({ s.incluidoVeSensible = true }) }
        } else {
            Nota("Sirve cualquier servidor compatible con OpenAI. Elige uno para rellenar su dirección.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton({ url = "http://127.0.0.1:3001/v1"; modelo = "auto"; propia = false }) { Text("FreeLLMAPI") }
                OutlinedButton({ url = "http://127.0.0.1:11434/v1"; propia = true }) { Text("Ollama") }
            }
            Entrada(url, { url = it }, "Dirección"); Entrada(clave, { clave = it }, "Clave", clave = true, ayuda = if (s.plataforma.secretos.leer("ia") != null) "Ya hay una guardada. Déjalo vacío para no cambiarla" else "La que da FreeLLMAPI en su panel. Ollama no la necesita")
            Entrada(modelo, { modelo = it }, "Modelo")
            if (modelos.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { modelos.take(30).forEach { m -> FilterChip(modelo == m, { modelo = m }, { Text(m) }) } }
            Interruptor("El modelo funciona en mis equipos", "Actívalo solo si es así. Sin marcar, el asistente no puede ver contactos, teléfono, correo, facturas, impuestos ni nóminas, porque saldrían a internet.", propia) { propia = it }
            Estado(t)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button({ t.hacer({ guardar() }) { nav.atras() } }) { Text("Guardar") }
                OutlinedButton({ t.hacer({ ModeloHttp(url.trim(), "", clave.ifEmpty { s.plataforma.secretos.leer("ia").orEmpty() }).modelos() }) { modelos = it; t.mensaje = if (it.isEmpty()) "Conecta, pero no ofrece modelos" else "Conecta. Elige un modelo" } }) { Text("Probar y ver modelos") }
            }
        }
    }
}

@Composable
private fun Agentes(v: Vista, nav: Navegacion) {
    val s = v.suite
    val n = cambios(s)
    var marcha by remember { mutableStateOf(s.puerto != null) }
    var red by remember { mutableStateOf(s.general.optBoolean("red")) }
    var vez by remember { mutableStateOf(0) }
    val l = remember(n) { s.almacen.listar("agentes") }
    val t = rememberTarea()
    Pagina {
        Nota("Un agente de IA de fuera puede usar las herramientas de la suite por MCP. Tú decides qué ve cada uno, y las acciones delicadas esperan siempre a que las aceptes aquí.")
        Interruptor("Servidor", "", marcha) { x -> t.hacer({ s.general = s.general.put("servidor", x); v.servidor(x); Thread.sleep(400) }) { marcha = s.puerto != null || x; vez++ } }
        Interruptor("Admitir otros equipos de la red", "La conexión no va cifrada: hazlo solo en una red de confianza o por VPN.", red) { x -> red = x; t.hacer({ s.general = s.general.put("red", x); if (marcha) { v.servidor(false); Thread.sleep(200); v.servidor(true); Thread.sleep(400) } }) { vez++ } }
        if (!marcha) {
            var puerto by remember { mutableStateOf(s.general.optInt("puerto", 8765).toString()) }
            Entrada(puerto, { puerto = it; it.toIntOrNull()?.takeIf { p -> p in 1024..65535 }?.let { p -> s.general = s.general.put("puerto", p) } }, "Puerto", ayuda = "De 1024 a 65535")
        }
        if (marcha) { vez; s.direcciones().forEach { Dato("Dirección MCP", it) } }
        Estado(t)
        l.forEach { a -> Fila(a.t("nombre"), (if (a.optBoolean("local")) "Modelo local. " else "") + Seccion.entries.filter { a.optJSONObject("permisos")?.has(it.id) == true }.joinToString { it.titulo }.ifEmpty { "Sin permisos" }) { nav.abrir(a.t("nombre")) { EditarAgente(v, nav, a) } } }
        Button({ nav.abrir("Nuevo agente") { EditarAgente(v, nav, JSONObject()) } }) { Text("Añadir agente") }
        val act = s.nucleo.actividad().take(30)
        if (act.isNotEmpty()) Titulo("Actividad")
        act.forEach { a -> Importe("${a.agente}: ${a.herramienta}", a.resultado) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditarAgente(v: Vista, nav: Navegacion, a: JSONObject) {
    val s = v.suite
    var nombre by remember { mutableStateOf(a.t("nombre")) }
    var local by remember { mutableStateOf(a.optBoolean("local")) }
    val p = remember { mutableStateMapOf<Seccion, Riesgo?>().apply { Seccion.entries.forEach { x -> put(x, Riesgo.entries.find { it.name == a.optJSONObject("permisos")?.t(x.id) }) } } }
    var clave by remember { mutableStateOf<String?>(null) }
    var quitando by remember { mutableStateOf(false) }
    val t = rememberTarea()
    fun permisos() = p.filterValues { it != null }.mapValues { it.value!! }
    Pagina {
        Entrada(nombre, { nombre = it }, "Nombre")
        Interruptor("Su modelo funciona en mis equipos", "Sin marcar no ve las secciones con datos sensibles, aunque les des permiso.", local) { local = it }
        Titulo("Qué puede hacer")
        Nota("Lo delicado es llamar, enviar, emitir, procesar o borrar. Aun con permiso, te lo pregunta cada vez.")
        Seccion.entries.forEach { x ->
            val cerrada = x.sensible && !local
            Column {
                Text(x.titulo + if (cerrada) " (solo con modelo local)" else "", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf(null to "Nada", Riesgo.LEER to "Leer", Riesgo.ESCRIBIR to "Y cambiar", Riesgo.CONFIRMAR to "Y lo delicado").forEach { (r, e) -> FilterChip(p[x] == r, { p[x] = r }, { Text(e) }, enabled = !cerrada) } }
            }
        }
        Estado(t)
        Button({ t.hacer({ if (a.has("id")) { s.cambiarAgente(JSONObject(a.toString()).put("nombre", nombre).put("local", local).put("permisos", JSONObject().also { o -> permisos().forEach { (x, r) -> o.put(x.id, r.name) } })); null } else s.crearAgente(nombre, local, permisos()) }) { k -> if (k == null) nav.atras() else clave = k } }) { Text(if (a.has("id")) "Guardar" else "Crear") }
        if (a.has("id")) TextButton({ quitando = true }) { Text("Quitar este agente") }
    }
    if (quitando) Confirmar("¿Quitar ${a.t("nombre")}?", "Su clave dejará de funcionar.", "Quitar", { quitando = false }) { t.hacer({ s.borrarAgente(a.t("id")) }) { nav.atras() } }
    clave?.let { k ->
        val dir = s.direcciones().firstOrNull() ?: "http://127.0.0.1:8765/mcp"
        val conf = JSONObject().put("mcpServers", JSONObject().put("suite", JSONObject().put("type", "http").put("url", dir).put("headers", JSONObject().put("Authorization", "Bearer $k")))).toString(2).replace("\\/", "/")
        AlertDialog({}, title = { Text("Clave de $nombre") }, text = { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { Text("Cópiala ahora: no se vuelve a enseñar."); Dato("Clave", k); Dato("Configuración", conf) } },
            confirmButton = { Button({ v.copiar(conf); clave = null; nav.atras() }) { Text("Copiar configuración") } }, dismissButton = { TextButton({ v.copiar(k); clave = null; nav.atras() }) { Text("Copiar solo la clave") } })
    }
}

@Composable
private fun PantallaCopias(v: Vista) {
    val s = v.suite
    var c by remember { mutableStateOf("") }
    var traida by remember { mutableStateOf<File?>(null) }
    val t = rememberTarea()
    Pagina {
        Nota((if (!s.ecosistema) "La copia lleva tus datos: citas, tareas, clientes, proveedores, inventario, facturas, empleados, memoria y ajustes." else if (s.tiene(Seccion.ASISTENTE)) "La copia lleva los datos de todas las aplicaciones instaladas: ${s.vecinos.instaladas().sorted().joinToString { it.titulo }.ifEmpty { "ahora mismo, solo Agente" }}." else "La copia lleva solo los datos de esta aplicación. Desde Agente puedes hacer una de todas.") + " No lleva los archivos ni las contraseñas del correo" + if (s.alcanza(Seccion.CONTACTOS) && (s.ecosistema || s.plataforma.contactos != null)) ", y los contactos siguen en el teléfono." else ".")
        Entrada(c, { c = it }, "Contraseña de la copia", clave = true, ayuda = "Al menos 8 caracteres. Sin ella no se puede recuperar nada")
        Button({ t.hacer({ s.escribir("Copia Suite ${LocalDate.now()}.suite", s.copia(c)) }) { v.exportar(it) } }, enabled = c.length >= 8 && !t.ocupado) { Text("Hacer copia") }
        OutlinedButton({ v.importar(File(s.carpeta, "entrada")) { traida = it.firstOrNull() } }, enabled = c.isNotEmpty() && !t.ocupado) { Text("Recuperar una copia") }
        Estado(t)
    }
    traida?.let { f -> Confirmar("¿Recuperar esta copia?", "Sustituye los datos actuales de cada aplicación que esté en la copia. Los de ahora quedan en datos-anteriores.jsonl.", "Recuperar", { traida = null }) { t.hacer({ try { s.restaurar(f.readBytes(), c) } finally { f.delete() } }) { f2 -> t.mensaje = "Copia recuperada." + if (f2.isEmpty()) "" else " Faltan los datos de ${f2.joinToString { it.titulo }}: instala esas aplicaciones y vuelve a recuperarla." } } }
}
