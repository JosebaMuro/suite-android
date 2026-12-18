package app.suite

import android.app.Application
import app.suite.core.Autochequeo
import app.suite.core.Herramienta
import app.suite.core.Nucleo
import app.suite.core.Riesgo
import app.suite.motor.Arranque
import app.suite.motor.GestorMotor

class SuiteApp : Application() {
    val motor: GestorMotor by lazy { GestorMotor(this) }
    val autochequeo: Autochequeo by lazy { Arranque.autochequeo(this) }
    val nucleo: Nucleo by lazy {
        Nucleo().apply {
            registrar(Herramienta("suite_estado", null, "Resultado del último autochequeo de arranque.", Riesgo.LEER) { autochequeo.json() })
        }
    }
    val version: String by lazy { packageManager.getPackageInfo(packageName, 0).versionName ?: "?" }
}
