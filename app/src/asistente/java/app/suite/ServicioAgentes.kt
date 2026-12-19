package app.suite

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlin.concurrent.thread

/** Mantiene el servidor de agentes en marcha aunque la pantalla esté apagada. */
class ServicioAgentes : Service() {
    private var wifi: WifiManager.WifiLock? = null
    private var cpu: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?) = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val app = application as SuiteApp
        val parar = PendingIntent.getService(this, 3, Intent(this, ServicioAgentes::class.java).setAction("parar"), PendingIntent.FLAG_IMMUTABLE)
        val abrir = PendingIntent.getActivity(this, 2, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(this, "servidor").setSmallIcon(R.drawable.ic_aviso).setContentTitle("Servidor de agentes encendido").setContentIntent(abrir).addAction(0, "Apagar", parar).setOngoing(true).build()
        ServiceCompat.startForeground(this, 1, n, if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0)
        if (i?.action == "parar") { thread { app.suite.general = app.suite.general.put("servidor", false) }; stopSelf(); return START_NOT_STICKY }
        thread {
            try {
                app.suite.arrancarServidor()
                // Solo si entran otros equipos hace falta que la wifi y el procesador no se duerman.
                if (app.suite.general.optBoolean("red")) synchronized(this) {
                    @Suppress("DEPRECATION")
                    if (wifi == null) wifi = applicationContext.getSystemService(WifiManager::class.java).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "suite").apply { acquire() }
                    if (cpu == null) cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "suite:agentes").apply { acquire(24 * 3600_000L) }
                }
                app.vigilar(this, true)
            } catch (e: Exception) { Avisos.mostrar(app, "servidor", "No se ha podido encender el servidor", e.message.orEmpty()); stopSelf() }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        val app = application as SuiteApp
        app.vigilar(this, false)
        synchronized(this) { wifi?.release(); wifi = null; cpu?.takeIf { it.isHeld }?.release(); cpu = null }
        thread { app.suite.pararServidor() }
        super.onDestroy()
    }

    companion object {
        fun poner(c: Context, activo: Boolean) { val i = Intent(c, ServicioAgentes::class.java); if (activo) c.startForegroundService(i) else c.stopService(i) }
    }
}
