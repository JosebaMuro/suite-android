package app.suite

import android.content.BroadcastReceiver
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.RemoteException
import android.os.SystemClock
import app.suite.core.ErrorHerramienta
import app.suite.core.Seccion
import app.suite.core.SinContestar
import app.suite.core.Vecinos
import java.io.File
import java.io.InputStream
import org.json.JSONObject

private const val BASE = "app.suite."

/** Android no deja pasar más de 1 MB de una aplicación a otra; lo grande va en un archivo abierto. */
private const val CABE = 100_000

private fun meter(c: Context, t: String): Bundle = Bundle().apply {
    if (t.length < CABE) putString("t", t) else {
        val f = File.createTempFile("puente", null, c.cacheDir)
        f.writeText(t)
        putParcelable("f", ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY))
        f.delete() // sigue legible para quien lo tiene abierto, y no deja rastro
    }
}

private fun sacar(b: Bundle): String {
    b.classLoader = ParcelFileDescriptor::class.java.classLoader
    @Suppress("DEPRECATION")
    return b.getString("t") ?: b.getParcelable<ParcelFileDescriptor>("f")?.let { ParcelFileDescriptor.AutoCloseInputStream(it).use { e -> e.readBytes().decodeToString() } } ?: "{}"
}

/** La puerta por la que entran las demás aplicaciones del ecosistema. No deja pasar a nadie más. */
class ProveedorPuente : ContentProvider() {
    private val app get() = context!!.applicationContext as SuiteApp

    override fun onCreate() = true

    override fun call(orden: String, arg: String?, extras: Bundle?): Bundle {
        val quien = Binder.getCallingUid()
        if (quien != Process.myUid() && app.packageManager.checkSignatures(quien, Process.myUid()) != PackageManager.SIGNATURE_MATCH) throw SecurityException("Solo para aplicaciones con la misma firma")
        // Desde aquí trabaja con sus propios permisos, no con los de quien llama.
        val id = Binder.clearCallingIdentity()
        try {
            if (orden == "archivo") return try {
                Bundle().apply { putParcelable("f", ParcelFileDescriptor.open(app.suite.puente.archivo(arg.orEmpty()), ParcelFileDescriptor.MODE_READ_ONLY)) }
            } catch (e: ErrorHerramienta) { Bundle().apply { putString("error", e.message) } }
            return meter(app, app.suite.puente.atender(orden, JSONObject(sacar(extras ?: Bundle()))).toString())
        } finally { Binder.restoreCallingIdentity(id) }
    }

    // Solo se usa call(): nada de esto da acceso a datos.
    override fun query(u: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?) = null
    override fun getType(u: Uri): String? = null
    override fun insert(u: Uri, v: ContentValues?): Uri? = null
    override fun delete(u: Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}

/**
 * Recibe el aviso con el que otra aplicación del ecosistema pone en marcha esta. No hace nada más: basta con
 * que el proceso arranque para que el puente conteste.
 */
class Despertador : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) {} }

/** Lo mismo, para los móviles que no dejan arrancar aplicaciones en segundo plano: se abre sin enseñar nada y se cierra. */
class Despierta : android.app.Activity() { override fun onCreate(b: Bundle?) { super.onCreate(b); finish() } }

/** Las demás aplicaciones, vistas desde esta. */
class VecinosAndroid(private val app: SuiteApp) : Vecinos() {
    private fun paquete(s: Seccion) = BASE + s.id
    private fun direccion(s: Seccion): Uri = Uri.parse("content://${paquete(s)}.puente")
    private val hilo by lazy { Handler(HandlerThread("vecinos").apply { start() }.looper) }
    private val observadas = HashMap<Seccion, ContentObserver>()
    @Volatile private var hay: Set<Seccion>? = null

    private fun mirar(): Set<Seccion> = Seccion.entries.filter { it != app.pieza && app.packageManager.checkSignatures(app.packageName, paquete(it)) == PackageManager.SIGNATURE_MATCH }.toSet()
    override fun instaladas(): Set<Seccion> = hay ?: mirar().also { hay = it; observar(it) }
    override fun sello(a: Seccion) = app.packageManager.getPackageInfo(paquete(a), 0).lastUpdateTime.toString()

    /** Avisa a las vecinas de que aquí ha cambiado algo. */
    fun avisar() { runCatching { app.contentResolver.notifyChange(direccion(app.pieza), null) } }

    @Synchronized
    private fun observar(ss: Set<Seccion>) {
        if (observadas.isEmpty()) app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                val s = i.data?.schemeSpecificPart?.takeIf { it.startsWith(BASE) }?.let { Seccion.deId(it.removePrefix(BASE)) } ?: return
                hilo.post { val n = mirar(); hay = n; observar(n); alCambiar.forEach { it(s) } }
            }
        }, IntentFilter().apply { addAction(Intent.ACTION_PACKAGE_ADDED); addAction(Intent.ACTION_PACKAGE_REMOVED); addAction(Intent.ACTION_PACKAGE_REPLACED); addDataScheme("package") }, Context.RECEIVER_EXPORTED)
        (observadas.keys - ss).toList().forEach { s -> observadas.remove(s)?.let(app.contentResolver::unregisterContentObserver) }
        for (s in ss - observadas.keys) {
            val o = object : ContentObserver(hilo) { override fun onChange(propio: Boolean) { alCambiar.forEach { it(s) } } }
            if (runCatching { app.contentResolver.registerContentObserver(direccion(s), true, o) }.isSuccess) observadas[s] = o
        }
    }

    // «Unstable»: si la otra se cierra de golpe, aquí llega un error en vez de cerrarse también esta.
    private fun cliente(a: Seccion) = app.contentResolver.acquireUnstableContentProviderClient(direccion(a))

    /** Espera a que el puente de la otra conteste. En el hilo de la pantalla, casi nada: no se puede parar. */
    private fun contesta(a: Seccion, plazo: Long): Boolean {
        val fin = SystemClock.elapsedRealtime() + if (Looper.myLooper() == Looper.getMainLooper()) 300 else plazo
        while (true) {
            cliente(a)?.let { it.close(); return true }
            if (SystemClock.elapsedRealtime() >= fin) return false
            Thread.sleep(100)
        }
    }

    /**
     * Primero un aviso, que el sistema entrega aunque la aplicación esté parada. Si no basta y esta está en
     * pantalla, la abre un instante sin enseñar nada: es lo único que algunos móviles dejan hacer.
     */
    override fun despertar(a: Seccion, paso: Int): Boolean = when (paso) {
        0 -> {
            runCatching { app.sendBroadcast(Intent(DESPIERTA).setClassName(paquete(a), "app.suite.Despertador").addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES or Intent.FLAG_RECEIVER_FOREGROUND)) }
            contesta(a, 1_500)
            true
        }
        1 -> app.visible.also { delante ->
            if (delante) {
                runCatching { app.startActivity(Intent(DESPIERTA).setClassName(paquete(a), "app.suite.Despierta").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)) }
                contesta(a, 5_000)
            }
        }
        else -> false
    }

    private fun llamar(a: Seccion, orden: String, arg: String?, b: Bundle): Bundle {
        val c = cliente(a) ?: throw SinContestar("${a.titulo} no contesta y no se ha podido despertar. Ábrela una vez. Si tu móvil limita el inicio automático o la batería de ${a.titulo}, permíteselo.")
        try { return c.call(orden, arg, b) ?: Bundle() }
        catch (_: RemoteException) {
            // Lo que solo consulta se puede repetir; lo demás puede haber llegado a hacerse.
            if (orden in CONSULTAS) throw SinContestar("${a.titulo} no contesta. Vuelve a intentarlo.")
            throw ErrorHerramienta(if (orden == "ejecutar") "${a.titulo} se ha cerrado a mitad. Mira en ella si ha llegado a hacerse antes de repetirlo." else "${a.titulo} no contesta. Vuelve a intentarlo.")
        }
        catch (_: SecurityException) { throw ErrorHerramienta("${a.titulo} no reconoce esta aplicación. Instala las dos de la misma descarga.") }
        finally { c.close() }
    }

    override fun enviar(a: Seccion, orden: String, datos: JSONObject) = JSONObject(sacar(llamar(a, orden, null, meter(app, datos.toString()))))

    override fun archivo(a: Seccion, nombre: String): InputStream {
        val b = insistir(a) { llamar(a, "archivo", nombre, Bundle()) }
        b.classLoader = ParcelFileDescriptor::class.java.classLoader
        @Suppress("DEPRECATION")
        return ParcelFileDescriptor.AutoCloseInputStream(b.getParcelable("f") ?: throw ErrorHerramienta(b.getString("error") ?: "No existe «$nombre»."))
    }

    override fun traerDelante(a: Seccion) = app.lanzar(Intent().setClassName(paquete(a), "app.suite.MainActivity"))

    private companion object {
        const val DESPIERTA = "app.suite.DESPIERTA"
        val CONSULTAS = setOf("herramientas", "estado", "resumen", "tabla", "empresa", "archivos", "archivo")
    }
}

/** Lo que solo tiene una de las aplicaciones. Cada una lo define en su clase `app.suite.Propio`. */
open class Extras {
    open fun modelo(app: SuiteApp): app.suite.core.ModeloIA? = null
    open fun panelModelo(app: SuiteApp): (@androidx.compose.runtime.Composable () -> Unit)? = null
    open fun freellm(app: SuiteApp, secretos: app.suite.core.Secretos): app.suite.core.ProcesoIA? = null
    open fun panelFreellm(app: SuiteApp): (@androidx.compose.runtime.Composable () -> Unit)? = null
    open fun medios(app: SuiteApp): app.suite.core.Medios? = null
    open val navegador: (@androidx.compose.runtime.Composable (String, (String, String) -> Unit, androidx.compose.ui.Modifier) -> Unit)? = null
    open fun comprobaciones(app: SuiteApp): List<app.suite.core.Comprobacion> = emptyList()
    open fun servidor(c: Context, activo: Boolean) {}

    companion object {
        fun cargar(): Extras = try { Class.forName("app.suite.Propio").getDeclaredConstructor().newInstance() as Extras } catch (_: ClassNotFoundException) { Extras() }
    }
}
