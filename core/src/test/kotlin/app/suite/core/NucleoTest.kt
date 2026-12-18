package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NucleoTest {
    private var acepta = false
    private var preguntado = ""
    private var borrados = 0
    private val n = Nucleo { _, _, r -> preguntado = r; acepta }
    private val inv = Seccion.INVENTARIO
    private var servidor: Servidor? = null

    init {
        n.registrar(
            Herramienta("inventario_ver", inv, "Ver", Riesgo.LEER) { JSONArray(listOf("tornillo")) },
            Herramienta("inventario_anadir", inv, "Añadir", Riesgo.ESCRIBIR,
                JSONObject("""{"type":"object","properties":{"nombre":{"type":"string"}},"required":["nombre"]}""")) { it.getString("nombre") },
            Herramienta("inventario_borrar", inv, "Borrar", Riesgo.CONFIRMAR, resumen = { "Borrar ${it.optString("nombre")}" }) { borrados++; "ok" },
            Herramienta("inventario_roto", inv, "Falla", Riesgo.LEER) { error("ruta interna secreta") },
            Herramienta("nominas_ver", Seccion.NOMINAS, "Ver", Riesgo.LEER) { "1" },
        )
    }

    @AfterTest fun cerrar() { servidor?.close() }

    private fun agente(r: Riesgo, local: Boolean = false, s: Seccion = inv) = Agente("a", Agente.huella("k"), local, mapOf(s to r))
    private fun args(vararg p: Pair<String, Any>) = JSONObject().apply { p.forEach { put(it.first, it.second) } }

    @Test fun cadaPermisoLlegaHastaSuRiesgo() {
        fun ve(r: Riesgo) = n.visiblesPara(agente(r)).map { it.nombre }
        assertEquals(listOf("inventario_roto", "inventario_ver", "suite_secciones"), ve(Riesgo.LEER))
        assertTrue("inventario_anadir" in ve(Riesgo.ESCRIBIR) && "inventario_borrar" !in ve(Riesgo.ESCRIBIR))
        assertTrue("inventario_borrar" in ve(Riesgo.CONFIRMAR))
        assertFailsWith<ErrorHerramienta> { n.ejecutar(agente(Riesgo.LEER), "inventario_anadir", args("nombre" to "x")) }
    }

    @Test fun loSensibleSoloLoVeUnAgenteLocal() {
        assertFailsWith<ErrorHerramienta> { n.ejecutar(agente(Riesgo.CONFIRMAR, false, Seccion.NOMINAS), "nominas_ver", args()) }
        assertEquals("1", n.ejecutar(agente(Riesgo.LEER, true, Seccion.NOMINAS), "nominas_ver", args()))
    }

    @Test fun sinConfirmarNoPasaNada() {
        val a = agente(Riesgo.CONFIRMAR)
        assertFailsWith<ErrorHerramienta> { n.ejecutar(a, "inventario_borrar", args("nombre" to "tornillo")) }
        assertEquals(0, borrados)
        assertEquals("Borrar tornillo", preguntado)
        acepta = true
        n.ejecutar(a, "inventario_borrar", args("nombre" to "tornillo"))
        assertEquals(1, borrados)
        assertEquals(listOf("hecha", "no confirmada"), n.actividad().map { it.resultado })
    }

    @Test fun pideLosDatosObligatorios() {
        val e = assertFailsWith<ErrorHerramienta> { n.ejecutar(agente(Riesgo.ESCRIBIR), "inventario_anadir", args()) }
        assertTrue("nombre" in e.message!!)
    }

    @Test fun unFalloInternoNoSeFiltra() {
        val e = assertFailsWith<ErrorHerramienta> { n.ejecutar(agente(Riesgo.LEER), "inventario_roto", args()) }
        assertFalse("secreta" in e.message!!)
    }

    @Test fun elAvatarSigueLoQuePasa() {
        val v = mutableListOf<EstadoAvatar>()
        n.alCambiarAvatar += { s, e -> assertEquals(inv, s); v += e }
        n.ejecutar(agente(Riesgo.ESCRIBIR), "inventario_anadir", args("nombre" to "x"))
        n.ejecutar(agente(Riesgo.LEER), "inventario_ver", args())
        assertEquals(listOf(EstadoAvatar.CREANDO, EstadoAvatar.HECHO, EstadoAvatar.TRABAJANDO, EstadoAvatar.REPOSO), v)
    }

    @Test fun losNombresLlevanElPrefijoYNoSeRepiten() {
        assertFailsWith<IllegalArgumentException> { Herramienta("ver", inv, "", Riesgo.LEER) { "" } }
        assertFailsWith<IllegalArgumentException> { n.registrar(Herramienta("inventario_ver", inv, "", Riesgo.LEER) { "" }) }
    }

    @Test fun lasNotificacionesNoTienenRespuesta() {
        assertNull(Mcp(n, "1").atender(agente(Riesgo.LEER), """{"jsonrpc":"2.0","method":"notifications/initialized"}"""))
        assertEquals(-32700, Mcp(n, "1").atender(agente(Riesgo.LEER), "{")!!.getJSONObject("error").getInt("code"))
    }

    @Test fun soloRedesPrivadas() {
        fun p(d: String) = Servidor.privada(InetAddress.getByName(d))
        listOf("127.0.0.1", "192.168.1.9", "10.0.0.2", "172.20.0.1", "100.100.1.1", "fd00::1").forEach { assertTrue(p(it), it) }
        listOf("8.8.8.8", "100.200.1.1", "172.40.0.1", "2a00::1").forEach { assertFalse(p(it), it) }
    }

    private fun pedir(ruta: String, clave: String?, cuerpo: String? = null, trozos: Boolean = false): Pair<Int, String> {
        val c = URI("http://127.0.0.1:${servidor!!.puerto}$ruta").toURL().openConnection() as HttpURLConnection
        clave?.let { c.setRequestProperty("Authorization", "Bearer $it") }
        if (cuerpo != null) {
            c.doOutput = true
            if (trozos) c.setChunkedStreamingMode(16)
            c.outputStream.use { it.write(cuerpo.toByteArray()) }
        }
        val codigo = c.responseCode
        return codigo to ((if (codigo < 400) c.inputStream else c.errorStream)?.readBytes()?.decodeToString() ?: "")
    }

    @Test fun servidorHttp() {
        n.agentes = listOf(agente(Riesgo.ESCRIBIR))
        servidor = Servidor(n, "1", 0)
        assertEquals(401, pedir("/api/herramientas", null).first)
        assertEquals(401, pedir("/api/herramientas", "otra").first)
        assertTrue("inventario_ver" in pedir("/api/herramientas", "k").second)
        assertEquals("ñandú €", JSONObject(pedir("/api/herramientas/inventario_anadir", "k", """{"nombre":"ñandú €"}""", true).second).getString("resultado"))
        assertEquals(422, pedir("/api/herramientas/inventario_borrar", "k", "{}").first)
        assertEquals(400, pedir("/api/herramientas/inventario_anadir", "k", "{mal").first)
        assertEquals(413, pedir("/api/herramientas/inventario_anadir", "k", "x".repeat(1_100_000)).first)
        assertEquals(404, pedir("/otra", "k").first)
        assertEquals(405, pedir("/mcp", "k").first)
    }
}
