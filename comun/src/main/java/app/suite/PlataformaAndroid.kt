package app.suite

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.CallLog
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import app.suite.core.Copias
import app.suite.core.ErrorHerramienta
import app.suite.core.FreeLlm
import app.suite.core.Fuente
import app.suite.core.Imagen
import app.suite.core.Imagenes
import app.suite.core.Medios
import app.suite.core.ModeloIA
import app.suite.core.Plataforma
import app.suite.core.Programas
import app.suite.core.Seccion
import app.suite.core.Secretos
import app.suite.core.Telefono
import java.io.File
import java.security.KeyStore
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.json.JSONObject

fun Context.tiene(vararg p: String) = p.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

class PlataformaAndroid(private val app: SuiteApp) : Plataforma {
    override val nombre = "Android"
    override val secretos: Secretos = SecretosAndroid(app)
    override val imagenes: Imagenes = ImagenesAndroid
    override val contactos: Fuente? = if (app.pieza == Seccion.CONTACTOS || app.pieza == Seccion.TELEFONO) ContactosAndroid(app) else null
    override val telefono: Telefono? = if (app.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)) TelefonoAndroid(app) else null
    override val medios: Medios? = app.extras.medios(app)
    override val modeloLocal: ModeloIA? = app.extras.modelo(app)
    override val freellm: FreeLlm? by lazy { app.extras.freellm(app, secretos)?.let { FreeLlm(it, secretos) } }

    /** En Android cada proyecto es una aplicacion: se abre si ya esta, y si no se entrega su APK al instalador del sistema. */
    override val programas: Programas = object : Programas {
        override fun instalado(paquete: String) = app.packageManager.getLaunchIntentForPackage(paquete) != null
        override fun lanzar(paquete: String) { app.lanzar(app.packageManager.getLaunchIntentForPackage(paquete) ?: throw ErrorHerramienta("No está instalada.")) }
        override fun arrancar(id: String, f: File) {
            if (!f.name.endsWith(".apk", true)) throw ErrorHerramienta("${f.name} no es una aplicación de Android.")
            if (!app.packageManager.canRequestPackageInstalls()) {
                app.lanzar(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${app.packageName}")))
                throw ErrorHerramienta("Android pide tu permiso para que Proyectos instale aplicaciones. Dáselo en la pantalla que se ha abierto y vuelve a pulsar Abrir.")
            }
            app.lanzar(Intent(Intent.ACTION_VIEW).setDataAndType(uri(app, f), "application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        }
    }

    override fun falta(): String? = when {
        app.pieza == Seccion.CONTACTOS && !app.tiene(Manifest.permission.READ_CONTACTS, Manifest.permission.WRITE_CONTACTS) -> "ábrela y dale permiso para ver los contactos"
        app.pieza == Seccion.TELEFONO && !app.tiene(Manifest.permission.CALL_PHONE, Manifest.permission.READ_CALL_LOG) -> "ábrela y dale permiso para llamar"
        app.pieza == Seccion.CORREO && app.suite.cuentas().isEmpty() -> "añade tu cuenta"
        else -> null
    }

    override fun abrir(f: File) = lanzar(Intent(Intent.ACTION_VIEW).setDataAndType(uri(app, f), tipo(f)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION))

    /** Las páginas van al navegador que elija la persona; lo demás, como tel: o WhatsApp, a su app. */
    override fun abrirWeb(url: String) {
        if (!Regex("(https?|tel|sms|mailto):\\S+").matches(url)) throw ErrorHerramienta("No se puede abrir esa dirección.")
        lanzar(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }

    private fun lanzar(i: Intent) = app.lanzar(i)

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
        if (!app.tiene(Manifest.permission.READ_CALL_LOG)) throw ErrorHerramienta("Falta el permiso para ver las llamadas. Abre Teléfono y dalo.")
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
        // placeCall funciona también cuando lo pide Agente y esta aplicación no está en pantalla.
        if (directa) app.getSystemService(android.telecom.TelecomManager::class.java).placeCall(Uri.fromParts("tel", n, null), android.os.Bundle())
        else app.lanzar(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", n, null)))
    }

    override fun mensaje(numero: String, texto: String) = try {
        app.startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", numero, null)).putExtra("sms_body", texto).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: android.content.ActivityNotFoundException) { throw ErrorHerramienta("No hay ninguna app de mensajes.") }
}
