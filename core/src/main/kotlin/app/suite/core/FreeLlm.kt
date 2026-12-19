package app.suite.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.security.SecureRandom

/** El FreeLLMAPI que trae la aplicación, como proceso. Lo pone cada plataforma; sus métodos bloquean. */
interface ProcesoIA {
    /** La versión de FreeLLMAPI que viene dentro. */
    val version: String

    /** Lo arranca si no está en marcha y devuelve su dirección, como http://127.0.0.1:3001. */
    fun asegurar(aviso: (String) -> Unit = {}): String
    fun parar()
}

/**
 * FreeLLMAPI dentro de la aplicación: crea su cuenta, entra en ella y toma la clave con la que se le piden
 * respuestas. A la persona solo le queda poner en el panel las claves de los proveedores que quiera usar.
 */
class FreeLlm(private val proceso: ProcesoIA, private val secretos: Secretos) {
    val version get() = proceso.version
    @Volatile private var ficha = "" // la sesión del panel
    private var ultimo: Triple<String, String, ModeloHttp>? = null

    /** Correo y contraseña de la cuenta, y la última clave conocida. La contraseña es aleatoria y no sale del equipo. */
    private fun cuenta(): JSONObject = secretos.leer("freellm")?.let { runCatching { JSONObject(it) }.getOrNull() }
        ?: JSONObject().put("email", "equipo@suite.local").put("password", ByteArray(18).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) })
            .also { secretos.guardar("freellm", it.toString()) }

    private fun api(base: String, metodo: String, ruta: String, cuerpo: JSONObject? = null): Pair<Int, String> {
        val c = URI("$base/api/$ruta").toURL().openConnection() as HttpURLConnection
        try {
            c.requestMethod = metodo; c.connectTimeout = 5_000; c.readTimeout = 20_000
            if (ficha.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $ficha")
            if (cuerpo != null) { c.doOutput = true; c.setRequestProperty("Content-Type", "application/json"); c.outputStream.use { it.write(cuerpo.toString().toByteArray()) } }
            val k = c.responseCode
            return k to (if (k < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
        } finally { c.disconnect() }
    }

    /** Crea la cuenta la primera vez y entra en ella las demás. */
    private fun entrar(base: String) {
        val q = cuenta().let { JSONObject().put("email", it.getString("email")).put("password", it.getString("password")) }
        ficha = ""
        var r = api(base, "POST", "auth/setup", q)
        if (r.first == 409) r = api(base, "POST", "auth/login", q)
        if (r.first >= 300) throw ErrorHerramienta("FreeLLMAPI no deja entrar en su cuenta (${r.first}).")
        ficha = JSONObject(r.second).getString("token")
    }

    private fun conSesion(base: String, ruta: String): String {
        var r = if (ficha.isEmpty()) 401 to "" else api(base, "GET", ruta)
        if (r.first == 401 || r.first == 403) { entrar(base); r = api(base, "GET", ruta) }
        if (r.first >= 300) throw ErrorHerramienta("FreeLLMAPI responde con un error ${r.first}.")
        return r.second
    }

    /** Se consulta cada vez, porque en el panel se puede cambiar. */
    private fun clave(base: String): String {
        val q = cuenta()
        val k = try { JSONObject(conSesion(base, "settings/api-key")).getString("apiKey") } catch (e: ErrorHerramienta) {
            // Si se cambió la contraseña en el panel ya no se puede entrar, pero sirve la última clave conocida.
            return q.optString("clave").ifEmpty { throw e }
        }
        if (k != q.optString("clave")) secretos.guardar("freellm", q.put("clave", k).toString())
        return k
    }

    private fun <T> hablar(hacer: () -> T): T = try { hacer() } catch (e: IOException) {
        throw ErrorHerramienta("FreeLLMAPI no contesta. Vuelve a intentarlo.")
    } catch (e: JSONException) { throw ErrorHerramienta("FreeLLMAPI ha dado una respuesta que no se entiende.") }

    private fun base(aviso: (String) -> Unit): String = try { proceso.asegurar(aviso) } catch (e: ErrorHerramienta) { throw e } catch (e: Exception) {
        throw ErrorHerramienta("FreeLLMAPI no arranca: ${e.message ?: e.javaClass.simpleName}")
    }

    /** Lo arranca si hace falta y devuelve su dirección y su clave. */
    @Synchronized
    fun listo(aviso: (String) -> Unit = {}): Pair<String, String> = base(aviso).let { b -> b to hablar { clave(b) } }

    /** El modelo del asistente. Mantiene la misma sesión mientras no cambien la dirección ni la clave. */
    fun modelo(nombre: String = "auto"): ModeloIA = ModeloIA { mensajes, herramientas ->
        val (b, k) = listo()
        val m = synchronized(this) { ultimo?.takeIf { it.first == b && it.second == k }?.third ?: ModeloHttp("$b/v1", nombre, k).also { ultimo = Triple(b, k, it) } }
        m.responder(mensajes, herramientas)
    }

    /** Dirección del panel y la sesión con la que se abre sin pedir contraseña (vacía si ya no se puede entrar). */
    @Synchronized
    fun panel(aviso: (String) -> Unit = {}): Pair<String, String> {
        val b = base(aviso)
        runCatching { hablar { conSesion(b, "auth/me") } }.onFailure { if (ficha.isEmpty()) runCatching { hablar { entrar(b) } } }
        return b to ficha
    }

    /**
     * Cuántos proveedores tiene listos: los que tienen clave y los que no la piden, que FreeLLMAPI activa él
     * solo la primera vez que consigue su catálogo por internet. Sin ninguno no puede contestar.
     */
    @Synchronized
    fun claves(aviso: (String) -> Unit = {}): Int = base(aviso).let { b -> hablar { JSONArray(conSesion(b, "keys")).length() } }

    @Synchronized
    fun parar() { ficha = ""; ultimo = null; proceso.parar() }
}
