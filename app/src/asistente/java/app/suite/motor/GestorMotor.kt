package app.suite.motor

import android.app.DownloadManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.AtomicFile
import app.suite.core.Acelerador
import app.suite.core.Autoajuste
import app.suite.core.EstadoMotor
import app.suite.core.ModeloLocal
import app.suite.core.Modelos
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** El modelo de IA que funciona dentro del móvil. Sus métodos bloquean: llámalos fuera del hilo principal. */
class GestorMotor(private val contexto: Context) {
    val movil = Movil(contexto)
    private val prefs = contexto.getSharedPreferences("motor", Context.MODE_PRIVATE)
    private val descargas = contexto.getSystemService(DownloadManager::class.java)
    private val archivoEstado = File(contexto.filesDir, "motor.json")
    private var actual: MotorLiteRt? = null

    @Volatile private var estado = EstadoMotor()
    @Volatile var motivos: List<String> = emptyList()
        private set
    @Volatile private var revisado = false

    private val carpeta: File
        get() = (contexto.getExternalFilesDir("modelos") ?: throw IOException("El almacenamiento no está disponible")).apply { mkdirs() }

    // ---- Estado entre arranques

    /** Aplica el autoajuste una vez por proceso. Falla si el archivo está dañado. */
    @Synchronized
    fun revisarArranque(): List<String> {
        if (revisado) return motivos
        val previo = if (archivoEstado.exists()) EstadoMotor.de(AtomicFile(archivoEstado).readFully().decodeToString()) else EstadoMotor()
        val r = Autoajuste.alArrancar(previo, movil.version, movil.ultimoCierre())
        motivos = r.motivos
        guardar(r.estado)
        revisado = true
        return motivos
    }

    fun olvidarEstado() {
        archivoEstado.delete()
    }

    private fun guardar(e: EstadoMotor) {
        estado = e
        val f = AtomicFile(archivoEstado)
        val s = f.startWrite()
        try {
            s.write(e.json().toString().toByteArray())
            f.finishWrite(s)
        } catch (x: IOException) {
            f.failWrite(s)
            throw x
        }
    }

    /** Deja escrito en disco lo que se está haciendo, por si el proceso muere en medio. */
    private fun <T> vigilado(que: String, hacer: () -> T): T {
        guardar(estado.copy(enCurso = que))
        try {
            return hacer()
        } finally {
            guardar(estado.copy(enCurso = null))
        }
    }

    // ---- Modelos

    /** El archivo del modelo en uso, o null si todavía no hay ninguno. */
    val modelo: File?
        get() = prefs.getString("archivo", null)?.let { File(carpeta, it) }?.takeIf { it.exists() && !descargando }

    fun nombre(f: File): String = Modelos.catalogo.find { it.archivo == f.name }?.nombre ?: f.name.removeSuffix(".litertlm")

    /** La conexión de ahora se paga por lo que se gasta: datos móviles o una wifi compartida desde otro móvil. */
    val dePago: Boolean get() = contexto.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    /**
     * Descarga con el gestor del sistema: sigue con la app cerrada y se reanuda. Con [conDatos] usa la conexión
     * que haya, también los datos móviles; sin él espera a una wifi sin límite.
     */
    fun descargar(m: ModeloLocal, conDatos: Boolean) {
        check(carpeta.usableSpace > m.bytes + MARGEN) { "Faltan ${((m.bytes + MARGEN - carpeta.usableSpace) / 1e9).let { "%.1f".format(it) }} GB libres" }
        val (bytes, sha) = publicado(m.url)
        quitar()
        val id = descargas.enqueue(
            DownloadManager.Request(Uri.parse(m.url))
                .setTitle(m.nombre)
                .setDescription("Modelo de IA local")
                .setAllowedOverMetered(conDatos)
                .setAllowedOverRoaming(conDatos)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalFilesDir(contexto, "modelos", m.archivo)
        )
        prefs.edit().putString("archivo", m.archivo).putLong("descarga", id).putLong("bytes", bytes).putString("sha", sha).putBoolean("datos", conDatos).apply()
    }

    /** El tamaño y la huella que declara Hugging Face para el archivo, antes de redirigir a la descarga. */
    private fun publicado(url: String): Pair<Long, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.requestMethod = "HEAD"
        c.instanceFollowRedirects = false
        c.connectTimeout = 15_000
        c.readTimeout = 15_000
        try {
            val bytes = c.getHeaderField("X-Linked-Size")?.toLongOrNull()
            val sha = c.getHeaderField("X-Linked-Etag")?.trim('"')
            if (bytes == null || sha == null || !Regex("[0-9a-f]{64}").matches(sha)) throw IOException("No se ha podido consultar el modelo (${c.responseCode})")
            return bytes to sha
        } finally {
            c.disconnect()
        }
    }

    private fun <T> consulta(leer: (android.database.Cursor) -> T): T? {
        val id = prefs.getLong("descarga", -1)
        if (id < 0) return null
        return descargas.query(DownloadManager.Query().setFilterById(id))?.use { if (it.moveToFirst()) leer(it) else null }
    }

    private fun android.database.Cursor.numero(columna: String) = getLong(getColumnIndexOrThrow(columna))

    val descargando: Boolean
        get() = consulta { it.numero(DownloadManager.COLUMN_STATUS).toInt() in setOf(DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED) } ?: false

    /** El modelo del catálogo que se está descargando. */
    val enDescarga: ModeloLocal? get() = if (!descargando) null else prefs.getString("archivo", null)?.let { a -> Modelos.catalogo.find { it.archivo == a } }

    /** La descarga está detenida hasta que haya una wifi, porque se pidió sin datos móviles. */
    val esperandoWifi: Boolean
        get() = !prefs.getBoolean("datos", false) && consulta {
            it.numero(DownloadManager.COLUMN_STATUS).toInt() == DownloadManager.STATUS_PAUSED && it.numero(DownloadManager.COLUMN_REASON).toInt() == DownloadManager.PAUSED_QUEUED_FOR_WIFI
        } == true

    /** De 0 a 1 mientras se descarga; null si no hay descarga en marcha. */
    val progreso: Float?
        get() = if (!descargando) null else consulta {
            it.numero(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR).toFloat() / prefs.getLong("bytes", 1).coerceAtLeast(1)
        }

    /** Copia un .litertlm que ya está en el móvil. */
    fun importar(nombre: String, entrada: InputStream) {
        val limpio = nombre.replace(Regex("[^A-Za-z0-9._-]"), "_")
        require(limpio.endsWith(".litertlm")) { "El archivo tiene que ser .litertlm" }
        val parcial = File(carpeta, "importando.tmp")
        try {
            entrada.use { e -> parcial.outputStream().use { e.copyTo(it, 1 shl 20) } }
            quitar()
            if (!parcial.renameTo(File(carpeta, limpio))) throw IOException("No se ha podido guardar el modelo")
        } finally {
            parcial.delete()
        }
        // Sin huella publicada: solo se vigila que no cambie de tamaño.
        prefs.edit().putString("archivo", limpio).putLong("bytes", File(carpeta, limpio).length()).apply()
    }

    @Synchronized
    fun quitar() {
        liberar()
        prefs.getLong("descarga", -1).takeIf { it >= 0 }?.let { descargas.remove(it) }
        prefs.getString("archivo", null)?.let { File(carpeta, it).delete() }
        prefs.edit().clear().apply()
    }

    /** Rápido en cada arranque (tamaño); la huella completa se calcula una sola vez tras descargar. */
    @Synchronized
    fun comprobarModelo() {
        val f = modelo ?: return
        if (f.length() != prefs.getLong("bytes", -1)) throw IOException("El modelo está incompleto o dañado")
        val sha = prefs.getString("sha", null) ?: return
        if (prefs.getBoolean("verificado", false)) return
        if (Modelos.sha256(f) != sha) throw IOException("El modelo descargado no coincide con el original")
        prefs.edit().putBoolean("verificado", true).apply()
    }

    // ---- Uso

    class Respuesta(val texto: String, val acelerador: Acelerador, val segundos: Double)

    @Synchronized
    fun responder(instrucciones: String, texto: String): Respuesta {
        revisarArranque()
        val f = modelo ?: throw IOException("Primero descarga un modelo")
        comprobarModelo()
        val m = cargar(f)
        val inicio = System.nanoTime()
        val r = vigilado(EstadoMotor.GENERANDO) { m.responder(instrucciones, texto) }
        val s = (System.nanoTime() - inicio) / 1e9
        // Unos 4 caracteres por token: basta para comparar aceleradores entre sí.
        if (r.length >= 60) guardar(estado.conMedida(f.name, m.acelerador, r.length / 4 / s))
        return Respuesta(r, m.acelerador, s)
    }

    private fun cargar(f: File): MotorLiteRt {
        actual?.takeIf { it.archivo == f.name }?.let { return it }
        liberar()
        val fallos = mutableListOf<String>()
        for (a in estado.utilizables(f.name, movil.chip)) {
            try {
                return vigilado(EstadoMotor.clave(f.name, a)) { MotorLiteRt.cargar(contexto, f, a, estado.contexto) }.also { actual = it }
            } catch (e: Exception) {
                fallos += "${a.etiqueta}: ${e.message ?: e.javaClass.simpleName}"
                if (a != Acelerador.CPU) guardar(estado.copy(rotos = estado.rotos + EstadoMotor.clave(f.name, a)))
            }
        }
        throw IOException("No se ha podido cargar el modelo. " + fallos.joinToString(". "))
    }

    /** Prueba cada acelerador con la misma pregunta y anota su velocidad; después se usa el más rápido. */
    @Synchronized
    fun medir(aviso: (String) -> Unit): String {
        revisarArranque()
        val f = modelo ?: throw IOException("Primero descarga un modelo")
        comprobarModelo()
        val lineas = mutableListOf<String>()
        for (a in Modelos.orden(f.name, movil.chip)) {
            aviso("Midiendo la ${a.etiqueta}…")
            liberar()
            val clave = EstadoMotor.clave(f.name, a)
            try {
                val m = vigilado(clave) { MotorLiteRt.cargar(contexto, f, a, estado.contexto) }.also { actual = it }
                guardar(estado.copy(rotos = estado.rotos - clave, velocidades = estado.velocidades - clave))
                repeat(EstadoMotor.MUESTRAS) {
                    val inicio = System.nanoTime()
                    val r = vigilado(EstadoMotor.GENERANDO) { m.responder("Responde en español.", "Explica en tres frases qué es una factura.") }
                    guardar(estado.conMedida(f.name, a, r.length / 4 / ((System.nanoTime() - inicio) / 1e9)))
                }
                lineas += "${a.etiqueta}: unos ${"%.0f".format(EstadoMotor.mediana(estado.medidas(f.name, a)))} tokens/s"
            } catch (e: Exception) {
                if (a != Acelerador.CPU) guardar(estado.copy(rotos = estado.rotos + clave))
                lineas += "${a.etiqueta}: no funciona"
            }
        }
        liberar()
        return lineas.joinToString("\n")
    }

    @Synchronized
    fun liberar() {
        actual?.close()
        actual = null
    }

    private companion object { const val MARGEN = 1_000_000_000L }
}
