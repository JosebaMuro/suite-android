package app.suite.motor

import app.suite.SuiteApp
import app.suite.core.Autochequeo
import app.suite.core.Comprobacion
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Seccion
import java.io.File

/** Las comprobaciones que se pasan cada vez que arranca la app. */
object Arranque {
    private fun bien(t: String) = Resultado(Salud.BIEN, t)
    private fun aviso(t: String) = Resultado(Salud.AVISO, t)

    fun autochequeo(app: SuiteApp): Autochequeo {
        val motor = app.motor
        val movil = motor.movil
        return Autochequeo(listOf(
            Comprobacion("archivos", "Archivos de la app") {
                val faltan = Seccion.entries.filter { app.assets.list(it.id)?.toSet()?.containsAll(listOf("avatar.json", "avatar.webp")) != true }
                if (faltan.isEmpty()) bien("${Seccion.entries.size} secciones completas")
                else aviso("Falta el avatar de ${faltan.joinToString { it.titulo }}. Reinstala la app")
            },
            Comprobacion("disco", "Almacenamiento") {
                val prueba = File(app.filesDir, "chequeo.tmp")
                try {
                    prueba.writeText("suite")
                    check(prueba.readText() == "suite") { "No se puede leer lo que se guarda" }
                } finally {
                    prueba.delete()
                }
                val gb = app.filesDir.usableSpace / 1e9
                val t = "%.1f GB libres".format(gb)
                if (gb < 1) aviso("$t: libera espacio") else bien(t)
            },
            Comprobacion("servidor", "Servidor para agentes") { Autochequeo.probarServidor(app.version) },
            Comprobacion("movil", "Móvil") {
                val t = "${movil.chip}, ${"%.0f".format(movil.ramGb)} GB de memoria, " + if (movil.gpu) "GPU disponible" else "sin GPU compatible"
                when {
                    movil.caliente -> aviso("$t. Está muy caliente: la IA irá lenta")
                    movil.pocaMemoria -> aviso("$t. Queda poca memoria libre: cierra otras apps")
                    movil.bateria in 1..15 && !movil.cargando -> aviso("$t. Batería al ${movil.bateria} %")
                    else -> bien(t)
                }
            },
            Comprobacion("ajuste", "Arranque anterior", reparar = motor::olvidarEstado) {
                motor.revisarArranque().let { if (it.isEmpty()) bien("Sin incidencias") else aviso(it.joinToString(". ")) }
            },
            // La primera vez tras descargar calcula la huella de varios GB.
            Comprobacion("modelo", "Modelo local", plazoMs = 120_000) {
                val f = motor.modelo
                val p = motor.progreso
                when {
                    p != null -> aviso("Descargando, ${(p * 100).toInt()} %")
                    f == null -> aviso("Todavía no hay ninguno")
                    else -> { motor.comprobarModelo(); bien(motor.nombre(f)) }
                }
            },
        ))
    }
}
