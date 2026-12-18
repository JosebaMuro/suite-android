package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL

/** Lectura de páginas web como texto, para el modo lectura y para el agente. */
object Web {
    private const val MAXIMO = 3 shl 20
    private val ENTIDADES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "euro" to "€", "ntilde" to "ñ", "Ntilde" to "Ñ", "aacute" to "á", "eacute" to "é", "iacute" to "í",
        "oacute" to "ó", "uacute" to "ú", "uuml" to "ü", "iquest" to "¿", "iexcl" to "¡", "laquo" to "«", "raquo" to "»", "hellip" to "…", "ndash" to "–", "mdash" to "—", "rsquo" to "’", "lsquo" to "‘", "ldquo" to "“", "rdquo" to "”", "copy" to "©", "ordm" to "º", "ordf" to "ª")
    private val FUERA = Regex("<(script|style|noscript|template|svg|head|nav|footer|iframe)\\b.*?</\\1\\s*>|<!--.*?-->", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val SALTO = Regex("<(br|/p|/div|/ul|/ol|/h[1-6]|/tr|/section|/article|/blockquote)\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val PUNTO = Regex("<li\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ETIQUETA = Regex("<[^>]+>")
    private val ENTIDAD = Regex("&(#x[0-9a-fA-F]+|#\\d+|\\w+);")

    fun entidades(t: String): String = ENTIDAD.replace(t) { m ->
        val e = m.groupValues[1]
        val c = if (e.startsWith("#x")) e.drop(2).toIntOrNull(16) else if (e.startsWith("#")) e.drop(1).toIntOrNull() else null
        if (c != null && Character.isValidCodePoint(c)) String(Character.toChars(c)) else ENTIDADES[e] ?: m.value
    }

    fun texto(html: String): String = entidades(ETIQUETA.replace(PUNTO.replace(SALTO.replace(FUERA.replace(html, " ").replace(Regex("\\s+"), " "), "\n"), "\n• "), ""))
        .lines().map { it.replace(Regex("[ \u00a0]+"), " ").trim() }.joinToString("\n").replace(Regex("\n{3,}"), "\n\n").trim()

    /** Solo direcciones públicas: el agente no puede usar esto para curiosear la red de casa. */
    private fun comprobar(u: URL) {
        if (u.protocol !in setOf("http", "https")) throw ErrorHerramienta("Solo se pueden abrir direcciones http y https.")
        val d = try { InetAddress.getAllByName(u.host.trim('[', ']')) } catch (_: java.net.UnknownHostException) { throw ErrorHerramienta("No se encuentra ${u.host}.") }
        if (d.any { Servidor.privada(it) || it.isAnyLocalAddress || it.isMulticastAddress }) throw ErrorHerramienta("No se abren direcciones de la red local.")
    }

    fun leer(direccion: String): JSONObject {
        var u = try { URI(if ("://" in direccion) direccion else "https://$direccion").toURL() } catch (_: Exception) { throw ErrorHerramienta("La dirección no es válida.") }
        repeat(6) {
            comprobar(u)
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 15_000; c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (compatible; Suite)"); c.setRequestProperty("Accept", "text/html,text/plain;q=0.9,*/*;q=0.5")
            try {
                val k = try { c.responseCode } catch (e: java.io.IOException) { throw ErrorHerramienta("No se ha podido abrir: ${e.message}") }
                if (k in 300..399) { u = u.toURI().resolve((c.getHeaderField("Location") ?: throw ErrorHerramienta("Redirección sin destino.")).replace(" ", "%20")).toURL(); return@repeat }
                if (k >= 400) throw ErrorHerramienta("La página responde con un error $k.")
                val tipo = c.contentType.orEmpty()
                if (!tipo.startsWith("text/") && "html" !in tipo && "json" !in tipo && "xml" !in tipo) throw ErrorHerramienta("No es una página de texto ($tipo).")
                val b = c.inputStream.use { e -> val o = java.io.ByteArrayOutputStream(); val z = ByteArray(65536); while (o.size() < MAXIMO) { val n = e.read(z); if (n < 0) break; o.write(z, 0, n) }; o.toByteArray() }
                val cs = Regex("charset=[\"']?([\\w-]+)", RegexOption.IGNORE_CASE).let { r -> r.find(tipo) ?: r.find(b.toString(Charsets.ISO_8859_1).take(2000)) }?.groupValues?.get(1)
                val h = b.toString(runCatching { charset(cs ?: "UTF-8") }.getOrDefault(Charsets.UTF_8))
                val enlaces = Regex("<a\\s[^>]*href=[\"']([^\"'#]+)[\"'][^>]*>(.*?)</a>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).findAll(h).mapNotNull { m ->
                    val t = texto(m.groupValues[2]); val d = runCatching { u.toURI().resolve(entidades(m.groupValues[1]).trim().replace(" ", "%20")).toString() }.getOrNull()
                    if (t.isEmpty() || d == null || !d.startsWith("http")) null else JSONObject().put("texto", t.take(120)).put("url", d)
                }.distinctBy { it.getString("url") }.take(80).toList()
                return JSONObject().put("url", u.toString()).put("titulo", Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(h)?.let { texto(it.groupValues[1]) } ?: u.host)
                    .put("texto", (if ("html" in tipo) texto(h) else h).take(60_000)).put("enlaces", JSONArray(enlaces))
            } finally { c.disconnect() }
        }
        throw ErrorHerramienta("Demasiadas redirecciones.")
    }

    /** Lo que se escribe en la barra: una dirección o una búsqueda. */
    fun destino(t: String): String = t.trim().let {
        if (Regex("https?://\\S+").matches(it)) it else if (Regex("[^\\s/]+\\.[a-z]{2,}(/\\S*)?", RegexOption.IGNORE_CASE).matches(it)) "https://$it"
        else "https://duckduckgo.com/?q=" + java.net.URLEncoder.encode(it, "UTF-8")
    }
}
