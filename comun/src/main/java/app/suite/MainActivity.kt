package app.suite

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.lifecycleScope
import app.suite.core.Archivos
import app.suite.core.Imagen
import app.suite.core.Seccion
import app.suite.ui.App
import app.suite.ui.Vista
import java.io.File
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private val app get() = application as SuiteApp
    private var trasElegir: ((List<Uri>) -> Unit)? = null
    private var trasPermiso: (() -> Unit)? = null
    private var trasDictar: ((String) -> Unit)? = null
    private var guardando: File? = null
    private var voz: TextToSpeech? = null

    private val elegir = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { u -> trasElegir?.invoke(u); trasElegir = null }
    private val permisos = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { trasPermiso?.invoke(); trasPermiso = null }
    private val escuchar = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r -> r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let { trasDictar?.invoke(it) }; trasDictar = null }

    override fun onCreate(s: Bundle?) {
        super.onCreate(s)
        enableEdgeToEdge()
        val agente = app.pieza == Seccion.ASISTENTE
        if (agente && app.autochequeo.ultimo.isEmpty()) lifecycleScope.launch(Dispatchers.IO) { if (app.suite.general.optBoolean("servidor")) withContext(Dispatchers.Main) { runCatching { app.extras.servidor(app, true) } } }
        // Sin avisos no podría preguntar cuando un agente de fuera quiere hacer algo delicado.
        if (agente && s == null && Build.VERSION.SDK_INT >= 33 && !tiene(Manifest.permission.POST_NOTIFICATIONS)) permisos.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
        if (s == null) atender(intent)
        val v = VistaAndroid()
        setContent { App(v, chequear = agente) } // las demás se abren directamente; su autochequeo está en Ajustes
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); atender(i) }

    /** Una página o una dirección de correo que otra aplicación del móvil quiere abrir con esta. */
    private fun atender(i: Intent) {
        val u = i.data ?: return
        if (app.pieza == Seccion.NAVEGADOR && u.scheme in setOf("http", "https")) app.suite.pedido = org.json.JSONObject().put("url", u.toString())
        if (app.pieza == Seccion.CORREO && u.scheme == "mailto") android.net.MailTo.parse(u.toString()).let { m -> app.suite.pedido = org.json.JSONObject().put("redactar", org.json.JSONObject().put("para", m.to.orEmpty()).put("cc", m.cc.orEmpty()).put("asunto", m.subject.orEmpty()).put("texto", m.body.orEmpty())) }
    }

    override fun onStart() { super.onStart(); app.visible = true; app.ponerseAlDia(); app.vigilar(this, true); Avisos.confirmaciones(app, null) }
    override fun onStop() { app.visible = false; app.vigilar(this, false); if (app.autochequeo.ultimo.isNotEmpty()) Avisos.confirmaciones(app, app.suite.pendientes.firstOrNull()); super.onStop() }
    override fun onDestroy() { voz?.shutdown(); super.onDestroy() }

    private inner class VistaAndroid : Vista {
        override val suite get() = app.suite
        override val autochequeo get() = app.autochequeo
        override fun recurso(ruta: String): ByteArray? = try { assets.open(ruta).use { it.readBytes() } } catch (_: java.io.IOException) { null }
        override fun decodificar(b: ByteArray): ImageBitmap? = BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap()
        override fun dibujar(i: Imagen): ImageBitmap = Bitmap.createBitmap(i.px, i.ancho, i.alto, Bitmap.Config.ARGB_8888).asImageBitmap()

        override fun importar(carpeta: File, alTerminar: (List<File>) -> Unit) {
            trasElegir = { us ->
                lifecycleScope.launch {
                    val fs = withContext(Dispatchers.IO) { us.mapNotNull { u ->
                        val n = contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "archivo"
                        runCatching { Archivos.libre(carpeta, n).also { f -> contentResolver.openInputStream(u)!!.use { e -> f.outputStream().use { e.copyTo(it) } } } }.getOrNull()
                    } }
                    if (fs.isNotEmpty()) alTerminar(fs)
                }
            }
            elegir.launch(arrayOf("*/*"))
        }

        override fun exportar(f: File) = startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType(PlataformaAndroid.tipo(f)).putExtra(Intent.EXTRA_STREAM, PlataformaAndroid.uri(this@MainActivity, f)).also { it.clipData = ClipData.newRawUri("", PlataformaAndroid.uri(this@MainActivity, f)) }.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), f.name))
        override fun copiar(texto: String) = getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Suite", texto))

        private fun necesita(s: Seccion) = when (s) {
            Seccion.CONTACTOS -> listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS)
            Seccion.TELEFONO -> listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)
            else -> emptyList()
        }
        override fun falta(s: Seccion): String? = if (tiene(*necesita(s).toTypedArray())) null else if (s == Seccion.CONTACTOS) "Para enseñar y cambiar los contactos del teléfono, hace falta tu permiso. También te pedirá poder avisarte de las citas." else "Para marcar, llamar y ver las llamadas recientes, hace falta tu permiso."
        override fun pedir(s: Seccion, alTerminar: () -> Unit) {
            trasPermiso = {
                // Si Android ya no pregunta, solo se puede dar desde sus ajustes.
                if (falta(s) != null && necesita(s).none { tiene(it) || shouldShowRequestPermissionRationale(it) }) startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                alTerminar()
            }
            permisos.launch((necesita(s) + if (s == Seccion.CONTACTOS && Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()).toTypedArray())
        }

        override val quieto get() = android.provider.Settings.Global.getFloat(contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        override val dictar: ((alTerminar: (String) -> Unit) -> Unit) = { f ->
            trasDictar = f
            try { escuchar.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-ES").putExtra(RecognizerIntent.EXTRA_PROMPT, "Dime")) }
            catch (_: android.content.ActivityNotFoundException) { trasDictar = null; android.widget.Toast.makeText(this@MainActivity, "Este móvil no tiene reconocimiento de voz", android.widget.Toast.LENGTH_LONG).show() }
        }
        override val hablar: (String) -> Unit = { t ->
            fun decir(x: TextToSpeech) { x.language = Locale.forLanguageTag("es-ES"); x.speak(t.take(TextToSpeech.getMaxSpeechInputLength() - 1), TextToSpeech.QUEUE_FLUSH, null, "suite") }
            voz?.let(::decir) ?: run { lateinit var x: TextToSpeech; x = TextToSpeech(this@MainActivity) { if (it == TextToSpeech.SUCCESS) { voz = x; runOnUiThread { decir(x) } } } }
        }
        override val navegador get() = app.extras.navegador
        override val modeloLocal by lazy { app.extras.panelModelo(app) }
        override val freellm by lazy { app.extras.panelFreellm(app) }
        override val tonos: (@Composable () -> Unit) = { Tonos(app) }
        override fun servidor(activo: Boolean) {
            if (activo && Build.VERSION.SDK_INT >= 33 && !tiene(Manifest.permission.POST_NOTIFICATIONS)) permisos.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            app.extras.servidor(this@MainActivity, activo)
        }
        @Composable override fun Atras(activo: Boolean, hacer: () -> Unit) = BackHandler(activo, hacer)
    }
}
