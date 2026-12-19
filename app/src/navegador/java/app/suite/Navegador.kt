package app.suite

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoView

/** El motor de Firefox, con su protección estricta contra el rastreo. Solo se carga al abrir la primera página. */
private object Gecko {
    private var r: GeckoRuntime? = null
    fun runtime(c: Context): GeckoRuntime = r ?: GeckoRuntime.create(c.applicationContext, GeckoRuntimeSettings.Builder()
        .contentBlocking(ContentBlocking.Settings.Builder().antiTracking(ContentBlocking.AntiTracking.STRICT).enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT).cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS).build())
        .aboutConfigEnabled(false).build()).also { r = it }
}

@Composable
fun Navegador(url: String, alCambiar: (String, String) -> Unit, modifier: Modifier) {
    val c = LocalContext.current
    val avisar by rememberUpdatedState(alCambiar)
    var actual by remember { mutableStateOf("") }
    var atras by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(false) }
    val s = remember {
        GeckoSession().apply {
            contentDelegate = object : GeckoSession.ContentDelegate { override fun onTitleChange(x: GeckoSession, t: String?) { if (actual.isNotEmpty()) avisar(actual, t.orEmpty()) } }
            navigationDelegate = object : GeckoSession.NavigationDelegate {
                override fun onCanGoBack(x: GeckoSession, b: Boolean) { atras = b }
                override fun onLocationChange(x: GeckoSession, u: String?, p: MutableList<GeckoSession.PermissionDelegate.ContentPermission>, g: Boolean) { if (u != null && u.startsWith("http") && u != actual) { actual = u; avisar(u, "") } }
            }
            progressDelegate = object : GeckoSession.ProgressDelegate { override fun onPageStart(x: GeckoSession, u: String) { cargando = true }; override fun onPageStop(x: GeckoSession, ok: Boolean) { cargando = false } }
            open(Gecko.runtime(c))
        }
    }
    DisposableEffect(s) { onDispose { s.close() } }
    // Si el cambio viene de la propia página ya está cargada; si viene de la barra, se carga.
    LaunchedEffect(url) { if (url != actual) { actual = url; s.loadUri(url) } }
    BackHandler(atras) { s.goBack() }
    Column(modifier) {
        if (cargando) LinearProgressIndicator(Modifier.fillMaxWidth())
        AndroidView({ GeckoView(it).apply { setSession(s) } }, Modifier.fillMaxWidth().weight(1f), onRelease = { it.releaseSession() })
    }
}
