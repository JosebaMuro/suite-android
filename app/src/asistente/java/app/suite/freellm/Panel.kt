package app.suite.freellm

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.suite.core.FreeLlm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** El panel de FreeLLMAPI, donde se ponen las claves de los proveedores, con la sesión ya abierta. */
class Panel : Activity() {
    private var web: WebView? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val url = intent.getStringExtra("url")
        val ficha = intent.getStringExtra("ficha").orEmpty()
        if (url == null || !url.startsWith("http://127.0.0.1:")) { finish(); return }
        val w = WebView(this)
        web = w
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.settings.allowFileAccess = false
        w.settings.allowContentAccess = false
        w.webChromeClient = WebChromeClient()
        w.webViewClient = object : WebViewClient() {
            private var dentro = ficha.isEmpty()
            override fun onPageFinished(v: WebView, u: String) {
                if (dentro || !u.startsWith("$url/")) return
                dentro = true // primero se guarda la sesión en su origen; después se abre la página de claves
                v.evaluateJavascript("localStorage.setItem('freellmapi_dashboard_token'," + JSONObject.quote(ficha) + ");location.replace('/keys')", null)
            }
            override fun shouldOverrideUrlLoading(v: WebView, u: String): Boolean {
                if (u.startsWith("$url/")) return false
                if (u.startsWith("https://")) { // las páginas de los proveedores, al navegador
                    try { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) }
                    catch (_: Exception) { Toast.makeText(this@Panel, "No hay navegador para abrir $u", Toast.LENGTH_LONG).show() }
                }
                return true
            }
        }
        // Debajo de la barra de estado y encima del teclado.
        setContentView(FrameLayout(this).apply { fitsSystemWindows = true; setBackgroundColor(0xFF101418.toInt()); addView(w) })
        w.loadUrl(if (ficha.isEmpty()) "$url/" else "$url/api/ping")
    }

    @Deprecated("Sigue siendo la forma de volver atrás dentro de la página")
    override fun onBackPressed() { web?.takeIf { it.canGoBack() }?.goBack() ?: finish() }

    override fun onDestroy() { web?.destroy(); web = null; super.onDestroy() }
}

@Composable
fun PanelIncluido(f: FreeLlm) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var ocupado by remember { mutableStateOf<String?>(null) }
    var mensaje by rememberSaveable { mutableStateOf("") }
    var claves by remember { mutableStateOf<Int?>(null) }
    var pregunta by rememberSaveable { mutableStateOf("") }
    var vez by remember { mutableStateOf(0) }
    val panel = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { vez++ }

    fun <T> hacer(que: String, tarea: () -> T, despues: (T) -> Unit) {
        ocupado = que
        mensaje = ""
        ambito.launch {
            val r = withContext(Dispatchers.IO) { runCatching(tarea) }
            ocupado = null
            r.onSuccess(despues).onFailure { mensaje = it.message ?: "Ha fallado" }
        }
    }

    // Al entrar y al volver del panel: lo arranca y cuenta los proveedores que tiene listos. La primera vez
    // tarda unos segundos en activar los que no piden clave, así que se vuelve a mirar mientras no haya ninguno.
    LaunchedEffect(vez) {
        ocupado = "Poniendo en marcha FreeLLMAPI…"
        mensaje = ""
        var n: Int? = null
        for (intento in 0 until 12) {
            val r = withContext(Dispatchers.IO) { runCatching { f.claves { ocupado = it } } }
            ocupado = null
            n = r.getOrElse { mensaje = it.message ?: "Ha fallado"; null }
            claves = n
            if (n != 0) break
            delay(3_000)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("FreeLLMAPI ${f.version} va dentro de Agente. Reparte tus preguntas entre los planes gratuitos de muchos proveedores de internet. Algunos no piden clave y los activa él solo; para los demás, pon en el panel la clave de los que quieras usar.", style = MaterialTheme.typography.bodyLarge)
        when (val n = claves) {
            null -> {}
            0 -> Text("Todavía no tiene ningún proveedor listo. La primera vez necesita internet y unos segundos para activar los que no piden clave.", color = MaterialTheme.colorScheme.error)
            1 -> Text("Tiene 1 proveedor listo.")
            else -> Text("Tiene $n proveedores listos.")
        }
        Button(
            onClick = { hacer("Abriendo el panel…", { f.panel { ocupado = it } }) { (u, s) -> panel.launch(Intent(contexto, Panel::class.java).putExtra("url", u).putExtra("ficha", s)) } },
            enabled = ocupado == null,
        ) { Text(if (claves == 0) "Añadir claves de proveedores" else "Abrir el panel") }
        Text("Lo que preguntes viaja al proveedor que conteste. Por eso, con FreeLLMAPI el asistente no ve los contactos, el teléfono, el correo, las facturas, los impuestos ni las nóminas.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(pregunta, { pregunta = it }, Modifier.fillMaxWidth(), label = { Text("Pregunta de prueba") })
        OutlinedButton(
            onClick = {
                hacer("Preguntando…", {
                    f.modelo().responder(listOf(JSONObject().put("role", "system").put("content", "Eres el asistente de una suite de oficina. Responde en español y con brevedad."), JSONObject().put("role", "user").put("content", pregunta)), emptyList()).optString("content")
                }) { mensaje = it }
            },
            enabled = ocupado == null && pregunta.isNotBlank(),
        ) { Text("Preguntar") }
        TextButton(onClick = { hacer("Parando…", { f.parar() }) { mensaje = "FreeLLMAPI está parado. Arrancará solo cuando haga falta." } }, enabled = ocupado == null) { Text("Parar FreeLLMAPI") }
        ocupado?.let {
            Text(it)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (mensaje.isNotEmpty()) SelectionContainer { Text(mensaje) }
    }
}
