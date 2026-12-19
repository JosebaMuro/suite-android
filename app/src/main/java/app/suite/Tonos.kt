package app.suite

import android.content.ContentValues
import android.content.Intent
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import app.suite.core.Tablas
import app.suite.ui.Elegir
import app.suite.ui.Nota
import app.suite.ui.Pagina
import app.suite.ui.Titulo

/** Tonos, volumen y vibración. Los tonos del sistema necesitan el permiso especial de cambiar ajustes. */
@Composable
fun Tonos(app: SuiteApp) {
    val audio = remember { app.getSystemService(AudioManager::class.java) }
    var vez by remember { mutableIntStateOf(0) }
    var tipo by remember { mutableIntStateOf(0) }
    var contacto by remember { mutableStateOf<String?>(null) }
    var eligiendo by remember { mutableStateOf(false) }
    var aviso by remember { mutableStateOf("") }
    val selector = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        @Suppress("DEPRECATION") val u = r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (r.resultCode == android.app.Activity.RESULT_OK) try {
            val c = contacto
            if (c != null) app.contentResolver.update(ContactsContract.Contacts.CONTENT_URI, ContentValues().apply { put(ContactsContract.Contacts.CUSTOM_RINGTONE, u?.toString()) }, "_id=?", arrayOf(c))
            else RingtoneManager.setActualDefaultRingtoneUri(app, tipo, u)
            aviso = "Guardado"; vez++
        } catch (e: Exception) { aviso = "El teléfono no ha dejado cambiarlo." }
        contacto = null
    }
    fun elegir(t: Int, titulo: String, actual: Uri?) {
        tipo = t
        selector.launch(Intent(RingtoneManager.ACTION_RINGTONE_PICKER).putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, t).putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, titulo).putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, actual).putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true))
    }
    vez
    Pagina {
        Titulo("Tonos")
        listOf(RingtoneManager.TYPE_RINGTONE to "Llamadas", RingtoneManager.TYPE_NOTIFICATION to "Avisos", RingtoneManager.TYPE_ALARM to "Alarmas").forEach { (t, n) ->
            val u = RingtoneManager.getActualDefaultRingtoneUri(app, t)
            Row { Column(androidx.compose.ui.Modifier.weight(1f)) { Text(n); Nota(runCatching { u?.let { RingtoneManager.getRingtone(app, it)?.getTitle(app) } }.getOrNull() ?: "Ninguno") }
                TextButton({
                    if (Settings.System.canWrite(app)) elegir(t, "Tono de ${n.lowercase()}", u)
                    else { aviso = "Activa «Permitir modificar ajustes» y vuelve."; app.startActivity(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", app.packageName, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }) { Text("Cambiar") } }
        }
        OutlinedButton({ eligiendo = true }) { Text("Tono propio para un contacto") }
        if (aviso.isNotEmpty()) Text(aviso)
        Titulo("Volumen")
        listOf(AudioManager.STREAM_RING to "Llamadas", AudioManager.STREAM_NOTIFICATION to "Avisos", AudioManager.STREAM_ALARM to "Alarmas", AudioManager.STREAM_MUSIC to "Música y vídeo", AudioManager.STREAM_VOICE_CALL to "Durante la llamada").forEach { (f, n) ->
            val max = audio.getStreamMaxVolume(f)
            var x by remember(vez) { mutableIntStateOf(audio.getStreamVolume(f)) }
            Column { Text("$n: $x de $max", style = MaterialTheme.typography.labelLarge); Slider(x.toFloat(), { v -> runCatching { audio.setStreamVolume(f, v.toInt(), 0) }.onFailure { aviso = "El modo No molestar no deja cambiarlo." }; x = audio.getStreamVolume(f) }, valueRange = 0f..max.toFloat()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(AudioManager.RINGER_MODE_NORMAL to "Sonido", AudioManager.RINGER_MODE_VIBRATE to "Vibración").forEach { (m, n) -> FilterChip(audio.ringerMode == m, { runCatching { audio.ringerMode = m }.onFailure { aviso = "El modo No molestar no deja cambiarlo." }; vez++ }, { Text(n) }) }
        }
        TextButton({ app.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Más ajustes de sonido") }
    }
    if (eligiendo) Elegir(app.suite, Tablas.contactos, { eligiendo = false }) { c -> contacto = c.getString("id"); elegir(RingtoneManager.TYPE_RINGTONE, "Tono de ${Tablas.contactos.titulo(c)}", null) }
}
