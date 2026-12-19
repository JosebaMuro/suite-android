package app.suite.core

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import org.json.JSONObject

/** docs/HERRAMIENTAS.md sale del código. Si cambia una herramienta, esta prueba pide regenerarlo con REGENERAR=1. */
class ReferenciaTest {
    @Test fun laReferenciaEstaAlDia() {
        val d = Files.createTempDirectory("ref").toFile()
        val tel = object : Telefono { override fun registro(limite: Int) = emptyList<JSONObject>(); override fun llamar(numero: String) {}; override fun mensaje(numero: String, texto: String) {} }
        val med = object : Medios { override fun recortar(f: File, desde: Double, hasta: Double, destino: File) {}; override fun extraerAudio(f: File, destino: File) {}; override fun quitarAudio(f: File, destino: File) {}; override fun unir(fs: List<File>, destino: File) {} }
        val s = Suite(d, "1", object : Plataforma {
            override val nombre = "x"; override val telefono = tel; override val medios = med
            override val secretos = object : Secretos { override fun leer(k: String): String? = null; override fun guardar(k: String, v: String?) {} }
            override val imagenes: Imagenes get() = error(""); override fun abrir(f: File) {}; override fun abrirWeb(url: String) {}
        })
        val hs = s.nucleo.visiblesPara(Agente("x", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR }))
        val t = buildString {
            append("# Herramientas para agentes\n\nSon las ${hs.size} herramientas que ve un agente con todos los permisos. Este archivo se genera desde el código.\n\n")
            append("**Permiso** es el nivel que necesita el agente: *Leer*, *Cambiar* o *Delicado*. Las delicadas, además, esperan a que la persona las acepte en pantalla. Los datos con * son obligatorios.\n")
            for (sec in listOf(null) + Seccion.entries) {
                append("\n## ${sec?.titulo ?: "Generales"}\n\n"); if (sec?.sensible == true) append("Sección sensible: solo la ve un agente marcado como local.\n\n")
                append("| Herramienta | Qué hace | Permiso | Datos |\n| --- | --- | --- | --- |\n")
                hs.filter { it.seccion == sec }.forEach { h ->
                    val ob = h.esquema.textos("required"); val p = h.esquema.optJSONObject("properties")
                    append("| `${h.nombre}` | ${h.descripcion} | ${when (h.riesgo) { Riesgo.LEER -> "Leer"; Riesgo.ESCRIBIR -> "Cambiar"; Riesgo.CONFIRMAR -> "Delicado" }} | ${p?.keys()?.asSequence()?.sorted()?.joinToString { if (it in ob || "Obligatorio al crear" in p.getJSONObject(it).optString("description")) "$it*" else it }.orEmpty()} |\n".replace(" |  |", " | |"))
                }
            }
        }
        d.deleteRecursively()
        val f = listOf(File("../docs/HERRAMIENTAS.md"), File("docs/HERRAMIENTAS.md")).first { it.parentFile.isDirectory }
        if (System.getenv("REGENERAR") != null) f.writeText(t)
        assertEquals(t, f.takeIf { it.exists() }?.readText()?.replace("\r\n", "\n"), "Regenera docs/HERRAMIENTAS.md con REGENERAR=1")
    }
}
