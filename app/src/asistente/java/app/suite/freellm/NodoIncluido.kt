package app.suite.freellm

import android.content.Context
import android.system.Os
import app.suite.core.ProcesoIA
import app.suite.core.Secretos
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URL
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream

/**
 * El FreeLLMAPI que va dentro de Agente: Node y el servidor, tal como los publica el proyecto Freellmapi-apk.
 * Node viaja como `libnode_exec.so`, porque Android solo deja ejecutar lo que está en la carpeta de bibliotecas,
 * y las suyas como `libtx_*.so`; aquí se enlazan con su nombre de verdad. Solo escucha en este móvil (127.0.0.1).
 */
class NodoIncluido(private val contexto: Context, private val secretos: Secretos) : ProcesoIA {
    private val dir = File(contexto.filesDir, "freellmapi")
    private val nativas = File(contexto.applicationInfo.nativeLibraryDir)
    private val node = File(nativas, NODE)
    private val servidor = File(dir, "servidor")
    private val indice = File(servidor, "server/dist/index.js")
    private val registro = File(dir, "registro.txt")
    private var proceso: Process? = null
    private var url = ""

    private fun leer(n: String) = contexto.assets.open("freellmapi/$n").use { it.readBytes().decodeToString() }
    private val sello by lazy { leer("server.version").trim() }
    override val version: String get() = runCatching { sello.lineSequence().first().trim() }.getOrDefault("?")

    val enMarcha: Boolean @Synchronized get() = proceso?.isAlive == true

    /** Protege en disco las claves de los proveedores. Si se pierde, hay que volver a ponerlas. */
    private fun cifrado(): String = secretos.leer("freellm_cifrado")
        ?: ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }.also { secretos.guardar("freellm_cifrado", it) }

    /** Los Node de esta aplicación que estén vivos. Se reconocen por la orden con la que se lanzaron. */
    private fun vivos(): List<Int> = File("/proc").listFiles().orEmpty().mapNotNull { p ->
        val pid = p.name.toIntOrNull() ?: return@mapNotNull null
        pid.takeIf { it != android.os.Process.myPid() && runCatching { File(p, "cmdline").readText() }.getOrDefault("").contains(indice.path) }
    }

    /** Extrae el servidor la primera vez y tras cada actualización, y enlaza las bibliotecas de Node. */
    private fun preparar(aviso: (String) -> Unit) {
        for (d in listOf("datos", "casa", "tmp")) File(dir, d).mkdirs()
        // La carpeta de bibliotecas cambia con cada actualización de la aplicación: se enlazan siempre.
        val libs = File(dir, "bibliotecas")
        libs.listFiles()?.forEach { it.delete() }
        libs.mkdirs()
        for (l in leer("nodelibs.txt").lines()) {
            val c = l.trim().split(Regex("\\s+"))
            if (l.startsWith("#") || c.size != 2) continue
            if ('/' in c[0] || '/' in c[1]) throw IOException("la lista de bibliotecas no es válida")
            Os.symlink(File(nativas, c[1]).path, File(libs, c[0]).path)
        }
        val marca = File(servidor, ".completo")
        if (marca.exists() && marca.readText() == sello) return
        aviso("Instalando FreeLLMAPI, solo la primera vez…")
        val tmp = File(dir, "servidor.tmp")
        tmp.deleteRecursively(); tmp.mkdirs()
        val raiz = tmp.canonicalPath + File.separator
        ZipInputStream(contexto.assets.open("freellmapi/server.zip").buffered(1 shl 16)).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                val f = File(tmp, e.name)
                if (!f.canonicalPath.startsWith(raiz)) throw IOException("archivo fuera de sitio: ${e.name}")
                if (e.isDirectory) f.mkdirs() else { f.parentFile?.mkdirs(); f.outputStream().use { z.copyTo(it, 1 shl 16) } }
            }
        }
        contexto.assets.open("freellmapi/cacert.pem").use { e -> File(dir, "cacert.pem").outputStream().use { e.copyTo(it) } }
        File(tmp, ".completo").writeText(sello)
        servidor.deleteRecursively()
        if (!tmp.renameTo(servidor)) throw IOException("no se ha podido instalar")
    }

    private fun contesta(): Boolean = try {
        (URL("$url/api/ping").openConnection() as HttpURLConnection).run { connectTimeout = 1_000; readTimeout = 2_000; try { responseCode == 200 } finally { disconnect() } }
    } catch (_: IOException) { false }

    @Synchronized
    override fun asegurar(aviso: (String) -> Unit): String {
        if (proceso?.isAlive == true) return url
        if (!node.exists()) throw IOException("esta versión de Agente no lo trae para este procesador")
        // Si la aplicación murió de golpe, su Node puede seguir vivo.
        vivos().takeIf { it.isNotEmpty() }?.let { ps -> ps.forEach(android.os.Process::killProcess); Thread.sleep(300) }
        preparar(aviso)
        aviso("Arrancando FreeLLMAPI…")
        // 3001 es su puerto de siempre; si lo tiene otra aplicación, cualquiera libre.
        val local = InetAddress.getByName("127.0.0.1")
        val puerto = runCatching { ServerSocket(3001, 1, local).use { it.localPort } }.getOrElse { ServerSocket(0, 1, local).use { it.localPort } }
        val b = ProcessBuilder(node.path, indice.path).directory(servidor).redirectErrorStream(true).redirectOutput(registro)
        b.environment().apply {
            put("LD_LIBRARY_PATH", File(dir, "bibliotecas").path)
            put("HOME", File(dir, "casa").path); put("TMPDIR", File(dir, "tmp").path); put("SSL_CERT_FILE", File(dir, "cacert.pem").path)
            put("NODE_ENV", "production"); put("NODE_OPTIONS", "--no-warnings=ExperimentalWarning")
            put("PORT", puerto.toString()); put("HOST", "127.0.0.1")
            put("FREEAPI_DB_PATH", File(dir, "datos/freeapi.db").path); put("FREEAPI_ENV_PATH", File(dir, "datos/.env").path)
            put("ENCRYPTION_KEY", cifrado())
            put("FREELLMAPI_INSTALL_METHOD", "android-apk"); put("FREEAPI_DB_DIR_HARDENING", "1"); put("FREEAPI_VERSION", version)
        }
        val p = b.start()
        proceso = p; url = "http://127.0.0.1:$puerto"
        val fin = System.nanoTime() + 120_000_000_000L
        while (System.nanoTime() < fin) {
            if (!p.isAlive) { proceso = null; throw IOException(runCatching { registro.readText() }.getOrDefault("").trim().takeLast(300).ifEmpty { "se ha cerrado al arrancar" }) }
            if (contesta()) return url
            Thread.sleep(200)
        }
        parar()
        throw IOException("tarda demasiado en arrancar")
    }

    @Synchronized
    override fun parar() {
        val p = proceso ?: return
        proceso = null
        vivos().forEach { android.os.Process.sendSignal(it, 15) } // con SIGTERM guarda su base de datos y sale
        if (!p.waitFor(6, TimeUnit.SECONDS)) { p.destroyForcibly(); p.waitFor(2, TimeUnit.SECONDS) }
    }

    companion object {
        private const val NODE = "libnode_exec.so"

        /** Solo está en el APK de los procesadores para los que se publica. */
        fun hay(c: Context) = File(c.applicationInfo.nativeLibraryDir, NODE).exists()
    }
}
