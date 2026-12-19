package app.suite.core

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.InetSocketAddress
import java.net.URI
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Un FreeLLMAPI de mentira, con las mismas rutas y respuestas que el de verdad (0.16.55). */
private class Falso : ProcesoIA, AutoCloseable {
    override val version = "0.0.0"
    var cuenta: JSONObject? = null
    var apiKey = "freellmapi-uno"
    var proveedores = 0
    var arranques = 0; var paradas = 0
    var roto = false
    val sesiones = HashSet<String>()
    val pedidas = ArrayList<String>() // sesión de cada conversación
    private var s: HttpServer? = null

    private fun r(x: HttpExchange, k: Int, t: String) { val b = t.toByteArray(); x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(k, b.size.toLong()); x.responseBody.use { it.write(b) } }
    private fun error(x: HttpExchange, k: Int, m: String, tipo: String, codigo: String? = null) = r(x, k, JSONObject().put("error", JSONObject().put("message", m).put("type", tipo).apply { if (codigo != null) put("code", codigo) }).toString())

    override fun asegurar(aviso: (String) -> Unit): String {
        if (roto) throw java.io.IOException("falta Node")
        s?.let { return "http://127.0.0.1:${it.address.port}" }
        arranques++
        val h = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        h.createContext("/") { x ->
            val cuerpo = x.requestBody.readBytes().decodeToString()
            val ficha = x.requestHeaders.getFirst("Authorization").orEmpty().removePrefix("Bearer ")
            fun dentro() = ficha in sesiones
            when (x.requestURI.path) {
                "/api/auth/setup" -> if (cuenta != null) error(x, 409, "Setup already completed. Use login instead.", "setup_complete") else {
                    cuenta = JSONObject(cuerpo); val f = "s${sesiones.size}"; sesiones += f; r(x, 200, JSONObject().put("token", f).put("email", cuenta!!.getString("email")).toString())
                }
                "/api/auth/login" -> if (cuenta?.optString("password") != JSONObject(cuerpo).optString("password")) error(x, 401, "Invalid email or password", "authentication_error") else {
                    val f = "s${sesiones.size}"; sesiones += f; r(x, 200, JSONObject().put("token", f).toString())
                }
                "/api/auth/me" -> if (dentro()) r(x, 200, "{}") else error(x, 401, "Authentication required", "authentication_error")
                "/api/settings/api-key" -> if (dentro()) r(x, 200, JSONObject().put("apiKey", apiKey).toString()) else error(x, 401, "Authentication required", "authentication_error")
                "/api/keys" -> if (dentro()) r(x, 200, JSONArray(List(proveedores) { JSONObject().put("id", it) }).toString()) else error(x, 401, "Authentication required", "authentication_error")
                "/v1/chat/completions" -> when {
                    ficha != apiKey -> error(x, 401, "Invalid API key", "authentication_error")
                    proveedores == 0 -> error(x, 503, "No candidate model has a configured, usable provider key. Add provider API keys in the dashboard.", "service_unavailable", "no_providers_configured")
                    else -> { pedidas += x.requestHeaders.getFirst("X-Session-Id").orEmpty(); r(x, 200, JSONObject().put("choices", JSONArray().put(JSONObject().put("message", JSONObject().put("role", "assistant").put("content", "Hola")))).toString()) }
                }
                else -> error(x, 404, "Not found", "not_found")
            }
        }
        h.start(); s = h
        return "http://127.0.0.1:${h.address.port}"
    }

    override fun parar() { if (s != null) paradas++; s?.stop(0); s = null; sesiones.clear() }
    override fun close() = parar()
}

class FreeLlmTest {
    private val p = PlataformaPrueba()
    private val hola = listOf(JSONObject().put("role", "system").put("content", "Eres un asistente."), JSONObject().put("role", "user").put("content", "hola"))

    @Test fun creaSuCuentaTomaLaClaveYContesta() = Falso().use { f ->
        val x = FreeLlm(f, p.secretos)
        f.proveedores = 1
        assertEquals("Hola", x.modelo().responder(hola, emptyList()).getString("content"))
        // La contraseña es aleatoria, larga y solo queda en los secretos del equipo.
        val guardado = JSONObject(p.secretos.leer("freellm")!!)
        assertEquals(guardado.getString("password"), f.cuenta!!.getString("password"))
        assertTrue(guardado.getString("password").length >= 32)
        assertEquals("freellmapi-uno", guardado.getString("clave"))
        // Otra respuesta: ni arranca otra vez, ni vuelve a entrar, y sigue en la misma conversación.
        x.modelo().responder(hola, emptyList())
        assertEquals(1, f.arranques); assertEquals(1, f.sesiones.size)
        assertEquals(1, f.pedidas.toSet().size); assertTrue(f.pedidas[0].isNotEmpty())
    }

    @Test fun sinProveedoresLoDice() = Falso().use { f ->
        val x = FreeLlm(f, p.secretos)
        val e = assertFailsWith<ErrorHerramienta> { x.modelo().responder(hola, emptyList()) }
        assertTrue("ningún proveedor listo" in e.message!!, e.message)
        assertEquals(0, x.claves())
        f.proveedores = 2
        assertEquals(2, x.claves())
    }

    @Test fun trasReiniciarEntraConLaMismaCuenta() = Falso().use { f ->
        val x = FreeLlm(f, p.secretos)
        f.proveedores = 1
        x.modelo().responder(hola, emptyList())
        x.parar() // el servidor pierde las sesiones, pero conserva la cuenta
        assertEquals(1, f.paradas)
        assertEquals("Hola", FreeLlm(f, p.secretos).modelo().responder(hola, emptyList()).getString("content"))
        assertEquals(2, f.arranques)
    }

    @Test fun siCambiaLaClaveEnElPanelUsaLaNueva() = Falso().use { f ->
        val x = FreeLlm(f, p.secretos)
        f.proveedores = 1
        x.modelo().responder(hola, emptyList())
        f.apiKey = "freellmapi-dos"
        assertEquals("Hola", x.modelo().responder(hola, emptyList()).getString("content"))
        assertEquals("freellmapi-dos", JSONObject(p.secretos.leer("freellm")!!).getString("clave"))
    }

    @Test fun siCambiaLaContrasenaEnElPanelSigueConLaUltimaClave() = Falso().use { f ->
        val x = FreeLlm(f, p.secretos)
        f.proveedores = 1
        x.modelo().responder(hola, emptyList())
        f.cuenta!!.put("password", "otra distinta"); f.sesiones.clear()
        assertEquals("Hola", x.modelo().responder(hola, emptyList()).getString("content"))
        val (_, ficha) = x.panel()
        assertEquals("", ficha) // el panel se abre, pero pide la contraseña nueva
    }

    @Test fun elPanelSeAbreConLaSesionIniciada() = Falso().use { f ->
        val (url, ficha) = FreeLlm(f, p.secretos).panel()
        assertTrue(url.startsWith("http://127.0.0.1:")); assertTrue(ficha in f.sesiones)
    }

    @Test fun siNoArrancaLoDice() = Falso().use { f ->
        f.roto = true
        val e = assertFailsWith<ErrorHerramienta> { FreeLlm(f, p.secretos).modelo().responder(hola, emptyList()) }
        assertTrue("no arranca" in e.message!! && "falta Node" in e.message!!, e.message)
    }

    @Test fun elAsistenteLoUsaSinVerLoSensible() = Falso().use { f ->
        val conIncluido = object : Plataforma by p { override val freellm = FreeLlm(f, p.secretos) }
        val s = Suite(Files.createTempDirectory("suite").toFile(), "1", conIncluido)
        // Sin modelo dentro del equipo, el incluido es el que se usa si no se ha elegido otro.
        assertEquals("incluido", s.modeloElegido())
        f.proveedores = 1
        assertEquals("Hola", s.asistente().preguntar("hola"))
        // Reparte entre proveedores de internet: aunque esté marcado «en mis equipos», no ve lo sensible.
        s.general = s.general.put("ia", "incluido").put("ia_propia", true)
        assertFalse(s.asistente().veSensible)
        // Solo con el permiso expreso de la persona, que se puede retirar.
        s.incluidoVeSensible = true
        assertTrue(s.asistente().veSensible)
        s.incluidoVeSensible = false
        assertFalse(s.asistente().veSensible)
        // Y ese permiso vale solo para el incluido: no convierte en propio a otro servidor de internet.
        s.general = s.general.put("ia", "http").put("ia_propia", false)
        s.incluidoVeSensible = true
        assertEquals("http", s.modeloElegido()); assertFalse(s.asistente().veSensible)
        s.general = s.general.put("ia_propia", true)
        assertTrue(s.asistente().veSensible)
    }

    /**
     * Con el servidor de verdad, el que va dentro del APK, y el Node de este equipo (22.13 o posterior), al que
     * se hace creer que está en Android. SUITE_PRUEBA_FREELLM=carpeta donde está descomprimido server.zip.
     */
    @Test fun conElServidorDeVerdad() {
        val dir = System.getenv("SUITE_PRUEBA_FREELLM")?.let(::File) ?: return
        val tmp = Files.createTempDirectory("freellm").toFile()
        val android = File(tmp, "android.js").apply { writeText("Object.defineProperty(process,'platform',{value:'android'})") }
        val llm = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        llm.createContext("/") { x ->
            x.requestBody.readBytes()
            val b = JSONObject().put("id", "x").put("object", "chat.completion").put("model", "demo").put("choices", JSONArray().put(JSONObject().put("index", 0).put("finish_reason", "stop").put("message", JSONObject().put("role", "assistant").put("content", "Hola desde el proveedor"))))
                .put("usage", JSONObject().put("prompt_tokens", 1).put("completion_tokens", 1).put("total_tokens", 2)).toString().toByteArray()
            x.responseHeaders.add("Content-Type", "application/json"); x.sendResponseHeaders(200, b.size.toLong()); x.responseBody.use { it.write(b) }
        }
        llm.start()
        class Real(val proveedor: Boolean) : ProcesoIA {
            override val version = "real"
            var proceso: Process? = null; var url = ""
            override fun asegurar(aviso: (String) -> Unit): String {
                if (proceso?.isAlive == true) return url
                val puerto = java.net.ServerSocket(0).use { it.localPort }
                val b = ProcessBuilder("node", "--require", android.path, "--no-warnings=ExperimentalWarning", File(dir, "server/dist/index.js").path).directory(dir).redirectErrorStream(true).redirectOutput(File(tmp, "registro.txt"))
                b.environment().apply {
                    put("PORT", "$puerto"); put("HOST", "127.0.0.1"); put("NODE_ENV", "production"); put("FREEAPI_DB_PATH", File(tmp, "datos/freeapi.db").path); put("FREEAPI_ENV_PATH", File(tmp, "datos/.env").path)
                    put("ENCRYPTION_KEY", "ab".repeat(32)); put("FREELLMAPI_INSTALL_METHOD", "android-apk")
                    if (proveedor) put("FREEAPI_CONFIG_JSON", """{"customProviders":[{"baseUrl":"http://127.0.0.1:${llm.address.port}/v1","label":"prueba","apiKey":"k","models":[{"model":"demo","displayName":"demo"}]}]}""")
                }
                File(tmp, "datos").mkdirs()
                proceso = b.start(); url = "http://127.0.0.1:$puerto"
                repeat(150) { if (runCatching { (URI("$url/api/ping").toURL().openConnection() as java.net.HttpURLConnection).responseCode }.getOrNull() == 200) return url; Thread.sleep(200) }
                throw java.io.IOException("tarda demasiado: " + File(tmp, "registro.txt").readText().takeLast(600))
            }
            override fun parar() { proceso?.destroy(); proceso?.waitFor(); proceso = null }
        }
        try {
            // Recién instalado no tiene proveedores y lo dice.
            val vacio = Real(false); val a = FreeLlm(vacio, p.secretos)
            try {
                val e = assertFailsWith<ErrorHerramienta> { a.modelo().responder(hola, emptyList()) }
                assertTrue("ningún proveedor listo" in e.message!!, e.message)
                assertEquals(0, a.claves())
                assertTrue(a.panel().second.isNotEmpty())
            } finally { a.parar() }
            // Con un proveedor contesta, y tras reiniciar entra con la misma cuenta.
            val con = Real(true); val b = FreeLlm(con, p.secretos)
            try {
                assertEquals("Hola desde el proveedor", b.modelo().responder(hola, emptyList()).getString("content"))
                assertTrue(JSONObject(p.secretos.leer("freellm")!!).getString("clave").startsWith("freellmapi-"))
            } finally { b.parar() }
        } finally { llm.stop(0); tmp.deleteRecursively() }
    }
}
