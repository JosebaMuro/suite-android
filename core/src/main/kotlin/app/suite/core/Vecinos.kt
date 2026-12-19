package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList

/** Lo que los cálculos necesitan de los datos, estén en esta aplicación o en otra. */
interface Datos {
    fun listar(tabla: String): List<JSONObject>
    fun <T> recorrer(tabla: String, leer: (Sequence<JSONObject>) -> T): T
    fun leer(tabla: String, id: String): JSONObject?
    fun guardar(tabla: String, ficha: JSONObject): String
    fun borrar(tabla: String, id: String): Boolean
    fun <T> transaccion(hacer: () -> T): T

    /** Un objeto que cambia cuando puede haber cambiado la tabla. Sirve para no repetir cálculos; si no se sabe, es nuevo cada vez. */
    fun marca(tabla: String): Any = Any()

    /** La sección que habría que instalar para tener esa tabla, o null si está disponible. */
    fun falta(tabla: String): Seccion? = null

    /** Guarda en una tabla que puede ser de otra aplicación. Si lo es, se entrega al terminar la transacción, una sola vez. */
    fun entregar(tabla: String, ficha: JSONObject) { guardar(tabla, ficha) }
}

/**
 * Las demás aplicaciones del ecosistema instaladas en el mismo equipo. Cada sistema pone el medio de
 * transporte; en el escritorio no hay vecinas, porque todo va en un solo programa.
 */
/** La aplicación ni siquiera ha recibido la orden: se puede repetir sin miedo a hacerla dos veces. */
class SinContestar(mensaje: String) : ErrorHerramienta(mensaje)

abstract class Vecinos {
    /** Se avisa cuando cambian los datos de una vecina, o cuando se instala o se quita. */
    val alCambiar = CopyOnWriteArrayList<(Seccion) -> Unit>()

    abstract fun instaladas(): Set<Seccion>

    /** Cambia cuando se instala otra versión: sirve para no preguntar lo que ya se sabe. */
    abstract fun sello(a: Seccion): String
    protected abstract fun enviar(a: Seccion, orden: String, datos: JSONObject): JSONObject
    abstract fun archivo(a: Seccion, nombre: String): InputStream

    /** Pone en pantalla la aplicación. Antes hay que haberle dicho qué enseñar. */
    abstract fun traerDelante(a: Seccion)

    fun pedir(a: Seccion, orden: String, datos: JSONObject = JSONObject()): JSONObject {
        if (a !in instaladas()) throw ErrorHerramienta("Para esto hace falta instalar la aplicación ${a.titulo}.")
        val r = insistir(a) { enviar(a, orden, datos) }
        if (r.has("error")) throw ErrorHerramienta(r.texto("error"))
        return r
    }

    /**
     * Intenta poner en marcha una aplicación que no contesta y espera a que lo haga. [paso] empieza en 0, que es
     * lo más discreto, y crece con cada intento. Devuelve false cuando ya no queda nada por probar.
     */
    protected open fun despertar(a: Seccion, paso: Int): Boolean = false

    /** Si la aplicación no llega a recibir la orden, la despierta y la repite. */
    protected fun <T> insistir(a: Seccion, hacer: () -> T): T {
        var paso = 0
        while (true) try { return hacer() } catch (e: SinContestar) { if (paso >= 4 || !despertar(a, paso++)) throw e }
    }

    fun mostrar(a: Seccion, que: JSONObject = JSONObject()) { pedir(a, "pantalla", que); traerDelante(a) }
}

object SinVecinos : Vecinos() {
    override fun instaladas(): Set<Seccion> = emptySet()
    override fun sello(a: Seccion) = ""
    override fun enviar(a: Seccion, orden: String, datos: JSONObject) = JSONObject()
    override fun archivo(a: Seccion, nombre: String): InputStream = throw ErrorHerramienta("No existe «$nombre».")
    override fun traerDelante(a: Seccion) {}
}

/** Junta las tablas propias, que están en el almacén, con las de las vecinas, que se les piden. */
class Reparto(private val propio: Almacen, private val mias: Set<Seccion>, private val vecinos: Vecinos) : Datos {
    private class Copia(val version: String, val filas: Map<String, JSONObject>, val momento: Long)
    private val copias = ConcurrentHashMap<String, Copia>()

    val alCambiar = CopyOnWriteArrayList<() -> Unit>()

    /** Solo los cambios hechos aquí: son los que hay que contar a las vecinas. Si se contaran también los de fuera, no acabarían nunca. */
    val alCambiarLoMio get() = propio.alCambiar
    val danadas get() = propio.danadas

    init {
        propio.alCambiar += { alCambiar.forEach { it() } }
        vecinos.alCambiar += { s ->
            copias.keys.removeIf { Tablas.duena(it) == s }
            alCambiar.forEach { it() }
        }
    }

    fun ajena(tabla: String): Seccion? = Tablas.duena(tabla)?.takeIf { it !in mias }
    override fun falta(tabla: String): Seccion? = ajena(tabla)?.takeIf { it !in vecinos.instaladas() }

    /** [aprisa]: para pintar la pantalla vale lo último que se sabe, sin volver a preguntar. */
    private fun remota(s: Seccion, tabla: String, aprisa: Boolean = false): Map<String, JSONObject> {
        val c = copias[tabla]
        if (c != null && (aprisa || System.nanoTime() - c.momento < 2_000_000_000L)) return c.filas
        if (s !in vecinos.instaladas()) return emptyMap()
        val r = vecinos.pedir(s, "tabla", JSONObject().put("tabla", tabla).put("version", c?.version.orEmpty()))
        val filas = if (c != null && !r.has("filas")) c.filas else LinkedHashMap<String, JSONObject>().also { m -> r.getJSONArray("filas").objetos().forEach { m[it.texto("id")] = it } }
        copias[tabla] = Copia(r.texto("version"), filas, System.nanoTime())
        return filas
    }

    override fun listar(tabla: String): List<JSONObject> = ajena(tabla)?.let { s -> remota(s, tabla).values.map(Almacen::copia) } ?: propio.listar(tabla)
    override fun <T> recorrer(tabla: String, leer: (Sequence<JSONObject>) -> T): T = ajena(tabla).let { s -> if (s == null) propio.recorrer(tabla, leer) else leer(remota(s, tabla).values.asSequence()) }
    override fun marca(tabla: String): Any = ajena(tabla).let { s -> if (s == null) propio.marca(tabla) else runCatching { remota(s, tabla) }.getOrElse { Any() } }
    override fun leer(tabla: String, id: String): JSONObject? = ajena(tabla).let { s -> if (s == null) propio.leer(tabla, id) else remota(s, tabla)[id]?.let(Almacen::copia) }
    fun leerAprisa(tabla: String, id: String): JSONObject? = ajena(tabla).let { s -> if (s == null) propio.leer(tabla, id) else runCatching { remota(s, tabla, true)[id] }.getOrNull() }

    /** La ficha ajena la comprueba y la guarda su aplicación. */
    override fun guardar(tabla: String, ficha: JSONObject): String = ajena(tabla)?.let { s -> vecinos.pedir(s, "guardar", JSONObject().put("tabla", tabla).put("ficha", ficha)).texto("id").also { copias.remove(tabla) } } ?: propio.guardar(tabla, ficha)
    override fun borrar(tabla: String, id: String): Boolean = ajena(tabla)?.let { s -> throw ErrorHerramienta("Bórralo desde ${s.titulo}.") } ?: propio.borrar(tabla, id)

    override fun <T> transaccion(hacer: () -> T): T {
        val r = propio.transaccion(hacer)
        if (!propio.enTransaccion) repartir()
        return r
    }

    override fun entregar(tabla: String, ficha: JSONObject) {
        if (ajena(tabla) == null) propio.guardar(tabla, ficha)
        else propio.guardar("_salidas", JSONObject().put("clave", UUID.randomUUID().toString()).put("tabla", tabla).put("ficha", ficha))
    }

    /** Lo que queda por entregar a otras aplicaciones. */
    fun porEntregar(): Int = propio.recorrer("_salidas") { it.count() }

    /** Entrega lo pendiente. Lo que no se pueda ahora se queda para la próxima vez. */
    @Synchronized
    fun repartir() {
        if (porEntregar() == 0) return
        for (x in propio.listar("_salidas")) {
            val s = ajena(x.texto("tabla"))
            try {
                if (s == null) recibir(x.texto("clave"), x.texto("tabla"), x.getJSONObject("ficha"))
                else if (s !in vecinos.instaladas()) continue
                else vecinos.pedir(s, "entregar", x)
                copias.remove(x.texto("tabla"))
                propio.borrar("_salidas", x.texto("id"))
            } catch (_: ErrorHerramienta) { }
        }
    }

    /** Guarda una entrega de otra aplicación. Si ya se recibió, no la repite. */
    fun recibir(clave: String, tabla: String, ficha: JSONObject) {
        if (tabla != "movimientos" || clave.isEmpty()) throw ErrorHerramienta("Entrega no válida.")
        propio.transaccion { if (propio.leer("_recibidas", clave) == null) { propio.guardar(tabla, ficha); propio.guardar("_recibidas", JSONObject().put("id", clave)) } }
    }
}

/**
 * Lo que una aplicación contesta a sus vecinas. Quien lo llame ya tiene que haber comprobado que la
 * otra lleva la misma firma: aquí no se vuelve a preguntar a la persona.
 */
class Puente(private val s: Suite) {
    fun atender(orden: String, d: JSONObject): JSONObject {
        dentro.set(true)
        return try { hacer(orden, d) } catch (e: ErrorHerramienta) { JSONObject().put("error", e.message) } catch (_: Exception) { JSONObject().put("error", "La acción ha fallado por un error interno.") } finally { dentro.remove() }
    }

    private fun hacer(orden: String, d: JSONObject): JSONObject = when (orden) {
        "herramientas" -> JSONObject().put("version", s.version).put("herramientas", JSONArray(s.nucleo.propias().map { h ->
            JSONObject().put("nombre", h.nombre).put("descripcion", h.descripcion).put("riesgo", h.riesgo.name).put("esquema", h.esquema)
        }))
        "estado" -> JSONObject().put("version", s.version).put("falta", s.plataforma.falta().orEmpty())
        "resumen" -> JSONObject().put("texto", s.nucleo.resumen(d.texto("nombre"), d.getJSONObject("datos")))
        "ejecutar" -> JSONObject().put("r", s.nucleo.directa(d.texto("agente").ifEmpty { "Otra aplicación" }, d.texto("nombre"), d.getJSONObject("datos"), d.optBoolean("confirmada"), d.optString("resumen").ifEmpty { null }))
        "tabla" -> {
            val t = propia(d.texto("tabla"))
            // La versión es un contador de cambios: si no ha cambiado nada, ni se leen las fichas.
            val v = "${s.arranque}-${s.cambios.get()}"
            JSONObject().put("version", v).also { if (v != d.texto("version")) it.put("filas", JSONArray(Tablas.todas.find { x -> x.id == t }?.let { x -> s.fuente(x).listar() } ?: s.almacen.listar(t))) }
        }
        "guardar" -> JSONObject().put("id", s.guardar(Tablas.de(propia(d.texto("tabla"))), d.getJSONObject("ficha")))
        "entregar" -> { s.almacen.recibir(d.texto("clave"), propia(d.texto("tabla")), d.getJSONObject("ficha")); JSONObject() }
        "empresa" -> { d.optJSONObject("empresa")?.let(s::recibirEmpresa); JSONObject().put("empresa", s.empresa) }
        "archivos" -> JSONObject().put("archivos", s.misArchivos())
        "exportar" -> JSONObject().put("datos", s.exportar().decodeToString())
        "importar" -> JSONObject().put("hecho", s.importar(d.texto("datos").toByteArray()))
        "pantalla" -> { s.pedido = d; JSONObject() }
        else -> throw ErrorHerramienta("Esa aplicación no entiende «$orden». Actualízalas todas a la misma versión.")
    }

    /** Las claves de los agentes y lo interno no se prestan. */
    private fun propia(t: String): String = t.takeIf { it in PRESTADAS && s.almacen.ajena(it) == null } ?: throw ErrorHerramienta("No se puede leer «$t».")

    /** Un archivo de esta aplicación, para que otra lo copie. */
    fun archivo(nombre: String): File = s.archivoPropio(nombre) ?: throw ErrorHerramienta("No existe «$nombre».")

    companion object {
        private val PRESTADAS = Tablas.todas.map { it.id }.toSet() + "nominas"
        private val dentro = ThreadLocal<Boolean>()

        /** Si lo que se está haciendo lo ha pedido otra aplicación: entonces esta no puede abrir pantallas. */
        val pidiendo: Boolean get() = dentro.get() == true
    }
}
