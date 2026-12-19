package app.suite.core

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.CopyOnWriteArrayList

/** De donde salen las fichas de una tabla: el almacén propio o, por ejemplo, los contactos del teléfono. */
interface Fuente {
    fun listar(): List<JSONObject>
    fun leer(id: String): JSONObject?

    /** Crea la ficha si no lleva id. Devuelve el id. */
    fun guardar(ficha: JSONObject): String
    fun borrar(id: String): Boolean

    /** Cambia cuando cambian las fichas, si se sabe; null si hay que leerlas para saberlo. */
    val marca: Any? get() = null
}

/**
 * Base de datos en un solo archivo: un diario de líneas JSON que se añaden al final.
 *
 * Cada línea es una transacción completa, así que un corte de luz nunca deja una a medias: si la última
 * línea está incompleta, se descarta. Todo se tiene en memoria; el diario se reescribe cuando le sobra
 * más de la mitad.
 *
 * [marcar]: los identificadores nuevos llevan delante unas letras propias de esta instalación. Hace falta
 * cuando otras aplicaciones los guardan: si se reinstala esta, el «1» de antes no puede ser otra ficha.
 */
class Almacen(carpeta: File, private val marcar: Boolean = false) : Datos {
    private val archivo = File(carpeta.apply { mkdirs() }, "datos.jsonl")
    private val tablas = HashMap<String, LinkedHashMap<String, JSONObject>>()
    private var pendientes: JSONArray? = null
    private val deshacer = ArrayList<() -> Unit>()
    private var lineas = 0
    private val marcas = HashMap<String, Any>()

    @Synchronized override fun marca(tabla: String): Any = marcas.getOrPut(tabla) { Any() }

    /** Se llama después de cada cambio confirmado, desde el hilo que lo hizo. */
    val alCambiar = CopyOnWriteArrayList<() -> Unit>()

    /** Cuántas líneas dañadas se han apartado al abrir. */
    var danadas = 0
        private set

    init { cargar() }

    private fun cargar() {
        if (!archivo.exists()) return
        val malas = ArrayList<String>()
        archivo.bufferedReader().useLines { todas ->
            for (l in todas) {
                if (l.isBlank()) continue
                lineas++
                try {
                    val a = JSONArray(l)
                    for (i in 0 until a.length()) aplicar(a.getJSONObject(i))
                } catch (_: JSONException) {
                    malas += l
                }
            }
        }
        if (malas.isNotEmpty()) {
            danadas = malas.size
            File(archivo.parentFile, "datos-danados.txt").appendText(malas.joinToString("\n", postfix = "\n"))
            compactar()
        } else if (lineas > 1000 && lineas > 2 * tablas.values.sumOf { it.size }) compactar()
    }

    private fun aplicar(c: JSONObject) {
        val t = tablas.getOrPut(c.getString("t")) { LinkedHashMap() }
        val d = c.optJSONObject("d")
        if (d == null) t.remove(c.getString("id")) else t[c.getString("id")] = d
    }

    @Synchronized
    fun compactar() {
        val nuevo = File(archivo.parentFile, "datos.tmp")
        FileOutputStream(nuevo).use { f ->
            val w = f.bufferedWriter()
            lineas = 0
            for ((t, filas) in tablas) for ((id, d) in filas) {
                w.write(JSONArray().put(JSONObject().put("t", t).put("id", id).put("d", d)).toString()); w.newLine(); lineas++
            }
            w.flush()
            f.fd.sync()
        }
        if (!nuevo.renameTo(archivo)) { // Windows no deja renombrar encima
            java.nio.file.Files.move(nuevo.toPath(), archivo.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        }
    }

    /** Todo lo que se guarde dentro se confirma junto, o no se guarda nada si algo falla. */
    val enTransaccion: Boolean @Synchronized get() = pendientes != null

    @Synchronized
    override fun <T> transaccion(hacer: () -> T): T {
        if (pendientes != null) return hacer()
        pendientes = JSONArray()
        deshacer.clear()
        val r = try {
            val r = hacer()
            val p = pendientes!!
            if (p.length() > 0) {
                FileOutputStream(archivo, true).use { it.write((p.toString() + "\n").toByteArray()); it.fd.sync() }
                lineas++
            }
            r
        } catch (e: Throwable) {
            deshacer.asReversed().forEach { it() }
            marcas.clear()
            throw e
        } finally {
            pendientes = null
        }
        if (deshacer.isNotEmpty()) alCambiar.forEach { it() }
        return r
    }

    private fun poner(tabla: String, id: String, d: JSONObject?) {
        val t = tablas.getOrPut(tabla) { LinkedHashMap() }
        val antes = t[id]
        marcas.remove(tabla)
        deshacer += { if (antes == null) t.remove(id) else t[id] = antes }
        if (d == null) t.remove(id) else t[id] = d
        pendientes!!.put(JSONObject().put("t", tabla).put("id", id).put("d", d ?: JSONObject.NULL))
    }

    @Synchronized override fun listar(tabla: String): List<JSONObject> = tablas[tabla]?.values?.map(::copia).orEmpty()

    /** Sin copiar: para cálculos que solo leen. */
    @Synchronized override fun <T> recorrer(tabla: String, leer: (Sequence<JSONObject>) -> T): T = leer(tablas[tabla]?.values.orEmpty().asSequence())

    @Synchronized override fun leer(tabla: String, id: String): JSONObject? = tablas[tabla]?.get(id)?.let(::copia)

    override fun guardar(tabla: String, ficha: JSONObject): String = transaccion {
        val id = ficha.optString("id").ifEmpty {
            val previo = tablas["_numeros"]?.get(tabla)
            val n = (previo?.getInt("n") ?: 0) + 1
            val m = previo?.optString("m")?.ifEmpty { null } ?: if (marcar) List(3) { "abcdefghjkmnpqrstuvwxyz".random() }.joinToString("") else ""
            poner("_numeros", tabla, JSONObject().put("n", n).put("m", m))
            if (m.isEmpty()) "$n" else "$m$n"
        }
        poner(tabla, id, copia(ficha).put("id", id))
        id
    }

    override fun borrar(tabla: String, id: String): Boolean = transaccion {
        (tablas[tabla]?.containsKey(id) == true).also { if (it) poner(tabla, id, null) }
    }

    fun fuente(tabla: String): Fuente = object : Fuente {
        override fun listar() = this@Almacen.listar(tabla)
        override fun leer(id: String) = this@Almacen.leer(tabla, id)
        override fun guardar(ficha: JSONObject) = this@Almacen.guardar(tabla, ficha)
        override fun borrar(id: String) = this@Almacen.borrar(tabla, id)
        override val marca: Any get() = this@Almacen.marca(tabla)
    }

    /** El contenido completo, para las copias de seguridad. */
    @Synchronized
    fun exportar(): ByteArray { compactar(); return if (archivo.exists()) archivo.readBytes() else ByteArray(0) }

    /** [quiero] elige las fichas que son de esta aplicación. Si no hay ninguna, no se toca nada y devuelve false. */
    @Synchronized
    fun importar(datos: ByteArray, quiero: (tabla: String, id: String) -> Boolean = { _, _ -> true }): Boolean {
        // Se comprueba entero antes de tocar nada.
        val filas = datos.decodeToString().lineSequence().filter { it.isNotBlank() }.map { l -> JSONArray(JSONArray(l).objetos().filter { quiero(it.getString("t"), it.getString("id")) }) }.filter { it.length() > 0 }.toList()
        if (filas.isEmpty()) return false
        if (archivo.exists()) archivo.copyTo(File(archivo.parentFile, "datos-anteriores.jsonl"), overwrite = true)
        tablas.clear(); marcas.clear()
        for (a in filas) for (i in 0 until a.length()) aplicar(a.getJSONObject(i))
        compactar()
        alCambiar.forEach { it() }
        return true
    }

    companion object {
        /** Copia pieza a pieza: varias veces más rápido que escribir el JSON y volver a leerlo. */
        fun copia(o: JSONObject): JSONObject = JSONObject().also { n -> for (k in o.keys()) n.put(k, pieza(o.get(k))) }
        private fun pieza(v: Any): Any = when (v) { is JSONObject -> copia(v); is JSONArray -> JSONArray().also { a -> for (i in 0 until v.length()) a.put(pieza(v.get(i))) }; else -> v }
    }
}

internal fun JSONObject.texto(k: String): String = if (isNull(k)) "" else get(k).toString()
internal fun JSONObject.textos(k: String): List<String> = optJSONArray(k)?.let { a -> (0 until a.length()).map { a.get(it).toString() } }.orEmpty()
internal fun JSONArray.objetos(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
