package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Lo que una herramienta puede llegar a hacer. De ello dependen los permisos y la confirmación. */
enum class Riesgo {
    /** Solo consulta. */
    LEER,

    /** Crea o cambia datos dentro de la suite; se puede deshacer. */
    ESCRIBIR,

    /** Llamar, enviar, emitir, presentar o borrar: la persona lo aprueba cada vez en el móvil. */
    CONFIRMAR,
}

/** Error que se le puede enseñar al agente tal cual. */
open class ErrorHerramienta(mensaje: String) : Exception(mensaje)

/**
 * Una acción que la suite ofrece al agente.
 *
 * [seccion] es null solo en las del propio núcleo. [esquema] es el JSON Schema de los argumentos.
 * [resumen] explica en una frase lo que va a pasar, para la pantalla de confirmación.
 */
class Herramienta(
    val nombre: String,
    val seccion: Seccion?,
    val descripcion: String,
    val riesgo: Riesgo,
    val esquema: JSONObject = JSONObject().put("type", "object").put("properties", JSONObject()),
    val resumen: (JSONObject) -> String = { it.toString() },
    val ejecutar: (JSONObject) -> Any,
) {
    init {
        require(Regex("[a-z0-9_]{1,64}").matches(nombre)) { "Nombre no válido: $nombre" }
        val prefijo = (seccion?.id ?: "suite") + "_"
        require(nombre.startsWith(prefijo)) { "$nombre debe empezar por $prefijo" }
    }
}

/**
 * Un agente externo con su propia clave. Solo se guarda la huella de la clave.
 *
 * [local]: la persona confirma que el modelo funciona en sus equipos. [permisos]: hasta qué riesgo
 * llega en cada sección; una sección que no aparece está cerrada.
 */
class Agente(
    val nombre: String,
    val huella: String,
    val local: Boolean = false,
    val permisos: Map<Seccion, Riesgo> = emptyMap(),
) {
    fun puede(h: Herramienta): Boolean {
        val s = h.seccion ?: return true
        if (s.sensible && !local) return false
        return h.riesgo <= (permisos[s] ?: return false)
    }

    companion object {
        fun claveNueva(): String {
            val b = ByteArray(24).also { SecureRandom().nextBytes(it) }
            return "suite_" + b.joinToString("") { "%02x".format(it) }
        }

        fun huella(clave: String): String =
            MessageDigest.getInstance("SHA-256").digest(clave.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}

/** Enseña la acción en el móvil y espera la respuesta. Debe devolver false si nadie contesta. */
fun interface Confirmador {
    fun confirmar(agente: Agente, herramienta: Herramienta, resumen: String): Boolean
}

/** Los estados de los paquetes de avatar de 9000-tokens que usa la suite. */
enum class EstadoAvatar(val id: String) {
    REPOSO("idle"), TRABAJANDO("working"), CREANDO("making_something"), HECHO("milestone_level_up"),
}

class Anotacion(val momento: Long, val agente: String, val herramienta: String, val resultado: String)

/**
 * El punto por el que pasa todo lo que hace un agente: comprueba permisos, pide confirmación, mueve
 * el avatar de la sección y deja constancia.
 */
class Nucleo(private val confirmador: Confirmador = Confirmador { _, _, _ -> false }) {
    private val herramientas = ConcurrentHashMap<String, Herramienta>()
    private val registro = ArrayDeque<Anotacion>()

    /** Avisos de cambio de avatar. Llegan desde el hilo de la petición, no desde el de la pantalla. */
    val alCambiarAvatar = CopyOnWriteArrayList<(Seccion, EstadoAvatar) -> Unit>()

    @Volatile var agentes: List<Agente> = emptyList()

    init {
        registrar(Herramienta("suite_secciones", null, "Lista las secciones de la suite y qué puedes hacer en cada una.", Riesgo.LEER) {
            JSONArray(Seccion.entries.map { s ->
                val suyas = herramientas.values.filter { it.seccion == s }.map { it.nombre }.sorted()
                JSONObject().put("id", s.id).put("titulo", s.titulo).put("resumen", s.resumen)
                    .put("disponible", suyas.isNotEmpty()).put("herramientas", JSONArray(suyas))
            })
        })
    }

    fun registrar(vararg nuevas: Herramienta) = nuevas.forEach {
        require(herramientas.putIfAbsent(it.nombre, it) == null) { "Herramienta repetida: ${it.nombre}" }
    }

    /** Cambia todas las herramientas de una sección: en Agente, las que ofrece cada aplicación instalada. */
    @Synchronized
    fun sustituir(s: Seccion, nuevas: List<Herramienta>) {
        require(nuevas.all { it.seccion == s })
        val n = nuevas.map { it.nombre }.toSet()
        herramientas.values.removeIf { it.seccion == s && it.nombre !in n }
        nuevas.forEach { herramientas[it.nombre] = it }
    }

    /** Las que esta aplicación ofrece a las demás. */
    fun propias(): List<Herramienta> = herramientas.values.filter { it.seccion != null }.sortedBy { it.nombre }

    private fun de(nombre: String) = herramientas[nombre] ?: throw ErrorHerramienta("No existe la herramienta «$nombre».")
    fun resumen(nombre: String, args: JSONObject): String = de(nombre).let { h -> completa(h, args); h.resumen(args) }

    /** Sin permisos ni preguntas, para lo que llega de otra aplicación o forma parte de algo ya aceptado. */
    fun directa(quien: String, nombre: String, args: JSONObject, confirmada: Boolean, resumen: String? = null): Any {
        val h = de(nombre)
        completa(h, args)
        if (h.riesgo == Riesgo.CONFIRMAR && !confirmada) throw ErrorHerramienta("Esto lo tiene que aceptar la persona en Agente.")
        if (resumen != null && h.resumen(args) != resumen) throw ErrorHerramienta(CAMBIADO)
        return hacer(quien, h, args)
    }

    fun agenteDe(clave: String): Agente? {
        val h = Agente.huella(clave).toByteArray()
        return agentes.find { MessageDigest.isEqual(it.huella.toByteArray(), h) }
    }

    fun visiblesPara(a: Agente): List<Herramienta> = herramientas.values.filter(a::puede).sortedBy { it.nombre }

    /** El nombre legible de una herramienta, para enseñar lo que está haciendo el asistente. */
    fun titulo(nombre: String): String = herramientas[nombre]?.descripcion?.substringBefore('.') ?: nombre

    fun actividad(): List<Anotacion> = synchronized(registro) { registro.toList() }

    fun ejecutar(a: Agente, nombre: String, args: JSONObject): Any {
        // Mismo mensaje si no existe o si no tiene permiso: no se revela lo que está cerrado.
        val h = herramientas[nombre]?.takeIf(a::puede)
            ?: throw ErrorHerramienta("No existe la herramienta «$nombre» o no tienes permiso para usarla.")
        completa(h, args)
        if (h.riesgo == Riesgo.CONFIRMAR) {
            val r = h.resumen(args)
            if (!confirmador.confirmar(a, h, r)) {
                anotar(a.nombre, h, "no confirmada")
                throw ErrorHerramienta("La persona no ha confirmado la acción. No se ha hecho nada.")
            }
            // Entre que se pregunta y se acepta pueden pasar dos minutos: se hace lo que se ha leído, o nada.
            if (h.resumen(args) != r) throw ErrorHerramienta(CAMBIADO)
        }
        return hacer(a.nombre, h, args)
    }

    private fun completa(h: Herramienta, args: JSONObject) {
        val faltan = h.esquema.optJSONArray("required")?.let { r -> (0 until r.length()).map(r::getString).filter { args.isNull(it) } }
        if (!faltan.isNullOrEmpty()) throw ErrorHerramienta("Faltan datos: ${faltan.joinToString()}.")
    }

    private fun hacer(a: String, h: Herramienta, args: JSONObject): Any {
        avatar(h, if (h.riesgo == Riesgo.LEER) EstadoAvatar.TRABAJANDO else EstadoAvatar.CREANDO)
        try {
            val r = h.ejecutar(args)
            anotar(a, h, "hecha")
            avatar(h, if (h.riesgo == Riesgo.LEER) EstadoAvatar.REPOSO else EstadoAvatar.HECHO)
            return r
        } catch (e: Exception) {
            anotar(a, h, "error")
            avatar(h, EstadoAvatar.REPOSO)
            throw e as? ErrorHerramienta ?: ErrorHerramienta("La acción ha fallado por un error interno.")
        }
    }

    private companion object { const val CAMBIADO = "Los datos han cambiado mientras se confirmaba. No se ha hecho nada: vuelve a intentarlo." }

    private fun avatar(h: Herramienta, e: EstadoAvatar) {
        h.seccion?.let { s -> alCambiarAvatar.forEach { it(s, e) } }
    }

    /** Se apunta quién hizo qué, nunca los datos. */
    private fun anotar(a: String, h: Herramienta, resultado: String) = synchronized(registro) {
        registro.addFirst(Anotacion(System.currentTimeMillis(), a, h.nombre, resultado))
        while (registro.size > 200) registro.removeLast()
    }
}
