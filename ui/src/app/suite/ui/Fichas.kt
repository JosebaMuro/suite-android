package app.suite.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.suite.core.Campo
import app.suite.core.Formato
import app.suite.core.Gestion
import app.suite.core.Suite
import app.suite.core.Tabla
import app.suite.core.Tablas
import app.suite.core.Tipo
import java.math.BigDecimal
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

fun JSONObject.t(k: String): String = if (isNull(k)) "" else get(k).toString()
fun JSONArray.objetos(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
fun JSONObject.lineas(k: String): String = optJSONArray(k)?.let { a -> (0 until a.length()).joinToString("\n") { a.get(it).toString() } }.orEmpty()

@Composable
fun Fila(titulo: String, detalle: String = "", extra: String = "", alPulsar: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = alPulsar).heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.weight(1f)) {
            Text(titulo, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detalle.isNotBlank()) Text(detalle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (extra.isNotEmpty()) Text(extra, style = MaterialTheme.typography.titleMedium)
    }
}

/** La lista de una tabla con su buscador. */
@Composable
fun Lista(s: Suite, t: Tabla, filtro: ((JSONObject) -> Boolean)? = null, extra: (JSONObject) -> String = { "" }, cabecera: (@Composable () -> Unit)? = null, nuevo: (() -> Unit)?, abrir: (JSONObject) -> Unit) {
    var texto by rememberSaveable(t.id) { mutableStateOf("") }
    val n = cambios(s)
    val filas by calcular<List<JSONObject>?>(null, t.id, texto, n) { s.buscar(t, texto).let { l -> if (filtro == null) l else l.filter(filtro) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 96.dp)) {
            item { Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { Entrada(texto, { texto = it }, "Buscar ${t.plural}"); cabecera?.invoke() } }
            val l = filas
            if (l != null && l.isEmpty()) item { Box(Modifier.padding(20.dp)) { Nota(if (texto.isEmpty()) "Todavía no hay ${t.plural}." else "Nada coincide con «$texto».") } }
            items(l.orEmpty(), key = { it.t("id") }) { f ->
                val ref = remember(f) { t.campos.filter { it.tipo == Tipo.REFERENCIA }.map { s.nombre(it, f.t(it.id)) }.filter(String::isNotEmpty).joinToString(", ") }
                Fila(t.titulo(f).ifBlank { "(sin nombre)" }, listOf(ref, t.resumen(f)).filter(String::isNotBlank).joinToString(", "), extra(f)) { abrir(f) }
            }
        }
        if (nuevo != null) ExtendedFloatingActionButton(nuevo, Modifier.align(Alignment.BottomEnd).padding(20.dp)) { Text("Añadir ${t.singular}") }
    }
}

/** Todos los datos de una ficha, para leer. */
@Composable
fun Detalle(s: Suite, t: Tabla, f: JSONObject) {
    t.campos.forEach { c ->
        when (c.tipo) {
            Tipo.LINEAS -> {
                f.optJSONArray(c.id)?.objetos().orEmpty().forEach { l -> Importe("${l.t("concepto")}\n${l.t("cantidad").replace('.', ',')} × ${Formato.euros(BigDecimal(l.t("precio")))}" + (if (l.t("descuento") != "0") ", dto. ${l.t("descuento")} %" else "") + ", IVA ${l.t("iva")} %", Formato.euros(Gestion.importe(l))) }
                val x = Gestion.totales(f)
                HorizontalDivider()
                Importe("Base", Formato.euros(x.base)); Importe("IVA", Formato.euros(x.iva)); if (x.irpf.signum() != 0) Importe("Retención", Formato.euros(x.irpf.negate())); Importe("Total", Formato.euros(x.total), true)
            }
            Tipo.SI_NO -> if (f.optBoolean(c.id)) Dato(c.etiqueta, "Sí")
            Tipo.FECHA -> Dato(c.etiqueta, Formato.dia(f.t(c.id)))
            Tipo.DINERO -> Dato(c.etiqueta, f.t(c.id).toBigDecimalOrNull()?.let(Formato::euros).orEmpty())
            Tipo.REFERENCIA -> Dato(c.etiqueta, s.nombre(c, f.t(c.id)))
            Tipo.LISTA -> Dato(c.etiqueta, f.lineas(c.id))
            else -> Dato(c.etiqueta, f.t(c.id).replace(if (c.tipo == Tipo.NUMERO) '.' else '\u0000', ','))
        }
    }
}

/** Formulario para crear o cambiar una ficha de cualquier tabla. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Formulario(s: Suite, t: Tabla, ficha: JSONObject, alGuardar: (String) -> Unit) {
    val v = remember(ficha) { mutableStateMapOf<String, String>().apply { t.campos.forEach { c -> put(c.id, when { c.tipo == Tipo.LISTA -> ficha.lineas(c.id); ficha.isNull("id") && c.tipo == Tipo.FECHA && c.obligatorio && ficha.isNull(c.id) -> LocalDate.now().toString(); c.tipo == Tipo.FECHA -> ficha.t(c.id); else -> ficha.t(c.id) }) } } }
    val lineas = remember(ficha) { mutableStateListOf<JSONObject>().apply { addAll(ficha.optJSONArray("lineas")?.objetos().orEmpty()) } }
    val tarea = rememberTarea()
    Pagina {
        t.campos.forEach { c ->
            val x = v[c.id].orEmpty()
            val e = c.etiqueta + if (c.obligatorio) " *" else ""
            when (c.tipo) {
                Tipo.SI_NO -> Row(Modifier.clickable { v[c.id] = if (x == "true") "" else "true" }, verticalAlignment = Alignment.CenterVertically) { Checkbox(x == "true", { v[c.id] = if (it) "true" else "" }); Text(c.etiqueta) }
                Tipo.OPCION -> Column { Text(e, style = MaterialTheme.typography.labelLarge); FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { c.opciones.forEach { o -> FilterChip(x == o, { v[c.id] = if (x == o) "" else o }, { Text(o) }) } } }
                Tipo.REFERENCIA -> Referencia(s, c, e, x) { v[c.id] = it }
                Tipo.LINEAS -> Lineas(s, lineas)
                Tipo.FECHA -> Entrada(x, { v[c.id] = it }, e, ayuda = Formato.fecha(x)?.let { d -> if (x == d.toString()) Formato.dia(x) else "" } ?: "Día/mes/año")
                else -> Entrada(x, { v[c.id] = it }, e, lineas = if (c.tipo == Tipo.LARGO || c.tipo == Tipo.LISTA) 3 else 1, ayuda = c.ayuda)
            }
        }
        Estado(tarea)
        Button({
            tarea.hacer({
                s.guardar(t, JSONObject().put("id", ficha.t("id")).also { o -> t.campos.forEach { c -> if (c.tipo == Tipo.LINEAS) o.put(c.id, JSONArray(lineas.toList())) else if (!v[c.id].isNullOrBlank()) o.put(c.id, v[c.id]) } })
            }, alGuardar)
        }, enabled = !tarea.ocupado) { Text("Guardar") }
    }
}

@Composable
private fun Referencia(s: Suite, c: Campo, etiqueta: String, id: String, alElegir: (String) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Column {
        Text(etiqueta, style = MaterialTheme.typography.labelLarge)
        OutlinedButton({ abierto = true }) { Text(s.nombre(c, id).ifEmpty { "Elegir" }) }
    }
    if (abierto) Elegir(s, Tablas.de(c.destino!!), { abierto = false }) { alElegir(it.t("id")) }
}

@Composable
fun Elegir(s: Suite, t: Tabla, cerrar: () -> Unit, alElegir: (JSONObject) -> Unit) {
    var texto by remember { mutableStateOf("") }
    val l by calcular(emptyList<JSONObject>(), texto) { s.buscar(t, texto).take(100) }
    AlertDialog(cerrar, title = { Text("Elegir ${t.singular}") }, confirmButton = { TextButton(cerrar) { Text("Cancelar") } }, text = {
        Column {
            Entrada(texto, { texto = it }, "Buscar")
            LazyColumn(Modifier.heightIn(max = 320.dp)) {
                if (l.isEmpty()) item { Nota("No hay ninguno. Añádelo antes en su sección.") }
                items(l, key = { it.t("id") }) { f -> Fila(t.titulo(f), t.resumen(f)) { alElegir(f); cerrar() } }
            }
        }
    })
}

@Composable
private fun Lineas(s: Suite, l: MutableList<JSONObject>) {
    var eligiendo by remember { mutableStateOf(false) }
    Text("Líneas *", style = MaterialTheme.typography.labelLarge)
    l.forEachIndexed { i, x ->
        fun cambiar(k: String, v: String) { l[i] = JSONObject(x.toString()).put(k, v) }
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Entrada(x.t("concepto"), { cambiar("concepto", it) }, "Concepto")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Entrada(x.t("cantidad"), { cambiar("cantidad", it) }, "Cantidad", Modifier.weight(1f)); Entrada(x.t("precio"), { cambiar("precio", it) }, "Precio", Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Entrada(x.t("descuento"), { cambiar("descuento", it) }, "Dto. %", Modifier.weight(1f)); Entrada(x.t("iva"), { cambiar("iva", it) }, "IVA %", Modifier.weight(1f))
                }
                TextButton({ l.removeAt(i) }) { Text("Quitar línea") }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton({ l += JSONObject().put("concepto", "").put("cantidad", "1").put("precio", "").put("descuento", "0").put("iva", "21") }) { Text("Línea libre") }
        if (s.alcanza(app.suite.core.Seccion.INVENTARIO)) OutlinedButton({ eligiendo = true }) { Text("Del inventario") }
    }
    if (eligiendo) Elegir(s, Tablas.articulos, { eligiendo = false }) { a -> l += JSONObject().put("concepto", a.t("nombre")).put("cantidad", "1").put("precio", a.t("precio").ifEmpty { "0" }).put("descuento", "0").put("iva", a.t("iva").ifEmpty { "21" }).put("articulo", a.t("id")) }
}
