package app.suite.escritorio

import app.suite.core.Copias
import app.suite.core.ErrorHerramienta
import app.suite.core.Imagen
import app.suite.core.Imagenes
import app.suite.core.Medios
import app.suite.core.Plataforma
import app.suite.core.Programas
import app.suite.core.Secretos
import java.awt.Desktop
import java.awt.image.BufferedImage
import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.concurrent.TimeUnit
import javax.crypto.spec.SecretKeySpec
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo
import org.json.JSONObject

val WINDOWS = System.getProperty("os.name").startsWith("Windows")

class PlataformaPc(carpeta: File) : Plataforma {
    override val nombre = if (WINDOWS) "Windows" else "Linux"
    override val secretos = SecretosPc(File(carpeta, "datos"))
    override val imagenes = ImagenesPc
    override val medios: Medios? = Ffmpeg.buscar()
    override val programas: Programas = ProgramasPc(::abrir)

    // Donde suele quedar lo que se baja con el navegador, y la carpeta desde la que se ha abierto la suite.
    override fun carpetasDatos(): List<File> = System.getProperty("user.home").let { h -> listOf("Downloads", "Descargas", "Desktop", "Escritorio").map { File(h, it) } } + File("").absoluteFile

    override fun abrir(f: File) = lanzar { if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) Desktop.getDesktop().open(f) else ProcessBuilder("xdg-open", f.path).start() }
    override fun abrirWeb(url: String) {
        if (!Regex("(https?|tel|mailto):\\S+").matches(url)) throw ErrorHerramienta("No se puede abrir esa dirección.")
        lanzar { if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) Desktop.getDesktop().browse(URI(url)) else ProcessBuilder("xdg-open", url).start() }
    }
    private fun lanzar(f: () -> Unit) = try { f() } catch (e: Exception) { throw ErrorHerramienta("No hay ningún programa para abrirlo.") }
}

/** Los programas que se abren desde el panel de Proyectos: se recuerdan para poder decir si siguen en marcha y cerrarlos. */
class ProgramasPc(private val abrir: (File) -> Unit) : Programas {
    private val vivos = java.util.concurrent.ConcurrentHashMap<String, Process>()

    override fun enMarcha(id: String): Boolean = vivos[id]?.isAlive == true
    override fun parar(id: String) { vivos.remove(id)?.let { p -> p.descendants().forEach { it.destroy() }; p.destroy(); if (!p.waitFor(5, TimeUnit.SECONDS)) p.destroyForcibly() } }

    override fun arrancar(id: String, f: File) {
        if (enMarcha(id)) throw ErrorHerramienta("Ya está en marcha.")
        val n = f.name.lowercase()
        val programa = f.isFile && if (WINDOWS) n.endsWith(".exe") else n.endsWith(".appimage") || n.endsWith(".run") || n.endsWith(".sh") || '.' !in n || f.canExecute() && !n.endsWith(".deb")
        // Un instalador .msi o .deb, o una carpeta donde no se distingue el programa: se lo queda el sistema.
        if (!programa) return abrir(f)
        if (!WINDOWS) f.setExecutable(true)
        fun lanzar(vararg extra: Pair<String, String>) = ProcessBuilder(f.path).directory(f.parentFile).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).apply { extra.forEach { (k, v) -> environment()[k] = v } }.start()
        // Un instalador de Windows que pide permisos de administrador no se deja arrancar así: lo abre el sistema.
        var p = try { lanzar() } catch (_: java.io.IOException) { return abrir(f) }
        // Una AppImage necesita FUSE; donde no lo hay, se desempaqueta sola y arranca igual.
        if (n.endsWith(".appimage") && p.waitFor(1500, TimeUnit.MILLISECONDS) && p.exitValue() != 0) p = lanzar("APPIMAGE_EXTRACT_AND_RUN" to "1")
        if (p.waitFor(700, TimeUnit.MILLISECONDS) && p.exitValue() != 0) throw ErrorHerramienta("${f.name} se ha cerrado nada más arrancar (código ${p.exitValue()}).")
        vivos[id] = p
    }
}

/** Contraseñas cifradas con una clave que solo puede leer tu usuario del sistema. */
class SecretosPc(private val carpeta: File) : Secretos {
    private val clave by lazy {
        val f = File(carpeta.apply { mkdirs() }, "secretos.clave")
        if (!f.exists()) {
            if (WINDOWS) f.createNewFile() else Files.createFile(f.toPath(), PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
            f.writeBytes(ByteArray(32).also(SecureRandom()::nextBytes))
        }
        SecretKeySpec(f.readBytes(), "AES")
    }
    private val f = File(carpeta, "secretos.bin")
    private fun todo() = if (f.exists()) runCatching { JSONObject(Copias.abrir(f.readBytes(), clave).decodeToString()) }.getOrDefault(JSONObject()) else JSONObject()
    @Synchronized override fun leer(k: String): String? = todo().optString(k).ifEmpty { null }
    @Synchronized override fun guardar(k: String, v: String?) { val o = todo(); if (v == null) o.remove(k) else o.put(k, v); f.writeBytes(Copias.cerrar(o.toString().toByteArray(), clave)) }
}

object ImagenesPc : Imagenes {
    override fun leer(f: File): Imagen {
        val b = f.readBytes()
        val i = try { org.jetbrains.skia.Image.makeFromEncoded(b) } catch (_: Exception) { throw ErrorHerramienta("No se puede leer esa imagen.") }
        if (i.width.toLong() * i.height > 60_000_000) throw ErrorHerramienta("La imagen es demasiado grande.")
        val m = Bitmap().apply { allocN32Pixels(i.width, i.height); check(i.readPixels(this)) }
        val info = ImageInfo(i.width, i.height, org.jetbrains.skia.ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        val p = m.readPixels(info, i.width * 4, 0, 0) ?: throw ErrorHerramienta("No se puede leer esa imagen.")
        val r = IntArray(i.width * i.height)
        java.nio.ByteBuffer.wrap(p).order(java.nio.ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(r)
        return Imagen(i.width, i.height, r).enderezar(Imagen.orientacion(b))
    }

    override fun escribir(i: Imagen, f: File) {
        val png = f.extension.lowercase() != "jpg" && f.extension.lowercase() != "jpeg"
        val b = BufferedImage(i.ancho, i.alto, if (png) BufferedImage.TYPE_INT_ARGB else BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, i.ancho, i.alto, i.px, 0, i.ancho) }
        if (png) ImageIO.write(b, "png", f) else ImageIO.getImageWritersByFormatName("jpg").next().let { w ->
            ImageIO.createImageOutputStream(f).use { o -> w.output = o; w.write(null, IIOImage(b, null, null), w.defaultWriteParam.apply { compressionMode = ImageWriteParam.MODE_EXPLICIT; compressionQuality = .92f }) }; w.dispose()
        }
    }
}

/** Audio y vídeo con el ffmpeg que tenga instalado el equipo. */
class Ffmpeg(private val exe: String) : Medios {
    private fun usar(destino: File, vararg a: String) {
        val p = ProcessBuilder(listOf(exe, "-hide_banner", "-loglevel", "error", "-nostdin", "-y") + a + destino.path).redirectErrorStream(true).start()
        val t = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(1, TimeUnit.HOURS) || p.exitValue() != 0) { destino.delete(); throw ErrorHerramienta("No se ha podido editar. ${t.lines().lastOrNull { it.isNotBlank() }.orEmpty().take(200)}") }
    }
    private val video = arrayOf("-c:v", "libx264", "-preset", "veryfast", "-crf", "20", "-pix_fmt", "yuv420p", "-c:a", "aac", "-movflags", "+faststart")
    private fun salida(d: File) = if (d.extension == "m4a") arrayOf("-vn", "-c:a", "aac") else video

    override fun recortar(f: File, desde: Double, hasta: Double, destino: File) = usar(destino, "-ss", "$desde", "-to", "$hasta", "-i", f.path, *salida(destino))
    override fun extraerAudio(f: File, destino: File) = usar(destino, "-i", f.path, "-vn", "-c:a", "aac")
    override fun quitarAudio(f: File, destino: File) = usar(destino, "-i", f.path, "-an", "-c:v", "copy")
    override fun unir(fs: List<File>, destino: File) {
        val lista = File.createTempFile("unir", ".txt").apply { writeText(fs.joinToString("\n") { "file '${it.path.replace("'", "'\\''")}'" }) }
        try { usar(destino, "-f", "concat", "-safe", "0", "-i", lista.path, *salida(destino)) } finally { lista.delete() }
    }

    companion object {
        fun buscar(): Ffmpeg? = System.getenv("PATH").orEmpty().split(File.pathSeparator).map { File(it, if (WINDOWS) "ffmpeg.exe" else "ffmpeg") }.find { it.canExecute() }?.let { Ffmpeg(it.path) }
    }
}
