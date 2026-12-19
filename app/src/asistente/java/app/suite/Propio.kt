package app.suite

import app.suite.core.Comprobacion
import app.suite.core.ModeloIA
import app.suite.core.ProcesoIA
import app.suite.core.ModeloTexto
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Secretos
import app.suite.freellm.NodoIncluido
import app.suite.freellm.PanelIncluido
import app.suite.motor.GestorMotor

/** Lo que solo tiene Agente: el modelo dentro del móvil, el FreeLLMAPI incluido y el servidor para agentes de fuera. */
class Propio : Extras() {
    private var gestor: GestorMotor? = null
    @Synchronized private fun motor(app: SuiteApp) = gestor ?: GestorMotor(app).also { gestor = it }

    override fun modelo(app: SuiteApp): ModeloIA = ModeloTexto { i, t -> motor(app).responder(i, t).texto }
    override fun panelModelo(app: SuiteApp): (@androidx.compose.runtime.Composable () -> Unit) = { PanelModelo(motor(app)) }
    @Volatile private var nodo: NodoIncluido? = null
    override fun freellm(app: SuiteApp, secretos: Secretos): ProcesoIA? = if (NodoIncluido.hay(app)) NodoIncluido(app, secretos).also { nodo = it } else null
    override fun panelFreellm(app: SuiteApp): (@androidx.compose.runtime.Composable () -> Unit)? {
        val f = app.suite.plataforma.freellm ?: return null
        return { PanelIncluido(f) }
    }
    override fun servidor(c: android.content.Context, activo: Boolean) = ServicioAgentes.poner(c, activo)

    private fun bien(t: String) = Resultado(Salud.BIEN, t)
    private fun aviso(t: String) = Resultado(Salud.AVISO, t)

    override fun comprobaciones(app: SuiteApp): List<Comprobacion> {
        val motor = motor(app); val movil = motor.movil
        return listOf(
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
            Comprobacion("freellm", "FreeLLMAPI incluido") {
                if (app.suite.plataforma.freellm == null) aviso("Este APK no lo trae para este procesador")
                else bien("Versión ${nodo?.version}, " + if (nodo?.enMarcha == true) "en marcha" else "parado hasta que haga falta")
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
        )
    }
}
