package app.suite

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import app.suite.core.ErrorHerramienta
import app.suite.core.Pendiente
import app.suite.core.Seccion
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.concurrent.thread

/** Avisos de la agenda: se programa una alarma para el siguiente, y al sonar se programa otra. */
class Avisos : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val app = c.applicationContext as SuiteApp
        val r = goAsync()
        thread {
            try {
                val p = app.getSharedPreferences("avisos", Context.MODE_PRIVATE)
                val ahora = LocalDateTime.now()
                val desde = p.getString("desde", null)?.let(LocalDateTime::parse)?.coerceAtLeast(ahora.minusHours(12)) ?: ahora.minusMinutes(1)
                if (app.pieza == Seccion.CONTACTOS) app.suite.secretaria.avisos(desde).filter { it.momento <= ahora }.forEach { mostrar(app, it.clave, it.titulo, it.texto) }
                p.edit().putString("desde", ahora.plusNanos(1).toString()).apply()
                if (app.pieza == Seccion.CONTACTOS) programar(app)
                if (i.action == Intent.ACTION_BOOT_COMPLETED && app.suite.general.optBoolean("servidor")) runCatching { app.extras.servidor(app, true) }
            } finally { r.finish() }
        }
    }

    companion object {
        fun programar(app: SuiteApp) {
            val al = app.getSystemService(AlarmManager::class.java)
            val pi = PendingIntent.getBroadcast(app, 1, Intent(app, Avisos::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val s = app.suite.secretaria.avisos(LocalDateTime.now()).firstOrNull() ?: return al.cancel(pi)
            al.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.momento.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), pi)
        }

        private fun abrir(app: SuiteApp) = PendingIntent.getActivity(app, 2, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        private fun puede(app: SuiteApp) = android.os.Build.VERSION.SDK_INT < 33 || app.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

        fun mostrar(app: SuiteApp, clave: String, titulo: String, texto: String) {
            if (!puede(app)) return
            app.getSystemService(NotificationManager::class.java).notify(clave, 1, NotificationCompat.Builder(app, "agenda").setSmallIcon(R.drawable.ic_aviso).setContentTitle(titulo).setContentText(texto)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texto)).setContentIntent(abrir(app)).setAutoCancel(true).build())
        }

        fun abrible(app: SuiteApp, i: Intent) {
            if (!puede(app)) throw ErrorHerramienta("Abre ${app.pieza.titulo} y vuelve a pedirlo: con la pantalla cerrada no se puede enseñar nada.")
            app.getSystemService(NotificationManager::class.java).notify("abrir", 1, NotificationCompat.Builder(app, "agenda").setSmallIcon(R.drawable.ic_aviso).setContentTitle("Tu asistente quiere enseñarte algo").setContentText("Toca para abrirlo")
                .setContentIntent(PendingIntent.getActivity(app, 4, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)).setAutoCancel(true).build())
        }

        fun confirmaciones(app: SuiteApp, p: Pendiente?) {
            val n = app.getSystemService(NotificationManager::class.java)
            if (p == null || app.visible || !puede(app)) n.cancel("confirmar", 1)
            else n.notify("confirmar", 1, NotificationCompat.Builder(app, "confirmar").setSmallIcon(R.drawable.ic_aviso).setContentTitle("${p.agente} necesita tu permiso").setContentText("Toca para verlo")
                .setContentIntent(abrir(app)).setAutoCancel(true).setTimeoutAfter(120_000).build())
        }
    }
}
