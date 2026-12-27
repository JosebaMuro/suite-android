package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Otro programa de la casa que la suite sabe traer a este equipo. Cada uno sigue en su lenguaje y en su
 * repositorio: aquí solo se dice dónde se publica y qué archivo le toca a cada sistema.
 *
 * Los patrones son expresiones regulares sobre el nombre del archivo publicado. Sin patrón para un sistema, se
 * elige por la extensión y la arquitectura; con [soloFuente] no se busca nada: solo hay código.
 */
class Proyecto(
    val id: String, val nombre: String, val repo: String, val resumen: String, val lenguaje: String,
    val android: String? = null, val windows: String? = null, val linux: String? = null,
    val windowsArm: String? = null, val linuxArm: String? = null,
    /** El paquete de su aplicación de Android, para abrirla si ya está instalada. */
    val paquete: String? = null, val soloFuente: Boolean = false,
    /** Una aplicación de la propia suite: solo se ofrece en Android, donde cada sección se instala aparte. */
    val pieza: Boolean = false,
    /** Su repositorio es privado: hace falta una clave de GitHub que lo lea, y nunca viaja en los volúmenes. */
    val privado: Boolean = false,
) {
    val pagina: String get() = "https://github.com/$repo"

    internal fun patron(sistema: String): String? = when (sistema) {
        "android" -> android; "windows-x64" -> windows; "linux-x64" -> linux; "windows-arm64" -> windowsArm; "linux-arm64" -> linuxArm
        else -> null
    }
}

/** Lo que hay publicado de un proyecto para este sistema. */
class Publicado(val version: String, val archivo: String, val bytes: Long, val url: String, val sha256: String?, val fecha: String) {
    /** Viene de los volumenes .dat que acompanan al instalador, no de internet. */
    val sinConexion: Boolean get() = url == DAT
    fun json(): JSONObject = JSONObject().put("version", version).put("origen", if (sinConexion) "datos sin conexión" else "GitHub").put("archivo", archivo).put("megas", (bytes + 524_288) / 1_048_576).put("fecha", fecha.take(10))
}

internal const val DAT = "dat:"

/** Lo que cada sistema sabe hacer con un programa: abrirlo, saber si sigue en marcha y pararlo. */
interface Programas {
    /** En Android: si la aplicación con ese paquete está instalada. */
    fun instalado(paquete: String): Boolean = false
    fun lanzar(paquete: String) {}

    /** Pone en marcha [f], que es lo que devuelve [Proyectos.listo]. */
    fun arrancar(id: String, f: File)
    fun enMarcha(id: String): Boolean = false
    fun parar(id: String) {}
}

/** Por dónde se habla con GitHub. En las pruebas se cambia por una de mentira. */
interface Red {
    fun leer(url: String, clave: String?): String
    fun bajar(url: String, clave: String?, destino: File, avance: (Long) -> Unit)
}

object Catalogo {
    private const val YO = "JosebaMuro"

    // En Windows se prefiere el zip portable al instalador cuando lo hay: asi el panel puede arrancar y parar el programa.
    /** Todos los proyectos. Los que llevan `privado` solo los ve quien pone una clave de GitHub que los lea. */
    val todos = listOf(
        Proyecto("agente_ia", "Agente IA", "$YO/Nexus-AI", "Oficina de IA local: agentes por gremio, bolsa, mundo, Terminal IA, memoria y documentos", "Python",
            "android-autonomo\\.apk$", "Setup-.*windows-x64\\.exe$", "linux-x86_64\\.AppImage$", "Setup-.*windows-arm64\\.exe$", "linux-aarch64\\.AppImage$", "ai.nexus.office.autonomo"),
        Proyecto("infinito", "Infinito (9000 tokens)", "$YO/9000-tokens", "Chat de IA gratis con FreeLLMAPI, voz y avatares", "Go",
            "^infinito-android-arm64\\.apk$", "^infinito-win-x64\\.exe$", "^infinito-linux-x64$", null, "^infinito-linux-arm64$", "app.infinito.tui"),
        Proyecto("freellmapi", "FreeLLMAPI", "$YO/Freellmapi-apk", "Los planes gratis de decenas de proveedores como una API local compatible con OpenAI", "Kotlin y Node",
            "arm64-v8a\\.apk$", "windows.*x64\\.zip$", "linux.*x64\\.tar\\.gz$", null, "linux.*arm64\\.tar\\.gz$", "io.github.josebamuro.freellmapi"),
        Proyecto("dialogo", "Diálogo", "$YO/Dialogo", "Dos agentes de IA conversan y aprenden uno del otro", "Go",
            "android\\.apk$", "windows-x64\\.zip$", "linux-x64\\.tar\\.gz$", "windows-arm64\\.zip$", "linux-arm64\\.tar\\.gz$", "org.dialogo"),
        Proyecto("programador", "CodeForge (Programador)", "$YO/Programador", "Agente que programa solo, con FreeLLMAPI o llama.cpp", "Python",
            "CodeForge-Android-.*\\.apk$", "CodeForge-portable-windows\\.zip$", "Installer-linux-x64\\.run$", null, "Installer-linux-arm64\\.run$"),
        Proyecto("cientifico", "Científico", "$YO/cient-fico", "Agente de ciencia que busca, lee, razona y tiene su propio ordenador", "Python", soloFuente = true),
        Proyecto("langgraph", "LangGraph Chat", "$YO/langgraph-chat-ap", "Chat con un agente LangGraph", "TypeScript, Rust y Python",
            "android\\.apk$", "x64-setup\\.exe$", "\\.AppImage$", paquete = "com.josebamuro.langgraphchat"),
        Proyecto("cerebro", "Cerebro local", "$YO/Asistente-github-public", "Asistente local: el ordenador piensa y el móvil captura", "Python y Kotlin",
            "Cerebro\\.apk$", "Cerebro-windows-x64\\.zip$", "Cerebro-x86_64\\.AppImage$", paquete = "local.cerebro"),
        Proyecto("studio", "Studio IA Local", "$YO/Prueba", "Estudio de IA multimodal y multiagente, todo en local", "Python y Kotlin",
            "^StudioIA-Android\\.apk$", "Windows-x64\\.zip$"),
        Proyecto("johnny5", "Johnny 5", "$YO/johnny5", "Chat con un robot curioso", "JavaScript", paquete = "com.johnny5.chat", soloFuente = true),
        Proyecto("agente_bolsa", "Agente Bolsa", "$YO/agente-bolsa", "Agente de inversión prudente con Alpaca como bróker", "Kotlin",
            "AgenteBolsa-.*\\.apk$", "windows-x64-portable\\.zip$", "\\.AppImage$", paquete = "com.agentebolsa.app"),
        Proyecto("efesto", "Efesto (Herrero)", "$YO/Herrero", "Oficina técnica de estructuras metálicas", "Dart (Flutter)",
            "Efesto-android-arm64\\.apk$", "windows-portable\\.zip$", "linux-x64\\.tar\\.gz$", null, "linux-arm64\\.AppImage$", "es.herrero.herrero"),
        Proyecto("artista", "Artista", "$YO/artista", "Generador local de imágenes con un agente que mejora el prompt", "Kotlin y C++",
            "android-arm64\\.apk$", "windows-x64\\.zip$", "linux-x64\\.tar\\.gz$", paquete = "app.artista"),
        Proyecto("visita3d", "Visita 3D", "$YO/visita3d", "Visitas virtuales de 360° a partir de fotos", "JavaScript", soloFuente = true),
        Proyecto("archivador", "Web Book Archiver", "$YO/web-book-archiver", "Guarda sitios web enteros como libros, sin publicidad", "Python y Kotlin",
            "android\\.apk$", "win64-portable\\.zip$", "\\.AppImage$"),
        Proyecto("rol", "Amo del Calabozo (Rol-master)", "$YO/Rol-master", "Director de partidas de rol con IA local, voces, música y mapas", "Dart (Flutter)",
            "android-arm64\\.apk$", "windows-x64-portable\\.zip$", "linux-x64\\.tar\\.gz$", paquete = "com.josebamuro.director_de_rol"),
        Proyecto("juegos", "Juegos Reunidos", "$YO/juegos", "Colección de juegos y herramientas", "Kotlin y Python",
            "JuegosReunidos-.*\\.apk$", null, "juegos-linux\\.tar\\.gz$", paquete = "com.joseba.juegos"),
        Proyecto("flipper", "Flipper Zero", "$YO/flipperZero", "Firmware Momentum ligero y mando para el Flipper Zero", "C y Kotlin",
            "FlipperRemote.*\\.apk$", paquete = "es.flipperremote"),
        Proyecto("iso", "ISO de la suite", "$YO/suite-iso", "Debian en modo texto con todos los proyectos y un panel para la red local", "Bash y Python", soloFuente = true),
        Proyecto("facturas", "Facturas IA", "$YO/facturas-ia", "Lee facturas con IA local, compara precios entre proveedores y exporta a Excel y GnuCash", "Kotlin y Python",
            "facturas-ia\\.apk$", paquete = "app.facturasia", privado = true),
        Proyecto("mekari", "MEKARI Oficina IA", "$YO/mekari-oficina-ia", "Oficina administrativa local para pymes de Bizkaia: TicketBAI, tesorería, nóminas e impuestos", "Python",
            "android-arm64\\.apk$", "windows-x64\\.zip$", "linux-x64\\.tar\\.gz$", privado = true),
        Proyecto("m5stick", "M5StickC Plus2", "$YO/m5stickc-plus2-pentest-suite", "Firmware Bruce y grabadores para el M5StickC Plus2, para pruebas autorizadas", "Kotlin y C++",
            "M5Plus2Flasher.*\\.apk$", "esp-flasher-windows-portable\\.zip$", "esp-flasher-x86_64\\.AppImage$", paquete = "com.pentestsuite.m5flasher", privado = true),
        Proyecto("cerebro_privado", "Cerebro local (desarrollo)", "$YO/Asistente-github", "El repositorio de trabajo de Cerebro local", "Python y Kotlin", soloFuente = true, privado = true),
        Proyecto("agente_cpp", "Agente IA, edición C++", "$YO/Agente-Ia", "La edición C++ de Agente IA, que ya no se publica", "C++", soloFuente = true, privado = true),
        Proyecto("nexusled", "NexusLED", "$YO/Nexusled", "Led para Nexus", "C++", soloFuente = true, privado = true),
        Proyecto("ia_studio", "IA Studio", "$YO/IA-studio", "Estudio de entrenamiento de IA", "", soloFuente = true, privado = true),
    )

    /** Lo que puede ir en los volúmenes .dat. */
    val publicos get() = todos.filter { !it.privado }

    /** Las demás aplicaciones de la suite, para instalarlas en Android desde esta sin ir a buscarlas una a una. */
    val piezas = Seccion.entries.filter { it != Seccion.PROYECTOS }.map { s ->
        val n = java.text.Normalizer.normalize(s.titulo, java.text.Normalizer.Form.NFD).filter { it.isLetter() && it.code < 128 }
        Proyecto("suite_${s.id}", s.titulo, "$YO/suite-android", s.resumen, "Kotlin", "android-$n\\.apk$", paquete = "app.suite.${s.id}", pieza = true)
    }
}

/**
 * Trae a este equipo los demás proyectos: mira qué hay publicado, lo descarga comprobando su huella y lo deja
 * listo para abrir. [sistema] es android, windows-x64, linux-x64, windows-arm64 o linux-arm64.
 */
class Proyectos(
    private val carpeta: File, val sistema: String, private val propios: () -> List<JSONObject>, private val clave: () -> String?, private val red: Red = RedGitHub,
    /** Carpetas donde pueden estar los volúmenes .dat, además de la propia. */
    private val dondeDatos: () -> List<File> = { emptyList() },
) {
    private class Mirado(val cuando: Long, val p: Publicado?)
    private val mirados = ConcurrentHashMap<String, Mirado>()

    /** La carpeta a la que se traen los volúmenes .dat cuando la persona los elige. */
    val datos = File(carpeta, "datos")
    fun volumenes(): Volumenes? = (listOf(datos) + dondeDatos()).firstNotNullOfOrNull { Volumenes.en(it, sistema) }

    fun todos(): List<Proyecto> = Catalogo.todos + (if (sistema == "android") Catalogo.piezas else emptyList()) + propios().map(::propio)
    fun de(id: String): Proyecto = todos().find { it.id == id } ?: throw ErrorHerramienta("No existe el proyecto «$id». Míralos con proyectos_lista.")
    private fun propio(f: JSONObject) = Proyecto(f.texto("id"), f.texto("nombre"), f.texto("repo"), f.texto("nota").ifEmpty { "Proyecto propio" }, "")

    private fun sitio(p: Proyecto) = File(carpeta, p.id.filter { it.isLetterOrDigit() || it == '_' }.ifEmpty { "x" })
    private fun apunte(p: Proyecto) = File(sitio(p), "descarga.json").takeIf { it.isFile }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }

    /** El archivo descargado, si sigue ahí. */
    fun archivo(p: Proyecto): File? = apunte(p)?.let { File(sitio(p), File(it.texto("archivo")).name) }?.takeIf { it.isFile }
    fun descargada(p: Proyecto): String? = if (archivo(p) != null) apunte(p)?.texto("version") else null

    /** Lo último publicado para este sistema, o null si no hay nada. Se recuerda media hora: GitHub limita las consultas. */
    fun publicado(p: Proyecto, fresco: Boolean = false): Publicado? {
        if (p.soloFuente) return null
        // Lo que viene con el instalador va primero: no gasta datos ni depende de la conexión.
        if (!fresco) volumenes()?.de(p.id)?.let { return it }
        mirados[p.id]?.takeIf { !fresco && System.currentTimeMillis() - it.cuando < 1_800_000 }?.let { return it.p }
        val vs = JSONArray(red.leer("https://api.github.com/repos/${p.repo}/releases?per_page=10", clave()))
        // No siempre la última versión trae el archivo de todos los sistemas: se toma la más nueva que lo tenga.
        val r = vs.objetos().filter { !it.optBoolean("draft") }.firstNotNullOfOrNull { v ->
            val as_ = v.optJSONArray("assets")?.objetos().orEmpty()
            elegir(as_.map { it.texto("name") }, sistema, p.patron(sistema))?.let { n ->
                val a = as_.first { it.texto("name") == n }
                Publicado(v.texto("tag_name"), n, a.optLong("size"), a.texto("url"), a.texto("digest").removePrefix("sha256:").takeIf { it.length == 64 }, v.texto("published_at"))
            }
        }
        mirados[p.id] = Mirado(System.currentTimeMillis(), r)
        return r
    }

    /** Descarga lo publicado si no está ya. La huella tiene que coincidir con la que da GitHub. */
    fun descargar(p: Proyecto, avance: (Long, Long) -> Unit = { _, _ -> }): File {
        val v = publicado(p) ?: throw ErrorHerramienta(if (p.soloFuente) "${p.nombre} no tiene instalador: solo está su código en ${p.pagina}." else "${p.nombre} no tiene versión para ${nombreSistema()}.")
        archivo(p)?.takeIf { apunte(p)?.texto("version") == v.version && it.name == v.archivo }?.let { return it }
        val d = sitio(p).apply { mkdirs() }
        if (d.usableSpace < v.bytes + (64 shl 20)) throw ErrorHerramienta("No hay sitio: ${p.nombre} ocupa ${v.json().get("megas")} MB.")
        d.listFiles().orEmpty().forEach { it.deleteRecursively() } // una sola versión de cada uno
        val parte = File(d, "descarga.parte")
        try {
            if (v.sinConexion) (volumenes() ?: throw ErrorHerramienta("Ya no se encuentran los volúmenes de datos.")).sacar(p.id, parte) { avance(it, v.bytes) }
            else red.bajar(v.url, clave(), parte) { avance(it, v.bytes) }
            if (v.bytes > 0 && parte.length() != v.bytes) throw ErrorHerramienta("La descarga de ${p.nombre} se ha cortado. Vuelve a intentarlo.")
            if (v.sha256 != null && !huella(parte).equals(v.sha256, true)) throw ErrorHerramienta("El archivo de ${p.nombre} no coincide con su huella. No se ha guardado.")
        } catch (e: Exception) { parte.delete(); throw e }
        val f = File(d, File(v.archivo).name)
        if (!parte.renameTo(f)) { parte.delete(); throw ErrorHerramienta("No se ha podido guardar el archivo.") }
        File(d, "descarga.json").writeText(JSONObject().put("version", v.version).put("archivo", f.name).put("sha256", v.sha256 ?: "").toString())
        return f
    }

    fun quitar(p: Proyecto): Boolean = sitio(p).let { it.isDirectory && it.deleteRecursively() }

    /**
     * Lo que se abre: el propio archivo si es un instalador o un programa, o la carpeta donde se ha
     * desempaquetado si venía en un zip o un tar.gz.
     */
    fun listo(p: Proyecto): File {
        val f = archivo(p) ?: throw ErrorHerramienta("${p.nombre} no está descargado. Descárgalo antes.")
        val n = f.name.lowercase()
        if (!n.endsWith(".zip") && !n.endsWith(".tar.gz")) return f
        val d = File(sitio(p), "programa")
        if (File(d, ".completo").exists()) return d
        d.deleteRecursively(); d.mkdirs()
        if (n.endsWith(".zip")) descomprimir(f, d) else {
            val pr = try { ProcessBuilder("tar", "-xzf", f.path, "-C", d.path).redirectErrorStream(true).start() } catch (_: java.io.IOException) { throw ErrorHerramienta("Falta el programa tar para desempaquetarlo.") }
            pr.inputStream.readBytes()
            if (pr.waitFor() != 0) { d.deleteRecursively(); throw ErrorHerramienta("No se ha podido desempaquetar ${f.name}.") }
        }
        File(d, ".completo").writeText("")
        return d
    }

    /** El programa que hay que arrancar dentro de una carpeta desempaquetada, o la propia carpeta si no se distingue. */
    fun ejecutable(d: File): File {
        if (!d.isDirectory) return d
        val win = sistema.startsWith("windows")
        val c = d.walkTopDown().maxDepth(3).filter { f ->
            val n = f.name.lowercase()
            f.isFile && if (win) n.endsWith(".exe") && Regex("unins|setup|crash|helper|vc_redist|update").find(n) == null
            else f.canExecute() && (n == "apprun" || '.' !in n || n.endsWith(".appimage") || n.endsWith(".run") || n.endsWith(".sh")) && f.length() > 1024
        }.toList()
        return c.minWithOrNull(compareBy<File>({ it.relativeTo(d).path.count { x -> x == File.separatorChar } }, { if (it.name.equals("AppRun", true)) 0 else 1 }, { -it.length() })) ?: d
    }

    fun ficha(p: Proyecto): JSONObject = JSONObject().put("id", p.id).put("nombre", p.nombre).put("resumen", p.resumen).put("lenguaje", p.lenguaje).put("pagina", p.pagina)
        .put("solo_codigo", p.soloFuente).put("privado", p.privado).put("descargada", descargada(p) ?: "")

    fun nombreSistema(): String = when (sistema.substringBefore('-')) { "android" -> "Android"; "windows" -> "Windows"; "linux" -> "Linux"; else -> sistema } + if (sistema.endsWith("arm64") && sistema != "android") " ARM64" else ""

    companion object {
        /** El sistema de este equipo, a partir del nombre de la [Plataforma] y de la arquitectura. */
        fun sistema(plataforma: String, arquitectura: String = System.getProperty("os.arch").orEmpty()): String = when (plataforma) {
            "Android" -> "android"
            else -> plataforma.lowercase() + if (arquitectura.lowercase() in setOf("aarch64", "arm64")) "-arm64" else "-x64"
        }

        private val ARM = Regex("arm64|aarch64", RegexOption.IGNORE_CASE)
        private val OTROS = mapOf("windows" to Regex("linux|android|mac|darwin|\\.deb$|\\.run$|\\.appimage$|\\.apk$", RegexOption.IGNORE_CASE), "linux" to Regex("win|android|mac|darwin|\\.exe$|\\.msi$|\\.apk$", RegexOption.IGNORE_CASE))

        /**
         * El archivo de una versión que le toca a un sistema, o null. Con [patron] es el primero que lo cumple;
         * sin él se puntúa por extensión, y se descarta lo que es de otro sistema o de otra arquitectura.
         */
        fun elegir(nombres: List<String>, sistema: String, patron: String? = null): String? {
            if (patron != null) return Regex(patron, RegexOption.IGNORE_CASE).let { r -> nombres.firstOrNull { r.containsMatchIn(it) } }
            val so = sistema.substringBefore('-'); val arm = sistema.endsWith("arm64")
            fun puntos(n: String): Int? {
                val m = n.lowercase()
                if (so == "android") return if (!m.endsWith(".apk")) null else 10 - (if ("debug" in m) 3 else 0) - (if (Regex("x86|armeabi|v7a").containsMatchIn(m)) 6 else 0) + (if (ARM.containsMatchIn(m)) 1 else 0)
                if (OTROS[so]?.containsMatchIn(m) != false) return null
                if (arm != ARM.containsMatchIn(m)) return null
                val base = if (so == "windows") when { m.endsWith(".msi") -> 9; m.endsWith(".exe") -> if ("setup" in m || "install" in m) 8 else 7; m.endsWith(".zip") && "win" in m -> 5; else -> return null }
                else when { m.endsWith(".appimage") -> 9; m.endsWith(".run") -> 8; m.endsWith(".deb") -> 6; m.endsWith(".tar.gz") && "linux" in m -> 5; else -> return null }
                return base - if ("fuente" in m || "source" in m || "src" in m) 20 else 0
            }
            return nombres.mapNotNull { n -> puntos(n)?.takeIf { it > 0 }?.let { n to it } }.maxByOrNull { it.second }?.first
        }

        fun huella(f: File): String = MessageDigest.getInstance("SHA-256").let { m ->
            f.inputStream().use { e -> val b = ByteArray(1 shl 16); while (true) { val n = e.read(b); if (n < 0) break; m.update(b, 0, n) } }
            m.digest().joinToString("") { "%02x".format(it) }
        }

        /** Saca un zip sin dejar que ninguna entrada escriba fuera de la carpeta. */
        fun descomprimir(zip: File, destino: File) {
            val raiz = destino.canonicalFile
            ZipInputStream(zip.inputStream().buffered()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    val f = File(raiz, e.name).canonicalFile
                    if (!f.path.startsWith(raiz.path + File.separator)) throw ErrorHerramienta("El archivo ${zip.name} no es de fiar: intenta escribir fuera de su carpeta.")
                    if (e.isDirectory) f.mkdirs() else { f.parentFile.mkdirs(); f.outputStream().use { z.copyTo(it) } }
                }
            }
        }
    }
}

/** GitHub de verdad. Solo habla con sus servidores, y la clave no sale de api.github.com. */
object RedGitHub : Red {
    private fun deGitHub(h: String) = h == "api.github.com" || h == "github.com" || h.endsWith(".githubusercontent.com")

    private fun abrir(url: String, clave: String?, tipo: String): HttpURLConnection {
        var u = try { URI(url).toURL() } catch (_: Exception) { throw ErrorHerramienta("La dirección no es válida.") }
        repeat(6) {
            if (u.protocol != "https" || !deGitHub(u.host)) throw ErrorHerramienta("Solo se descarga de GitHub.")
            val c = u.openConnection() as HttpURLConnection
            c.instanceFollowRedirects = false; c.connectTimeout = 15_000; c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", "Suite"); c.setRequestProperty("Accept", tipo); c.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            if (!clave.isNullOrBlank() && u.host == "api.github.com") c.setRequestProperty("Authorization", "Bearer ${clave.trim()}")
            val k = try { c.responseCode } catch (e: java.io.IOException) { throw ErrorHerramienta("No se llega a GitHub. Mira la conexión.") }
            when {
                k in 300..399 -> { u = u.toURI().resolve(c.getHeaderField("Location") ?: throw ErrorHerramienta("GitHub no dice adónde ir.")).toURL(); c.disconnect(); return@repeat }
                k == 401 -> { c.disconnect(); throw ErrorHerramienta("GitHub no acepta la clave. Revísala en Proyectos.") }
                k == 403 || k == 429 -> { c.disconnect(); throw ErrorHerramienta("GitHub pide esperar un rato antes de volver a consultar. Con una clave de GitHub el límite es mucho mayor.") }
                k == 404 -> { c.disconnect(); throw ErrorHerramienta("GitHub no lo encuentra. Si el repositorio es privado, pon en Proyectos una clave de GitHub que pueda leerlo.") }
                k >= 400 -> { c.disconnect(); throw ErrorHerramienta("GitHub responde con un error $k.") }
            }
            return c
        }
        throw ErrorHerramienta("Demasiadas redirecciones.")
    }

    override fun leer(url: String, clave: String?): String = abrir(url, clave, "application/vnd.github+json").let { c -> try { c.inputStream.use { it.readBytes().decodeToString() } } finally { c.disconnect() } }

    override fun bajar(url: String, clave: String?, destino: File, avance: (Long) -> Unit) {
        val c = abrir(url, clave, "application/octet-stream")
        try {
            c.inputStream.use { e -> destino.outputStream().use { s ->
                val b = ByteArray(1 shl 16); var total = 0L
                while (true) { val n = e.read(b); if (n < 0) break; s.write(b, 0, n); total += n; avance(total) }
            } }
        } catch (e: java.io.IOException) { throw ErrorHerramienta("La descarga se ha cortado. Vuelve a intentarlo.") } finally { c.disconnect() }
    }
}

/**
 * Los datos sin conexión: los archivos de los proyectos puestos uno tras otro y partidos en volúmenes .dat de
 * como mucho 2 GB, que es lo que admite GitHub por archivo. El volumen 0 es el índice; los demás, los datos.
 *
 *     Suite-datos-windows-x64-0.dat   índice (JSON): qué proyectos hay, dónde empieza cada uno y sus huellas
 *     Suite-datos-windows-x64-1.dat   datos
 *     Suite-datos-windows-x64-2.dat   …
 */
class Volumenes private constructor(private val carpeta: File, private val indice: JSONObject) {
    private val partes = indice.getJSONArray("volumenes").objetos()
    private fun entrada(id: String) = indice.getJSONArray("proyectos").objetos().find { it.texto("id") == id }

    val proyectos: List<String> get() = indice.getJSONArray("proyectos").objetos().map { it.texto("id") }
    val bytes: Long get() = partes.sumOf { it.getLong("bytes") }

    /** Los volúmenes que el índice nombra y no están en la carpeta. */
    fun faltan(): List<String> = partes.map { it.texto("archivo") }.filter { !File(carpeta, it).isFile }

    fun de(id: String): Publicado? = entrada(id)?.let { Publicado(it.texto("version"), it.texto("archivo"), it.getLong("bytes"), DAT, it.texto("sha256"), it.texto("fecha")) }

    /** Copia a [destino] el archivo de un proyecto, que puede estar repartido entre varios volúmenes. */
    fun sacar(id: String, destino: File, avance: (Long) -> Unit = {}) {
        val e = entrada(id) ?: throw ErrorHerramienta("Los datos sin conexión no traen ese proyecto.")
        var desde = e.getLong("desde"); var quedan = e.getLong("bytes"); var hecho = 0L; var base = 0L
        val b = ByteArray(1 shl 16)
        destino.outputStream().use { s ->
            for (v in partes) {
                val tam = v.getLong("bytes")
                if (quedan > 0 && desde < base + tam) {
                    val f = File(carpeta, File(v.texto("archivo")).name)
                    if (!f.isFile || f.length() != tam) throw ErrorHerramienta("Falta el volumen ${f.name}, o está incompleto. Ponlo junto a los demás.")
                    java.io.RandomAccessFile(f, "r").use { r ->
                        r.seek(desde - base)
                        var aqui = minOf(quedan, base + tam - desde)
                        while (aqui > 0) {
                            val n = r.read(b, 0, minOf(aqui, b.size.toLong()).toInt()); if (n < 0) throw ErrorHerramienta("El volumen ${f.name} está dañado.")
                            s.write(b, 0, n); aqui -= n; quedan -= n; desde += n; hecho += n; avance(hecho)
                        }
                    }
                }
                base += tam
            }
        }
        if (quedan > 0) throw ErrorHerramienta("Los volúmenes de datos están incompletos.")
    }

    companion object {
        /** 2 GB justos: por debajo de los 2 GiB que admite GitHub. */
        const val TOPE = 2_000_000_000L
        fun nombre(sistema: String, n: Int) = "Suite-datos-$sistema-$n.dat"

        /** Los datos de este sistema que haya en una carpeta, o null. */
        fun en(carpeta: File, sistema: String): Volumenes? = File(carpeta, nombre(sistema, 0)).takeIf { it.isFile && it.length() < (8 shl 20) }?.let { f ->
            runCatching { JSONObject(f.readText()) }.getOrNull()?.takeIf { it.optInt("formato") == 1 && it.texto("sistema") == sistema }?.let { Volumenes(carpeta, it) }
        }
    }
}

/** Escribe los volúmenes. Los archivos se añaden de uno en uno, para no necesitar el doble de disco. */
class Empaquetador(private val destino: File, private val sistema: String, private val tope: Long = Volumenes.TOPE) {
    private val proyectos = JSONArray()
    private val volumenes = JSONArray()
    private var salida: java.io.OutputStream? = null
    private var suma = MessageDigest.getInstance("SHA-256")
    private var enEste = 0L
    private var total = 0L

    init { require(tope > 0); destino.mkdirs() }

    private fun cerrarVolumen() {
        val s = salida ?: return
        s.close(); salida = null
        volumenes.put(JSONObject().put("archivo", Volumenes.nombre(sistema, volumenes.length() + 1)).put("bytes", enEste).put("sha256", suma.digest().joinToString("") { "%02x".format(it) }))
        suma = MessageDigest.getInstance("SHA-256"); enEste = 0
    }

    fun anadir(id: String, version: String, fecha: String, f: File, nombre: String = f.name) {
        proyectos.put(JSONObject().put("id", id).put("version", version).put("fecha", fecha).put("archivo", nombre).put("bytes", f.length()).put("sha256", Proyectos.huella(f)).put("desde", total))
        val b = ByteArray(1 shl 16)
        f.inputStream().use { e ->
            while (true) {
                val n = e.read(b); if (n < 0) break
                var i = 0
                while (i < n) {
                    if (enEste == tope) cerrarVolumen()
                    val s = salida ?: File(destino, Volumenes.nombre(sistema, volumenes.length() + 1)).outputStream().buffered(1 shl 20).also { salida = it }
                    val k = minOf((n - i).toLong(), tope - enEste).toInt()
                    s.write(b, i, k); suma.update(b, i, k); i += k; enEste += k; total += k
                }
            }
        }
    }

    /** Cierra el último volumen y escribe el índice. Devuelve todos los archivos, con el índice delante. */
    fun cerrar(): List<File> {
        cerrarVolumen()
        val i = File(destino, Volumenes.nombre(sistema, 0))
        i.writeText(JSONObject().put("formato", 1).put("sistema", sistema).put("bytes", total).put("volumenes", volumenes).put("proyectos", proyectos).toString(1))
        return listOf(i) + volumenes.objetos().map { File(destino, it.texto("archivo")) }
    }

    companion object {
        /**
         * Lo usa GitHub Actions al publicar: baja lo último de cada proyecto del catálogo para un sistema y lo
         * deja en volúmenes. Argumentos: sistema y carpeta de destino. La clave va en GITHUB_TOKEN.
         */
        @JvmStatic fun main(a: Array<String>) {
            val sistema = a[0]; val destino = File(a[1]); val tmp = File(destino, "tmp")
            // Un tercer argumento deja solo algunos proyectos, separados por comas: para probar sin bajarlo todo.
            val solo = a.getOrNull(2)?.split(',')?.filter(String::isNotBlank)?.toSet()
            val ps = Proyectos(tmp, sistema, { emptyList() }, { System.getenv("GITHUB_TOKEN")?.takeIf(String::isNotBlank) })
            val e = Empaquetador(destino, sistema)
            // Lo privado no se empaqueta: los volumenes se publican a la vista de todos.
            for (p in Catalogo.publicos.filter { solo == null || it.id in solo }) {
                val v = try { ps.publicado(p) } catch (x: ErrorHerramienta) { println("!! ${p.nombre}: ${x.message}"); null }
                if (v == null) { println("-- ${p.nombre}: nada para $sistema"); continue }
                // Un tropiezo de la red no debe dejar fuera un proyecto: se intenta tres veces.
                val f = (1..3).firstNotNullOfOrNull { n -> try { ps.descargar(p) } catch (x: ErrorHerramienta) { println("!! ${p.nombre}, intento $n: ${x.message}"); null } } ?: error("No se ha podido bajar ${p.nombre}")
                e.anadir(p.id, v.version, v.fecha, f)
                println("++ ${p.nombre} ${v.version}: ${f.name}, ${f.length() / 1_000_000} MB")
                ps.quitar(p)
            }
            tmp.deleteRecursively()
            val fs = e.cerrar(); fs.forEach { println("${it.name}  ${it.length()}") }
            // Lo escrito tiene que poder leerse: se saca el ultimo proyecto y se compara su huella.
            val v = Volumenes.en(destino, sistema) ?: error("El índice no se puede leer")
            check(v.faltan().isEmpty() && fs.drop(1).all { it.length() <= Volumenes.TOPE })
            v.proyectos.lastOrNull()?.let { id -> val f = File(destino, "prueba.tmp"); v.sacar(id, f); check(Proyectos.huella(f).equals(v.de(id)!!.sha256, true)) { "La huella de $id no coincide" }; f.delete() }
        }
    }
}
