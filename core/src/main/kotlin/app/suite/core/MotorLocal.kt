package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

enum class Acelerador(val etiqueta: String) { NPU("NPU"), GPU("GPU"), CPU("CPU") }

/** Un modelo del catálogo, en formato .litertlm. */
class ModeloLocal(
    val id: String, val nombre: String, val detalle: String,
    val url: String, val bytes: Long, val ramMinimaGb: Double,
) {
    val archivo: String get() = url.substringAfterLast('/')
}

object Modelos {
    // Cada dirección lleva la versión exacta del archivo: en «main» lo cambian sin avisar, y el formato
    // nuevo puede no servir para el motor de esta versión. Al subir LiteRT-LM, prueba y actualiza las dos cosas.
    private const val HF = "https://huggingface.co/litert-community"

    /** De menor a mayor. Licencia Apache 2.0 y descarga sin cuenta. */
    val catalogo = listOf(
        ModeloLocal("gemma-4-e2b", "Gemma 4 E2B", "Ligero, para la mayoría de móviles",
            "$HF/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm", 2_481_831_936, 5.0),
        ModeloLocal("gemma-4-e4b", "Gemma 4 E4B", "Más preciso, para móviles con mucha memoria",
            "$HF/gemma-4-E4B-it-litert-lm/resolve/b36a48015f01c40eb6f973fc4dd3b7e67d1f734e/gemma-4-E4B-it.litertlm", 3_486_040_064, 10.0),
    )

    /**
     * Lo que hay que preguntar antes de descargar por una conexión que se paga por lo que se gasta (datos
     * móviles o una wifi compartida desde otro móvil). null si la conexión no tiene límite y se descarga sin más.
     */
    fun avisoDatos(m: ModeloLocal, dePago: Boolean): String? = if (!dePago) null else
        "${m.nombre} ocupa ${"%.1f".format(java.util.Locale.ROOT, m.bytes / 1e9).replace('.', ',')} GB y ahora no estás en una wifi sin límite: se descontará de tu tarifa de datos. " +
            "Puedes descargarlo ya o dejarlo en espera hasta que haya wifi."

    /** El mayor que cabe; null si el móvil no llega ni al más pequeño. */
    fun recomendado(ramGb: Double): ModeloLocal? = catalogo.lastOrNull { ramGb >= it.ramMinimaGb }

    private fun soloLetras(t: String) = t.lowercase().filter(Char::isLetterOrDigit)

    /**
     * Qué probar y en qué orden. La NPU solo sirve con modelos compilados para ese chip, que lo llevan
     * en el nombre (…_Google_Tensor_G5, …_sm8750); con el resto se empieza por la GPU.
     */
    fun orden(archivo: String, chip: String): List<Acelerador> {
        val c = soloLetras(chip)
        val deEsteChip = c.length >= 5 && c in soloLetras(archivo.removeSuffix(".litertlm"))
        return listOfNotNull(Acelerador.NPU.takeIf { deEsteChip }, Acelerador.GPU, Acelerador.CPU)
    }

    fun sha256(f: File): String {
        val d = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { e ->
            val b = ByteArray(1 shl 20)
            while (true) { val n = e.read(b); if (n < 0) break; d.update(b, 0, n) }
        }
        return d.digest().joinToString("") { "%02x".format(it) }
    }
}

/** Cómo terminó el proceso anterior, según Android. */
enum class Cierre { NORMAL, MEMORIA, CAIDA }

/**
 * Lo que el motor recuerda entre arranques. [enCurso] se escribe en disco justo antes de una operación
 * delicada y se borra al acabar: si sigue ahí al arrancar, el proceso murió en medio.
 */
data class EstadoMotor(
    val version: String = "",
    val contexto: Int = CONTEXTO_INICIAL,
    val enCurso: String? = null,
    val rotos: Set<String> = emptySet(),
    val velocidades: Map<String, List<Double>> = emptyMap(),
    val respuestas: Int = 0,
) {
    fun json(): JSONObject = JSONObject().put("version", version).put("contexto", contexto).put("enCurso", enCurso)
        .put("rotos", JSONArray(rotos.sorted())).put("respuestas", respuestas)
        .put("velocidades", JSONObject().also { o -> velocidades.forEach { (k, v) -> o.put(k, JSONArray(v)) } })

    /** Aceleradores que se pueden usar con un modelo. La CPU queda siempre como último recurso. */
    fun utilizables(archivo: String, chip: String): List<Acelerador> =
        Modelos.orden(archivo, chip).filter { it == Acelerador.CPU || clave(archivo, it) !in rotos }
            .let { orden ->
                // Con medidas de todos, manda la más rápida; si no, el orden de siempre.
                if (orden.all { medidas(archivo, it).size >= MUESTRAS }) orden.sortedByDescending { mediana(medidas(archivo, it)) } else orden
            }

    fun medidas(archivo: String, a: Acelerador): List<Double> = velocidades[clave(archivo, a)].orEmpty()

    fun conMedida(archivo: String, a: Acelerador, porSegundo: Double): EstadoMotor {
        val k = clave(archivo, a)
        return copy(respuestas = respuestas + 1, velocidades = velocidades + (k to (velocidades[k].orEmpty() + porSegundo).takeLast(8)))
    }

    companion object {
        const val CONTEXTO_MINIMO = 2048
        const val CONTEXTO_INICIAL = 4096
        const val CONTEXTO_MAXIMO = 8192
        const val MUESTRAS = 3
        const val LENTO = 4.0
        const val GENERANDO = "generar"

        fun clave(archivo: String, a: Acelerador) = "$archivo|${a.name}"
        fun mediana(v: List<Double>): Double = if (v.isEmpty()) 0.0 else v.sorted()[v.size / 2]

        /** Lanza una excepción si el texto está dañado: el autochequeo lo repara. */
        fun de(t: String): EstadoMotor {
            val o = JSONObject(t)
            val v = o.getJSONObject("velocidades")
            fun lista(a: JSONArray) = (0 until a.length())
            return EstadoMotor(
                o.getString("version"), o.getInt("contexto").coerceIn(CONTEXTO_MINIMO, CONTEXTO_MAXIMO),
                if (o.isNull("enCurso")) null else o.getString("enCurso"),
                o.getJSONArray("rotos").let { a -> lista(a).map(a::getString).toSet() },
                v.keys().asSequence().toList().associateWith { k -> v.getJSONArray(k).let { a -> lista(a).map(a::getDouble) } },
                o.getInt("respuestas"),
            )
        }
    }
}

/** Como el autoajuste de Oficina: en cada arranque mira cómo acabó el anterior y corrige la configuración. */
object Autoajuste {
    class Resultado(val estado: EstadoMotor, val motivos: List<String>)

    /**
     * [version] identifica la app y el sistema: al cambiar cualquiera de los dos se olvidan los fallos y
     * las medidas, porque pueden traer controladores nuevos.
     */
    fun alArrancar(previo: EstadoMotor, version: String, cierre: Cierre): Resultado {
        val motivos = mutableListOf<String>()
        var e = previo
        val cortado = previo.enCurso
        if (previo.version != version) {
            if (previo.rotos.isNotEmpty() || previo.velocidades.isNotEmpty()) motivos += "App o sistema nuevos: se vuelve a medir todo"
            e = EstadoMotor(version = version, contexto = previo.contexto)
        } else if (cortado != null && cierre != Cierre.NORMAL) {
            val menos = maxOf(EstadoMotor.CONTEXTO_MINIMO, e.contexto / 2)
            val porMemoria = cierre == Cierre.MEMORIA
            if (porMemoria && menos < e.contexto) {
                e = e.copy(contexto = menos)
                motivos += "Faltó memoria: contexto reducido a $menos"
            } else if (cortado != EstadoMotor.GENERANDO && !cortado.endsWith("|CPU")) {
                e = e.copy(rotos = e.rotos + cortado)
                motivos += "La ${cortado.substringAfterLast('|')} falló al cargar el modelo: no se volverá a usar con él"
            } else {
                motivos += "El modelo se cerró de golpe la última vez"
            }
        } else if (cortado == null && e.respuestas >= 3 && e.contexto < EstadoMotor.CONTEXTO_INICIAL) {
            e = e.copy(contexto = minOf(EstadoMotor.CONTEXTO_INICIAL, e.contexto * 2))
            motivos += "Sesión estable: contexto recuperado a ${e.contexto}"
        }
        val mejor = e.velocidades.values.filter { it.size >= EstadoMotor.MUESTRAS }.maxOfOrNull(EstadoMotor::mediana)
        if (mejor != null && mejor < EstadoMotor.LENTO) motivos += "Va lento: prueba un modelo más pequeño"
        return Resultado(e.copy(enCurso = null, respuestas = 0), motivos)
    }
}
