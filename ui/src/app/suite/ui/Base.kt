package app.suite.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.suite.core.Asistente
import app.suite.core.Autochequeo
import app.suite.core.ErrorHerramienta
import app.suite.core.EstadoAvatar
import app.suite.core.Imagen
import app.suite.core.Seccion
import app.suite.core.Suite
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Lo que las pantallas piden a cada sistema. */
interface Vista {
    val suite: Suite
    val autochequeo: Autochequeo
    fun recurso(ruta: String): ByteArray?
    fun decodificar(b: ByteArray): ImageBitmap?
    fun dibujar(i: Imagen): ImageBitmap

    /** Copia en [carpeta] los archivos que elija la persona. */
    fun importar(carpeta: File, alTerminar: (List<File>) -> Unit)

    /** Guardar fuera de la app o compartir. */
    fun exportar(f: File)
    fun copiar(texto: String)

    /** Permiso que le falta a una sección, o null. [pedir] lo solicita. */
    fun falta(s: Seccion): String? = null
    fun pedir(s: Seccion, alTerminar: () -> Unit) {}

    /** La persona ha pedido al sistema que no haya animaciones. */
    val quieto: Boolean get() = false
    val dictar: ((alTerminar: (String) -> Unit) -> Unit)? get() = null
    val hablar: ((String) -> Unit)? get() = null
    val navegador: (@Composable (url: String, alCambiar: (url: String, titulo: String) -> Unit, modifier: Modifier) -> Unit)? get() = null
    val modeloLocal: (@Composable () -> Unit)? get() = null

    /** La pantalla del FreeLLMAPI que viene dentro de la aplicación, donde lo trae. */
    val freellm: (@Composable () -> Unit)? get() = null
    val tonos: (@Composable () -> Unit)? get() = null

    /** Encender y apagar el servidor de agentes; en Android lo lleva un servicio. */
    fun servidor(activo: Boolean)

    /** El botón de atrás del sistema. */
    @Composable fun Atras(activo: Boolean, hacer: () -> Unit) {}
}

@Composable
fun Tema(contenido: @Composable () -> Unit) {
    val c = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF8FCBDD), onPrimary = Color(0xFF06303D), primaryContainer = Color(0xFF1B4452), onPrimaryContainer = Color(0xFFD3EDF5), secondaryContainer = Color(0xFF28414A), onSecondaryContainer = Color(0xFFD3E6EC),
        tertiary = Color(0xFFF2C56B), background = Color(0xFF101416), surface = Color(0xFF101416), surfaceVariant = Color(0xFF232B2E), surfaceContainerLow = Color(0xFF181D20), surfaceContainer = Color(0xFF1C2225), surfaceContainerHigh = Color(0xFF232B2E),
    ) else lightColorScheme(
        primary = Color(0xFF1F4E5F), onPrimary = Color.White, primaryContainer = Color(0xFFD5E8EE), onPrimaryContainer = Color(0xFF0B2C38), secondaryContainer = Color(0xFFDDE8EC), onSecondaryContainer = Color(0xFF17323B),
        tertiary = Color(0xFF8A5A00), background = Color.White, surface = Color.White, surfaceVariant = Color(0xFFEAF0F2), surfaceContainerLow = Color(0xFFF3F7F8), surfaceContainer = Color(0xFFEDF2F4), surfaceContainerHigh = Color(0xFFE6EDEF),
    )
    MaterialTheme(colorScheme = c, content = contenido)
}

/** Trabajo en segundo plano con su indicador y su mensaje de error. */
class Tarea(private val ambito: CoroutineScope) {
    var ocupado by mutableStateOf(false)
    var mensaje by mutableStateOf("")

    fun <T> hacer(trabajo: () -> T, despues: (T) -> Unit = {}) {
        if (ocupado) return
        ocupado = true; mensaje = ""
        ambito.launch {
            try { despues(withContext(Dispatchers.IO) { trabajo() }) } catch (e: ErrorHerramienta) { mensaje = e.message.orEmpty() } catch (e: java.util.concurrent.CancellationException) { throw e } catch (e: Exception) { mensaje = e.message ?: "Ha fallado algo. Vuelve a intentarlo." } finally { ocupado = false }
        }
    }
}

@Composable fun rememberTarea(): Tarea { val a = rememberCoroutineScope(); return remember { Tarea(a) } }

@Composable
fun Estado(t: Tarea) {
    if (t.ocupado) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (t.mensaje.isNotEmpty()) Text(t.mensaje, color = MaterialTheme.colorScheme.error)
}

/** Un número que cambia cada vez que cambian los datos. Varios cambios seguidos cuentan como uno. */
@Composable
fun cambios(s: Suite): Int {
    var n by remember { mutableIntStateOf(0) }
    val ambito = rememberCoroutineScope()
    DisposableEffect(s) {
        var espera = false
        val f: () -> Unit = { ambito.launch(Dispatchers.Main) { if (!espera) { espera = true; delay(60); espera = false; n++ } } }
        s.almacen.alCambiar += f
        onDispose { s.almacen.alCambiar -= f }
    }
    return n
}

/** Calcula en segundo plano y conserva el valor anterior mientras tanto, para que la lista no parpadee. */
@Composable
fun <T> calcular(inicial: T, vararg claves: Any?, f: () -> T): State<T> = produceState(inicial, *claves) {
    value = withContext(Dispatchers.IO) { try { f() } catch (_: Exception) { inicial } }
}

// ---- Avatares

private val memoria = object : LinkedHashMap<String, ImageBitmap>(64, .75f, true) { override fun removeEldestEntry(e: Map.Entry<String, ImageBitmap>) = size > 80 }
private fun cuadro(v: Vista, ruta: String): ImageBitmap? = synchronized(memoria) { memoria[ruta] } ?: v.recurso(ruta)?.let(v::decodificar)?.also { synchronized(memoria) { memoria[ruta] = it } }

@Composable
fun Avatar(v: Vista, id: String, estado: EstadoAvatar, tam: Dp, modifier: Modifier = Modifier) {
    val carpeta = when (estado) { EstadoAvatar.REPOSO -> "idle"; EstadoAvatar.TRABAJANDO -> "working"; EstadoAvatar.CREANDO -> "making"; EstadoAvatar.HECHO -> "done" }
    val img by produceState<ImageBitmap?>(null, id, estado) {
        val (a, b) = withContext(Dispatchers.IO) { cuadro(v, "$id/cuadros/${carpeta}0.webp") to cuadro(v, "$id/cuadros/${carpeta}1.webp") }
        value = a
        while (!v.quieto) {
            // En reposo solo parpadea de vez en cuando: así no gasta batería.
            if (estado == EstadoAvatar.REPOSO) { delay(3500L + (id.hashCode() and 0xFFF)); value = b; delay(140); value = a } else { delay(550); value = b; delay(550); value = a }
        }
    }
    img?.let { Image(it, null, modifier.size(tam).clip(RoundedCornerShape(tam / 6))) } ?: Spacer(modifier.size(tam))
}

/** El estado de los avatares de todas las secciones, según lo que hacen los agentes. */
@Composable
fun estados(s: Suite): Map<Seccion, EstadoAvatar> {
    var m by remember { mutableStateOf(emptyMap<Seccion, EstadoAvatar>()) }
    val ambito = rememberCoroutineScope()
    DisposableEffect(s) {
        val f: (Seccion, EstadoAvatar) -> Unit = { x, e -> ambito.launch(Dispatchers.Main) { m = m + (x to e); if (e == EstadoAvatar.HECHO) { delay(2500); if (m[x] == e) m = m - x } } }
        s.nucleo.alCambiarAvatar += f
        onDispose { s.nucleo.alCambiarAvatar -= f }
    }
    return m
}

// ---- Piezas

@Composable
fun Pagina(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp).widthIn(max = 760.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = contenido)

@Composable fun Titulo(t: String) = Text(t, style = MaterialTheme.typography.titleLarge)
@Composable fun Nota(t: String) = Text(t, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun Pestanas(nombres: List<String>, actual: Int, alElegir: (Int) -> Unit) {
    if (nombres.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        nombres.forEachIndexed { i, n -> FilterChip(i == actual, { alElegir(i) }, { Text(n) }) }
    }
}

@Composable
fun Entrada(valor: String, alCambiar: (String) -> Unit, etiqueta: String, modifier: Modifier = Modifier, lineas: Int = 1, clave: Boolean = false, ayuda: String = "") = OutlinedTextField(
    valor, alCambiar, modifier.fillMaxWidth(), label = { Text(etiqueta) }, singleLine = lineas == 1, minLines = lineas,
    supportingText = if (ayuda.isEmpty()) null else ({ Text(ayuda) }),
    visualTransformation = if (clave) androidx.compose.ui.text.input.PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
)

@Composable
fun Dato(etiqueta: String, valor: String) {
    if (valor.isNotBlank()) Column {
        Text(etiqueta, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionContainer { Text(valor, style = MaterialTheme.typography.bodyLarge) }
    }
}

@Composable
fun Importe(etiqueta: String, valor: String, fuerte: Boolean = false) = Row(Modifier.fillMaxWidth()) {
    val e = if (fuerte) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge
    Text(etiqueta, Modifier.weight(1f), style = e); Text(valor, style = e)
}

@Composable
fun Confirmar(titulo: String, texto: String, boton: String, cerrar: () -> Unit, hacer: () -> Unit) = AlertDialog(
    onDismissRequest = cerrar, title = { Text(titulo) }, text = { Text(texto) },
    confirmButton = { TextButton({ cerrar(); hacer() }) { Text(boton) } }, dismissButton = { TextButton(cerrar) { Text("Cancelar") } },
)

/** La conversación vive mientras la app esté abierta, aunque se cambie de pantalla. */
class Charla(private val suite: Suite) {
    class Globo(val persona: Boolean, val texto: String)
    val globos = androidx.compose.runtime.mutableStateListOf<Globo>()
    var asistente: Asistente? = null
    fun nuevo() { asistente = null; globos.clear() }
    fun preguntar(t: String, aviso: (String) -> Unit): String = (asistente ?: suite.asistente().also { asistente = it }).preguntar(t, aviso)
}
