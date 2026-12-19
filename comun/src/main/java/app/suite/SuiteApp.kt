package app.suite

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import app.suite.core.Autochequeo
import app.suite.core.ErrorHerramienta
import app.suite.core.Suite
import app.suite.core.Comprobacion
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Seccion
import java.io.File
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class SuiteApp : Application() {
    /** Qué aplicación del ecosistema es esta: lo dice el final de su paquete, como app.suite.correo. */
    val pieza: Seccion by lazy { Seccion.deId(packageName.substringAfterLast('.')) ?: error("Paquete desconocido: $packageName") }
    val extras: Extras by lazy { Extras.cargar() }
    val vecinos by lazy { VecinosAndroid(this) }
    val version: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName ?: "?" }
    val suite: Suite by lazy {
        Suite(File(filesDir, "suite"), version, PlataformaAndroid(this), setOf(pieza), vecinos).also { s ->
            s.almacen.alCambiarLoMio += { vecinos.avisar() }
            s.almacen.alCambiar += { if (pieza == Seccion.CONTACTOS) Avisos.programar(this) }
            s.alCambiarPendientes += { Avisos.confirmaciones(this, s.pendientes.firstOrNull()) }
        }
    }
    val autochequeo: Autochequeo by lazy {
        Autochequeo(listOf(Comprobacion("archivos", "Archivos de la aplicación") {
            val faltan = (if (pieza == Seccion.ASISTENTE) Seccion.entries else listOf(pieza)).filter { assets.list("${it.id}/cuadros")?.size != 8 }
            if (faltan.isEmpty()) Resultado(Salud.BIEN, "Completos") else Resultado(Salud.AVISO, "Falta el avatar de ${faltan.joinToString { it.titulo }}. Reinstala la aplicación")
        }) + suite.comprobaciones() + extras.comprobaciones(this))
    }

    /** Al abrir la aplicación: entrega lo pendiente, iguala los datos de la empresa y, en Agente, mira qué hay instalado. */
    fun ponerseAlDia() = thread { runCatching { suite.almacen.repartir(); suite.repartirEmpresa(); suite.descubrir() } }


    /** Para no avisar con una notificación de lo que ya se ve en pantalla. */
    @Volatile var visible = false

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOfNotNull(
            NotificationChannel("agenda", if (pieza == Seccion.ASISTENTE) "Rutinas y avisos" else "Citas y tareas", NotificationManager.IMPORTANCE_HIGH),
            NotificationChannel("confirmar", "Confirmaciones", NotificationManager.IMPORTANCE_HIGH).takeIf { pieza == Seccion.ASISTENTE },
            NotificationChannel("servidor", "Servidor de agentes", NotificationManager.IMPORTANCE_LOW).takeIf { pieza == Seccion.ASISTENTE },
        ))
    }

    /** Abre una pantalla. Con la aplicación detrás Android no deja, así que se avisa para que la abra la persona. */
    fun lanzar(i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (visible) try { startActivity(i) } catch (_: android.content.ActivityNotFoundException) { throw ErrorHerramienta("No hay ninguna aplicación para abrirlo.") }
        else Avisos.abrible(this, i)
    }

    private var reloj: ScheduledExecutorService? = null
    private val usos = HashSet<Any>()

    /** Las rutinas se miran cada medio minuto mientras haya pantalla o servicio. */
    @Synchronized
    fun vigilar(quien: Any, activo: Boolean) {
        if (pieza != Seccion.ASISTENTE) return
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
