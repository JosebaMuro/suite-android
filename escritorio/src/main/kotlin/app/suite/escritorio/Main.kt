package app.suite.escritorio

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.suite.core.Archivos
import app.suite.core.Autochequeo
import app.suite.core.Comprobacion
import app.suite.core.Imagen
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Suite
import app.suite.ui.App
import app.suite.ui.Vista
import java.awt.FileDialog
import java.awt.Frame
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.io.File
import java.io.RandomAccessFile
import java.time.LocalDateTime
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

fun recurso(r: String): ByteArray? = Thread.currentThread().contextClassLoader.getResourceAsStream(r)?.use { it.readBytes() }
val VERSION: String = recurso("version.txt")?.decodeToString()?.trim() ?: "?"

class VistaPc(override val suite: Suite) : Vista {
    var ventana: Frame? = null

    override val autochequeo = Autochequeo(listOf(Comprobacion("archivos", "Archivos de la app") {
        val faltan = app.suite.core.Seccion.deOficina.filter { recurso("${it.id}/cuadros/idle0.webp") == null }
        if (faltan.isEmpty()) Resultado(Salud.BIEN, "${app.suite.core.Seccion.deOficina.size} secciones completas") else Resultado(Salud.AVISO, "Falta el avatar de ${faltan.joinToString { it.titulo }}")
    }) + suite.comprobaciones() + Comprobacion("equipo", "Equipo") {
        Resultado(if (suite.plataforma.medios == null) Salud.AVISO else Salud.BIEN, "${System.getProperty("os.name")}, ${Runtime.getRuntime().availableProcessors()} núcleos, " + if (suite.plataforma.medios == null) "sin ffmpeg: no se puede editar audio ni vídeo" else "con ffmpeg")
    })

    override fun recurso(ruta: String) = app.suite.escritorio.recurso(ruta)
    override fun decodificar(b: ByteArray): ImageBitmap? = runCatching { org.jetbrains.skia.Image.makeFromEncoded(b).toComposeImageBitmap() }.getOrNull()
    override fun dibujar(i: Imagen): ImageBitmap = java.awt.image.BufferedImage(i.ancho, i.alto, java.awt.image.BufferedImage.TYPE_INT_ARGB).apply { setRGB(0, 0, i.ancho, i.alto, i.px, 0, i.ancho) }.toComposeImageBitmap()

    override fun importar(carpeta: File, alTerminar: (List<File>) -> Unit) {
        val d = FileDialog(ventana, "Elegir archivos", FileDialog.LOAD).apply { isMultipleMode = true; isVisible = true }
        if (d.files.isNotEmpty()) alTerminar(d.files.map { f -> Archivos.libre(carpeta, f.name).also { f.copyTo(it) } })
    }
    override fun exportar(f: File) {
        val d = FileDialog(ventana, "Guardar", FileDialog.SAVE).apply { file = f.name; isVisible = true }
        if (d.file != null) File(d.directory, d.file).let { x -> if (x.canonicalPath != f.canonicalPath) f.copyTo(x, overwrite = true) }
    }
    override fun copiar(texto: String) = Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(texto), null)
    override fun servidor(activo: Boolean) { if (activo) suite.arrancarServidor() else suite.pararServidor() }

    fun avisar(titulo: String, texto: String) {
        runCatching {
            if (!WINDOWS) ProcessBuilder("notify-send", "-a", "Suite", titulo, texto).start()
            else java.awt.SystemTray.getSystemTray().let { t ->
                val i = t.trayIcons.firstOrNull() ?: java.awt.TrayIcon(Toolkit.getDefaultToolkit().createImage(recurso("icono.png")), "Suite").apply { isImageAutoSize = true }.also(t::add)
                i.displayMessage(titulo, texto, java.awt.TrayIcon.MessageType.NONE)
            }
        }
    }

    /** Avisos de la agenda y rutinas, cada medio minuto. */
    fun vigilar() {
        var desde = LocalDateTime.now()
        Executors.newSingleThreadScheduledExecutor { Thread(it, "agenda").apply { isDaemon = true } }.scheduleWithFixedDelay({
            runCatching {
                val ahora = LocalDateTime.now()
                suite.secretaria.avisos(desde).filter { it.momento < ahora }.forEach { avisar(it.titulo, it.texto) }
                desde = ahora
                suite.secretaria.rutinasPendientes(ahora).forEach { r -> suite.secretaria.hacer(r, ahora).let { avisar(it.getString("rutina"), it.getString("texto").take(200)) } }
            }
        }, 5, 30, TimeUnit.SECONDS)
    }
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "--capturas") { capturas(File(args[1])); exitProcess(0) }
    if (args.firstOrNull() == "--version") { println(VERSION); exitProcess(0) }
    val carpeta = File(System.getenv("SUITE_CARPETA") ?: File(System.getProperty("user.home"), "Suite").path).apply { mkdirs() }
    // Dos Suites a la vez sobre los mismos datos los estropearían.
    val candado = RandomAccessFile(File(carpeta, "abierta.lock"), "rw").channel.tryLock()
    if (candado == null) { javax.swing.JOptionPane.showMessageDialog(null, "La Suite ya está abierta."); exitProcess(1) }
    val suite = Suite(carpeta, VERSION, PlataformaPc(carpeta))
    if (args.firstOrNull() == "--chequeo") { val v = VistaPc(suite); val r = v.autochequeo.ejecutar(); println(v.autochequeo.texto()); exitProcess(if (r.values.any { it.salud == Salud.FALLO }) 1 else 0) }
    if (suite.general.optBoolean("servidor")) runCatching { suite.arrancarServidor() }
    val vista = VistaPc(suite).apply { vigilar() }
    application(exitProcessOnExit = true) {
        Window({ suite.pararServidor(); exitApplication() }, rememberWindowState(size = DpSize(1180.dp, 800.dp)), title = "Suite", icon = recurso("icono.png")?.let(vista::decodificar)?.let(::BitmapPainter)) {
            vista.ventana = window
            window.minimumSize = java.awt.Dimension(420, 560)
            App(vista)
        }
    }
}
