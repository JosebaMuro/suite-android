package app.suite

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.annotation.OptIn
import androidx.core.content.FileProvider
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import app.suite.core.Copias
import app.suite.core.ErrorHerramienta
import app.suite.core.Fuente
import app.suite.core.Imagen
import app.suite.core.Imagenes
import app.suite.core.Medios
import app.suite.core.ModeloTexto
import app.suite.core.Plataforma
import app.suite.core.Secretos
import app.suite.core.Telefono
import java.io.File
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.json.JSONObject

fun Context.tiene(vararg p: String) = p.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

class PlataformaAndroid(private val app: SuiteApp) : Plataforma {
    override val nombre = "Android"
    override val secretos: Secretos = SecretosAndroid(app)
    override val imagenes: Imagenes = ImagenesAndroid
    override val contactos: Fuente = ContactosAndroid(app)
    override val telefono: Telefono? = if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) TelefonoAndroid(app) else null
    override val medios: Medios = MediosAndroid(app)
    override val modeloLocal = ModeloTexto { i, t -> app.motor.responder(i, t).texto }

    override fun abrir(f: File) = lanzar(Intent(Intent.ACTION_VIEW).setDataAndType(uri(app, f), tipo(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))

    /** Las páginas van al navegador de la suite; lo demás, como tel: o WhatsApp, a su app. */
    override fun abrirWeb(url: String) {
        if (!Regex("(https?|tel|mailto):\\S+").matches(url)) throw ErrorHerramienta("No se puede abrir esa dirección.")
        lanzar(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun lanzar(i: Intent) = try { app.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: android.content.ActivityNotFoundException) { throw ErrorHerramienta("No hay ninguna app para abrirlo.") }

    companion object {
        fun uri(c: Context, f: File): Uri = FileProvider.getUriForFile(c, "${c.packageName}.archivos", f)
        fun tipo(f: File): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "application/octet-stream"
    }
}

/** Contraseñas cifradas con una clave del almacén seguro de Android, que no puede salir del móvil. */
class SecretosAndroid(c: Context) : Secretos {
    private val p = c.getSharedPreferences("secretos", Context.MODE_PRIVATE)
    private val clave: SecretKey by lazy {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey("suite", null) as SecretKey?) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder("suite", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
            generateKey()
        }
    }
    override fun leer(k: String): String? = p.getString(k, null)?.let { runCatching { Copias.abrir(Base64.decode(it, Base64.NO_WRAP), clave).decodeToString() }.getOrNull() }
    override fun guardar(k: String, v: String?) { p.edit().apply { if (v == null) remove(k) else putString(k, Base64.encodeToString(Copias.cerrar(v.toByteArray(), clave), Base64.NO_WRAP)) }.commit() }
}

object ImagenesAndroid : Imagenes {
    override fun leer(f: File): Imagen {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, o)
        if (o.outWidth <= 0) throw ErrorHerramienta("No se puede leer esa imagen.")
        // Una foto de 50 Mpx no cabe en memoria varias veces: se abre a la mitad o a un cuarto.
        var m = 1
        while (o.outWidth.toLong() / m * (o.outHeight / m) > 16_000_000) m *= 2
        val b = BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = m; inPreferredConfig = Bitmap.Config.ARGB_8888 }) ?: throw ErrorHerramienta("No se puede leer esa imagen.")
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        val i = Imagen(b.width, b.height, px).also { b.recycle() }
        return i.enderezar(f.inputStream().use { e -> ByteArray(262_144).let { x -> Imagen.orientacion(x.copyOf(maxOf(0, e.read(x)))) } })
    }

    override fun escribir(i: Imagen, f: File) {
        val b = Bitmap.createBitmap(i.px, i.ancho, i.alto, Bitmap.Config.ARGB_8888)
        val (t, c) = when (f.extension.lowercase()) { "jpg", "jpeg" -> Bitmap.CompressFormat.JPEG to 92; "webp" -> Bitmap.CompressFormat.WEBP_LOSSY to 90; else -> Bitmap.CompressFormat.PNG to 100 }
        f.outputStream().use { b.compress(t, c, it) }; b.recycle()
    }
}

class TelefonoAndroid(private val app: SuiteApp) : Telefono {
    override fun registro(limite: Int): List<JSONObject> {
        if (!app.tiene(Manifest.permission.READ_CALL_LOG)) throw ErrorHerramienta("Falta el permiso para ver las llamadas. Dalo en la sección Teléfono.")
        val r = ArrayList<JSONObject>()
        app.contentResolver.query(CallLog.Calls.CONTENT_URI.buildUpon().appendQueryParameter(CallLog.Calls.LIMIT_PARAM_KEY, "$limite").build(), arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION), null, null, CallLog.Calls.DATE + " DESC")?.use { c ->
            while (c.moveToNext()) r += JSONObject().put("numero", c.getString(0).orEmpty()).put("nombre", c.getString(1).orEmpty())
                .put("tipo", when (c.getInt(2)) { CallLog.Calls.INCOMING_TYPE -> "Recibida"; CallLog.Calls.OUTGOING_TYPE -> "Hecha"; CallLog.Calls.MISSED_TYPE -> "Perdida"; CallLog.Calls.REJECTED_TYPE -> "Rechazada"; CallLog.Calls.BLOCKED_TYPE -> "Bloqueada"; else -> "Otra" })
                .put("fecha", LocalDateTime.ofInstant(Instant.ofEpochMilli(c.getLong(3)), ZoneId.systemDefault()).withNano(0).toString()).put("duracion", c.getLong(4).let { s -> if (s == 0L) "" else "%d:%02d".format(s / 60, s % 60) })
        }
        return r
    }

    override fun llamar(numero: String) {
        val n = numero.filter { it.isDigit() || it in "+*#" }
        if (n.isEmpty()) throw ErrorHerramienta("No es un número de teléfono.")
        // Los códigos con * o # pueden cambiar ajustes de la línea: esos los marca siempre la persona.
        val directa = app.tiene(Manifest.permission.CALL_PHONE) && n.none { it in "*#" }
        app.startActivity(Intent(if (directa) Intent.ACTION_CALL else Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun mensaje(numero: String, texto: String) = try {
        app.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", numero, null)).putExtra("sms_body", texto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) { throw ErrorHerramienta("No hay ninguna app de mensajes.") }
}

/** Audio y vídeo con Media3, que usa los codificadores del propio móvil. */
@OptIn(UnstableApi::class)
class MediosAndroid(private val c: Context) : Medios {
    private fun exportar(comp: Composition, destino: File) {
        val fin = CountDownLatch(1)
        var error: ExportException? = null
        var t: Transformer? = null
        val h = Handler(Looper.getMainLooper())
        h.post {
            t = Transformer.Builder(c).addListener(object : Transformer.Listener {
                override fun onCompleted(x: Composition, r: ExportResult) = fin.countDown()
                override fun onError(x: Composition, r: ExportResult, e: ExportException) { error = e; fin.countDown() }
            }).build().also { it.start(comp, destino.path) }
        }
        if (!fin.await(1, TimeUnit.HOURS)) { h.post { t?.cancel() }; destino.delete(); throw ErrorHerramienta("Ha tardado demasiado.") }
        error?.let { destino.delete(); throw ErrorHerramienta(when (it.errorCode) {
            ExportException.ERROR_CODE_MUXING_TIMEOUT -> "Ese tramo no tiene imágenes suficientes. Prueba con otros segundos."
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, ExportException.ERROR_CODE_IO_UNSPECIFIED -> "Este móvil no puede leer ese archivo."
            else -> "No se ha podido editar: ${it.errorCodeName}."
        }) }
    }
    private fun pieza(f: File, conf: MediaItem.Builder.() -> Unit = {}) = EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(f)).apply(conf).build())
    private fun una(e: EditedMediaItem) = Composition.Builder(EditedMediaItemSequence.Builder(e).build()).build()

    override fun recortar(f: File, desde: Double, hasta: Double, destino: File) = exportar(una(pieza(f) { setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs((desde * 1000).toLong()).setEndPositionMs((hasta * 1000).toLong()).build()) }.build()), destino)
    override fun extraerAudio(f: File, destino: File) = exportar(una(pieza(f).setRemoveVideo(true).build()), destino)
    override fun quitarAudio(f: File, destino: File) = exportar(una(pieza(f).setRemoveAudio(true).build()), destino)
    override fun unir(fs: List<File>, destino: File) = exportar(Composition.Builder(EditedMediaItemSequence.Builder(fs.map { pieza(it).build() }).build()).build(), destino)
}
