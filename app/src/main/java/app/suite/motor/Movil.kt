package app.suite.motor

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import app.suite.core.Cierre
import java.io.File

/** Lo que el autochequeo y el motor necesitan saber del móvil. */
class Movil(private val contexto: Context) {
    private val actividad = contexto.getSystemService(ActivityManager::class.java)
    private val memoria get() = ActivityManager.MemoryInfo().also(actividad::getMemoryInfo)

    val chip: String = Build.SOC_MODEL.takeIf { it.isNotBlank() && it != Build.UNKNOWN } ?: Build.HARDWARE
    val ramGb: Double get() = memoria.totalMem / GB
    val ramLibreGb: Double get() = memoria.availMem / GB
    val pocaMemoria: Boolean get() = memoria.lowMemory
    val caliente: Boolean
        get() = contexto.getSystemService(PowerManager::class.java).currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE
    val bateria: Int get() = contexto.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
    val cargando: Boolean get() = contexto.getSystemService(BatteryManager::class.java).isCharging

    /** Cambia al actualizar la app o Android. */
    val version: String get() = "${contexto.packageManager.getPackageInfo(contexto.packageName, 0).lastUpdateTime}|${Build.FINGERPRINT}"

    val gpu: Boolean = listOf(
        "/vendor/lib64/libOpenCL.so", "/system/vendor/lib64/libOpenCL.so", "/system/lib64/libOpenCL.so",
        "/vendor/lib64/egl/libGLES_mali.so", "/vendor/lib64/libOpenCL-pixel.so",
    ).any { File(it).exists() }

    fun ultimoCierre(): Cierre =
        when (actividad.getHistoricalProcessExitReasons(contexto.packageName, 0, 1).firstOrNull()?.reason) {
            ApplicationExitInfo.REASON_LOW_MEMORY -> Cierre.MEMORIA
            ApplicationExitInfo.REASON_CRASH, ApplicationExitInfo.REASON_CRASH_NATIVE, ApplicationExitInfo.REASON_ANR,
            ApplicationExitInfo.REASON_SIGNALED -> Cierre.CAIDA
            else -> Cierre.NORMAL
        }

    private companion object { const val GB = 1024.0 * 1024 * 1024 }
}
