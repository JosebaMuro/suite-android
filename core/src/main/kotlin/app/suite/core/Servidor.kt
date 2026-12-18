package app.suite.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * Servidor HTTP mínimo para los agentes:
 *  - POST /mcp                        Model Context Protocol
 *  - GET  /api/herramientas           las mismas herramientas, para programas sin MCP
 *  - POST /api/herramientas/{nombre}  ejecuta una, con sus argumentos en JSON
 *
 * Solo atiende a equipos de la red privada, siempre con clave, y nunca a páginas web (cabecera Origin).
 */
class Servidor(private val nucleo: Nucleo, version: String, puerto: Int = 8765, soloEsteEquipo: Boolean = true) : Closeable {
    private val mcp = Mcp(nucleo, version)
    private val hilos = ThreadPoolExecutor(2, 16, 30, TimeUnit.SECONDS, SynchronousQueue())
    private val escucha = ServerSocket().apply {
        reuseAddress = true
        bind(if (soloEsteEquipo) InetSocketAddress(InetAddress.getByName("127.0.0.1"), puerto) else InetSocketAddress(puerto))
    }
    private val aceptador = Executors.newSingleThreadExecutor()
    val puerto: Int get() = escucha.localPort

    init {
        aceptador.execute {
            while (!escucha.isClosed) {
                val s = try { escucha.accept() } catch (_: Exception) { continue }
                try { hilos.execute { s.use(::conexion) } } catch (_: RejectedExecutionException) { s.close() }
            }
        }
    }

    override fun close() {
        escucha.close()
        hilos.shutdownNow()
        aceptador.shutdownNow()
    }

    private class Respuesta(val codigo: Int, val cuerpo: String = "")
    private class Rechazo(val r: Respuesta) : Exception()

    private fun conexion(s: Socket) {
        try {
            s.soTimeout = 15_000
            val r = try { responder(s) } catch (e: Rechazo) { e.r }
            val b = r.cuerpo.toByteArray()
            val cabecera = "HTTP/1.1 ${r.codigo} ${TEXTOS[r.codigo] ?: "Error"}\r\nContent-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${b.size}\r\nCache-Control: no-store\r\nConnection: close\r\n" +
                (if (r.codigo == 401) "WWW-Authenticate: Bearer\r\n" else "") + "\r\n"
            s.getOutputStream().apply { write(cabecera.toByteArray()); write(b); flush() }
            // Vacía lo que quede por leer: si no, el cierre puede llegar antes que la respuesta.
            s.shutdownOutput()
            s.soTimeout = 500
            val resto = ByteArray(8192)
            var n = 0
            while (n < MAXIMO) n += s.getInputStream().read(resto).also { if (it < 0) return }
        } catch (_: Exception) {
            // Conexión cortada o mal formada: no hay a quién contestar.
        }
    }

    private fun responder(s: Socket): Respuesta {
        if (!privada(s.inetAddress)) return fallo(403, "Solo se atiende desde la red privada.")
        val e = BufferedInputStream(s.getInputStream())
        val partes = linea(e).split(' ')
        if (partes.size != 3) return fallo(400, "Petición no válida.")
        val cab = HashMap<String, String>()
        while (true) {
            val l = linea(e)
            if (l.isEmpty()) break
            if (cab.size > 100) return fallo(400, "Demasiadas cabeceras.")
            cab[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':', "").trim()
        }
        if ("origin" in cab) return fallo(403, "No se admiten peticiones desde páginas web.")
        val agente = cab["authorization"]?.takeIf { it.startsWith("Bearer ", true) }?.let { nucleo.agenteDe(it.substring(7).trim()) }
        if (agente == null) {
            Thread.sleep(300)
            return fallo(401, "Falta la clave o no es válida.")
        }
        val metodo = partes[0]
        val ruta = partes[1].substringBefore('?')
        return when {
            ruta == "/mcp" && metodo == "POST" ->
                mcp.atender(agente, cuerpo(e, cab))?.let { Respuesta(200, it.toString()) } ?: Respuesta(202)
            ruta == "/mcp" -> fallo(405, "Usa POST.")
            ruta == "/api/herramientas" && metodo == "GET" ->
                Respuesta(200, JSONObject().put("herramientas", JSONArray(nucleo.visiblesPara(agente).map(Mcp::describir))).toString())
            ruta.startsWith("/api/herramientas/") && metodo == "POST" -> try {
                val t = cuerpo(e, cab)
                val r = nucleo.ejecutar(agente, ruta.substringAfterLast('/'), if (t.isBlank()) JSONObject() else JSONObject(t))
                Respuesta(200, JSONObject().put("resultado", r).toString())
            } catch (x: ErrorHerramienta) {
                fallo(422, x.message!!)
            } catch (_: JSONException) {
                fallo(400, "JSON no válido.")
            }
            else -> fallo(404, "No existe.")
        }
    }

    private fun cuerpo(e: InputStream, cab: Map<String, String>): String {
        if (cab["transfer-encoding"].equals("chunked", true)) {
            val todo = java.io.ByteArrayOutputStream()
            while (true) {
                val n = linea(e).substringBefore(';').trim().toIntOrNull(16) ?: throw Rechazo(fallo(400, "Trozo no válido."))
                if (n < 0 || todo.size() + n.toLong() > MAXIMO) throw Rechazo(fallo(413, "Demasiado grande."))
                if (n == 0) break
                todo.write(leer(e, n))
                linea(e)
            }
            do { val fin = linea(e).isEmpty() } while (!fin)
            return todo.toString("UTF-8")
        }
        val n = (cab["content-length"] ?: "0").toLongOrNull() ?: throw Rechazo(fallo(400, "Longitud no válida."))
        if (n !in 0..MAXIMO) throw Rechazo(fallo(413, "Demasiado grande."))
        return String(leer(e, n.toInt()), Charsets.UTF_8)
    }

    private fun leer(e: InputStream, n: Int): ByteArray {
        val b = ByteArray(n)
        var i = 0
        while (i < n) i += e.read(b, i, n - i).also { if (it < 0) throw Rechazo(fallo(400, "Petición incompleta.")) }
        return b
    }

    private fun linea(e: InputStream): String {
        val t = StringBuilder()
        while (true) {
            val c = e.read()
            if (c < 0) throw Rechazo(fallo(400, "Petición incompleta."))
            if (c == '\n'.code) return t.toString().removeSuffix("\r")
            if (t.length >= 8192) throw Rechazo(fallo(400, "Línea demasiado larga."))
            t.append(c.toChar())
        }
    }

    companion object {
        private const val MAXIMO = 1L shl 20
        private val TEXTOS = mapOf(200 to "OK", 202 to "Accepted", 400 to "Bad Request", 401 to "Unauthorized", 403 to "Forbidden",
            404 to "Not Found", 405 to "Method Not Allowed", 413 to "Content Too Large", 422 to "Unprocessable Content")

        private fun fallo(c: Int, m: String) = Respuesta(c, JSONObject().put("error", m).toString())

        /** Red local, este mismo equipo o VPN tipo Tailscale (100.64.0.0/10). */
        fun privada(d: InetAddress): Boolean {
            if (d.isLoopbackAddress || d.isSiteLocalAddress || d.isLinkLocalAddress) return true
            val b = d.address
            return if (b.size == 4) b[0].toInt() == 100 && (b[1].toInt() and 0xC0) == 64 else (b[0].toInt() and 0xFE) == 0xFC
        }
    }
}
