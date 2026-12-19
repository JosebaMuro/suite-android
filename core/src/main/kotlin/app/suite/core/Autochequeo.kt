package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

enum class Salud(val etiqueta: String) { BIEN("Bien"), AVISO("Aviso"), FALLO("Fallo") }

class Resultado(val salud: Salud, val detalle: String, val reparado: Boolean = false)

/** [reparar] se intenta una sola vez si [comprobar] da FALLO; después se vuelve a comprobar. */
class Comprobacion(
    val id: String, val titulo: String, val plazoMs: Long = 5_000,
    val reparar: (() -> Unit)? = null,
    val comprobar: () -> Resultado,
)

/**
 * El autochequeo de arranque: pasa las comprobaciones, repara lo que puede y nunca se queda
 * colgado, porque cada una tiene un plazo.
 */
class Autochequeo(val comprobaciones: List<Comprobacion>) {
    @Volatile var ultimo: Map<String, Resultado> = emptyMap()
        private set

    fun ejecutar(alTerminar: (Comprobacion, Resultado) -> Unit = { _, _ -> }): Map<String, Resultado> {
        // Todas a la vez: el arranque espera lo que tarda la más lenta, no la suma.
        val grupo = Executors.newCachedThreadPool { Thread(it, "chequeo").apply { isDaemon = true } }
        val tareas = comprobaciones.map { c -> c to grupo.submit<Resultado> {
            var r = conPlazo(c)
            if (r.salud == Salud.FALLO && c.reparar != null) {
                val arreglo = conPlazo(Comprobacion(c.id, c.titulo, c.plazoMs) { c.reparar.invoke(); Resultado(Salud.BIEN, "") })
                if (arreglo.salud == Salud.BIEN) r = conPlazo(c).let { Resultado(it.salud, it.detalle, it.salud != Salud.FALLO) }
            }
            alTerminar(c, r)
            r
        } }
        val todo = linkedMapOf<String, Resultado>()
        for ((c, t) in tareas) todo[c.id] = t.get()
        grupo.shutdown()
        ultimo = todo
        return todo
    }

    private fun conPlazo(c: Comprobacion): Resultado {
        val hilo = Executors.newSingleThreadExecutor { Thread(it, "chequeo-${c.id}").apply { isDaemon = true } }
        return try {
            hilo.submit<Resultado> { c.comprobar() }.get(c.plazoMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            Resultado(Salud.FALLO, "No ha respondido en ${c.plazoMs / 1000} s")
        } catch (e: Exception) {
            val causa = e.cause ?: e
            Resultado(Salud.FALLO, causa.message ?: causa.javaClass.simpleName)
        } finally {
            hilo.shutdownNow()
        }
    }

    fun texto(): String = comprobaciones.joinToString("\n") { c ->
        val r = ultimo[c.id]
        "[${r?.salud?.etiqueta ?: "Sin comprobar"}] ${c.titulo}: ${r?.detalle.orEmpty()}" + if (r?.reparado == true) " (reparado)" else ""
    }

    fun json(): JSONArray = JSONArray(comprobaciones.map { c ->
        val r = ultimo[c.id]
        JSONObject().put("comprobacion", c.titulo).put("estado", r?.salud?.etiqueta ?: "Sin comprobar")
            .put("detalle", r?.detalle.orEmpty()).put("reparado", r?.reparado ?: false)
    })

    companion object {
        /** Levanta el servidor en un puerto libre y le habla como un agente: con clave entra y sin ella no. */
        fun probarServidor(version: String): Resultado {
            val clave = Agente.claveNueva()
            val nucleo = Nucleo().apply { agentes = listOf(Agente("autochequeo", Agente.huella(clave))) }
            Servidor(nucleo, version, 0).use { s ->
                fun pedir(k: String): String = java.net.Socket("127.0.0.1", s.puerto).use { c ->
                    c.soTimeout = 3_000
                    c.getOutputStream().write("GET /api/herramientas HTTP/1.1\r\nHost: localhost\r\nAuthorization: Bearer $k\r\n\r\n".toByteArray())
                    c.getInputStream().readBytes().decodeToString()
                }
                val bien = pedir(clave)
                check(bien.startsWith("HTTP/1.1 200") && "suite_secciones" in bien) { "El servidor no contesta como debe" }
                check(pedir("otra").startsWith("HTTP/1.1 401")) { "El servidor acepta claves no válidas" }
            }
            return Resultado(Salud.BIEN, "Responde y rechaza claves no válidas")
        }
    }
}
