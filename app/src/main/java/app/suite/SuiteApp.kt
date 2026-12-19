package app.suite

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import app.suite.core.Autochequeo
import app.suite.core.Suite
import app.suite.motor.Arranque
import app.suite.motor.GestorMotor
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

class SuiteApp : Application() {
    val motor: GestorMotor by lazy { GestorMotor(this) }
    val version: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName ?: "?" }
    val suite: Suite by lazy {
        Suite(File(filesDir, "suite"), version, PlataformaAndroid(this)).also { s ->
            s.almacen.alCambiar += { Avisos.programar(this) }
            s.alCambiarPendientes += { Avisos.confirmaciones(this, s.pendientes.firstOrNull()) }
        }
    }
    val autochequeo: Autochequeo by lazy { Arranque.autochequeo(this) }

    /** Para no avisar con una notificación de lo que ya se ve en pantalla. */
    @Volatile var visible = false

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel("agenda", "Citas, tareas y rutinas", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel("confirmar", "Confirmaciones", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel("servidor", "Servidor de agentes", NotificationManager.IMPORTANCE_LOW),
        ))
    }

    private var reloj: ScheduledExecutorService? = null
    private val usos = HashSet<Any>()

    /** Las rutinas se miran cada medio minuto mientras haya pantalla o servicio. */
    @Synchronized
    fun vigilar(quien: Any, activo: Boolean) {
        if (activo) usos += quien else usos -= quien
        if (usos.isEmpty()) { reloj?.shutdown(); reloj = null } else if (reloj == null) reloj = Executors.newSingleThreadScheduledExecutor().also { r ->
            r.scheduleWithFixedDelay({
                runCatching {
                    val ahora = LocalDateTime.now()
                    suite.secretaria.rutinasPendientes(ahora).forEach { x -> suite.secretaria.hacer(x, ahora).let { Avisos.mostrar(this, "rutina-${it.getString("id")}", it.getString("rutina"), it.getString("texto")) } }
                }
            }, 10, 30, TimeUnit.SECONDS)
        }
    }
}
