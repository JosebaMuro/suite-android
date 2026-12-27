package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProyectosTest {
    private val d = Files.createTempDirectory("proyectos").toFile()
    @AfterTest fun limpiar() { d.deleteRecursively() }

    /** Un GitHub de mentira: versiones por repositorio y el contenido de cada archivo. */
    private class RedFalsa : Red {
        val versiones = HashMap<String, JSONArray>()
        val contenido = HashMap<String, ByteArray>()
        var consultas = 0
        var claveVista: String? = null
        fun publicar(repo: String, tag: String, vararg archivos: Pair<String, String>, huellaMala: Boolean = false) {
            val as_ = JSONArray(archivos.map { (n, t) ->
                val url = "https://api.github.com/repos/$repo/releases/assets/$tag-$n"; contenido[url] = t.toByteArray()
                val f = File.createTempFile("huella", "").apply { writeText(if (huellaMala) "otra cosa" else t) }
                JSONObject().put("name", n).put("size", t.toByteArray().size).put("url", url).put("digest", "sha256:" + Proyectos.huella(f)).also { f.delete() }
            })
            versiones[repo] = JSONArray(listOf(JSONObject().put("tag_name", tag).put("published_at", "2026-12-01T10:00:00Z").put("assets", as_)) + (versiones[repo]?.objetos() ?: emptyList()))
        }
        override fun leer(url: String, clave: String?): String { consultas++; claveVista = clave; return (versiones[url.substringAfter("repos/").substringBefore("/releases")] ?: throw ErrorHerramienta("GitHub no lo encuentra.")).toString() }
        override fun bajar(url: String, clave: String?, destino: File, avance: (Long) -> Unit) { destino.writeBytes(contenido.getValue(url)); avance(destino.length()) }
    }

    private val red = RedFalsa()
    private fun en(sistema: String, propios: List<JSONObject> = emptyList(), datos: List<File> = emptyList()) = Proyectos(File(d, "p-$sistema"), sistema, { propios }, { "clave" }, red) { datos }
    private val dialogo get() = Catalogo.todos.first { it.id == "dialogo" }

    @Test fun elCatalogoEstaBienEscrito() {
        val todos = Catalogo.todos + Catalogo.piezas
        assertEquals(todos.size, todos.map { it.id }.toSet().size, "ids repetidos")
        for (p in todos) {
            assertTrue(Regex("[a-z0-9_]+").matches(p.id), p.id); assertTrue(Regex("[\\w.-]+/[\\w.-]+").matches(p.repo), p.repo)
            listOfNotNull(p.android, p.windows, p.linux, p.windowsArm, p.linuxArm).forEach { Regex(it) }
            if (p.soloFuente) assertNull(p.android ?: p.windows ?: p.linux, "${p.id} dice que solo tiene código")
        }
        assertEquals(Seccion.entries.size - 1, Catalogo.piezas.size)
        // Lo privado esta en el catalogo, pero no entre lo que se empaqueta y se publica.
        assertEquals(7, Catalogo.todos.count { it.privado }); assertTrue(Catalogo.publicos.none { it.privado } && Catalogo.piezas.none { it.privado })
        assertEquals(Catalogo.todos.size - 7, Catalogo.publicos.size)
        assertEquals("android-Telefono\\.apk$", Catalogo.piezas.first { it.id == "suite_telefono" }.android)
    }

    @Test fun cadaSistemaRecibeSuArchivo() {
        val n = listOf("Dialogo-1.1.1-android.apk", "Dialogo-1.1.1-codigo-fuente.zip", "Dialogo-1.1.1-linux-arm64.tar.gz", "Dialogo-1.1.1-linux-x64.tar.gz", "Dialogo-1.1.1-windows-arm64.zip", "Dialogo-1.1.1-windows-x64.zip")
        for ((s, a) in listOf("android" to n[0], "linux-arm64" to n[2], "linux-x64" to n[3], "windows-arm64" to n[4], "windows-x64" to n[5])) {
            assertEquals(a, Proyectos.elegir(n, s, dialogo.patron(s)), s)
            assertEquals(a, Proyectos.elegir(n, s), "$s, sin patrón")
        }
        val varios = listOf("app-debug.apk", "app-x86_64.apk", "app-arm64-v8a.apk", "App-1.0-win64.msi", "App-1.0-win64-portable.zip", "app_1.0_amd64.deb", "App-x86_64.AppImage", "App-src.zip", "App-macos.tar.gz")
        assertEquals("app-arm64-v8a.apk", Proyectos.elegir(varios, "android"))
        assertEquals("App-1.0-win64.msi", Proyectos.elegir(varios, "windows-x64"))
        assertEquals("App-x86_64.AppImage", Proyectos.elegir(varios, "linux-x64"))
        assertNull(Proyectos.elegir(varios, "linux-arm64")); assertNull(Proyectos.elegir(listOf("solo-codigo-fuente.zip"), "windows-x64"))
        assertEquals("windows-arm64", Proyectos.sistema("Windows", "aarch64")); assertEquals("linux-x64", Proyectos.sistema("Linux", "amd64")); assertEquals("android", Proyectos.sistema("Android", "aarch64"))
    }

    @Test fun seTomaLaVersionMasNuevaQueTraeArchivoParaEsteSistema() {
        red.publicar("JosebaMuro/Dialogo", "v1.0.0", "Dialogo-1.0.0-linux-x64.tar.gz" to "viejo", "Dialogo-1.0.0-windows-x64.zip" to "win")
        red.publicar("JosebaMuro/Dialogo", "v1.1.0", "Dialogo-1.1.0-linux-x64.tar.gz" to "nuevo")
        val l = en("linux-x64"); val w = en("windows-x64")
        assertEquals("v1.1.0", l.publicado(dialogo)!!.version); assertEquals("v1.0.0", w.publicado(dialogo)!!.version)
        assertEquals("clave", red.claveVista)
        val antes = red.consultas; l.publicado(dialogo); assertEquals(antes, red.consultas, "se recuerda un rato")
        l.publicado(dialogo, fresco = true); assertEquals(antes + 1, red.consultas)
        assertNull(l.publicado(Catalogo.todos.first { it.soloFuente })); assertEquals(antes + 1, red.consultas, "lo que solo tiene código no se consulta")
    }

    @Test fun descargaCompruebaLaHuellaYNoRepite() {
        red.publicar("JosebaMuro/Dialogo", "v1.1.0", "Dialogo-1.1.0-linux-x64.tar.gz" to "contenido")
        val l = en("linux-x64")
        assertNull(l.descargada(dialogo)); assertFailsWith<ErrorHerramienta> { l.listo(dialogo) }
        val f = l.descargar(dialogo); assertEquals("contenido", f.readText()); assertEquals("v1.1.0", l.descargada(dialogo))
        red.contenido.clear(); assertEquals(f, l.descargar(dialogo), "ya estaba: no se baja otra vez")
        assertTrue(l.ficha(dialogo).getString("descargada") == "v1.1.0")
        assertTrue(l.quitar(dialogo)); assertNull(l.archivo(dialogo))

        red.publicar("JosebaMuro/Herrero", "v9", "Efesto-android-arm64.apk" to "apk", huellaMala = true)
        val a = en("android"); val efesto = a.de("efesto")
        assertTrue(assertFailsWith<ErrorHerramienta> { a.descargar(efesto) }.message!!.contains("huella"))
        assertNull(a.archivo(efesto)); assertNull(a.descargada(efesto))
    }

    @Test fun losPropiosSeEligenPorExtensionYLasPiezasSoloSalenEnAndroid() {
        red.publicar("yo/mio", "v3", "mio-linux-x86_64.AppImage" to "a", "mio.apk" to "b", "mio-setup.exe" to "c")
        val mio = JSONObject().put("id", "abc1").put("nombre", "Mío").put("repo", "yo/mio")
        assertEquals("mio-setup.exe", en("windows-x64", listOf(mio)).let { it.publicado(it.de("abc1"))!!.archivo })
        assertEquals("mio.apk", en("android", listOf(mio)).let { it.publicado(it.de("abc1"))!!.archivo })
        assertTrue(en("android").todos().any { it.pieza }); assertTrue(en("linux-x64").todos().none { it.pieza })
        assertFailsWith<ErrorHerramienta> { en("linux-x64").de("no_existe") }
    }

    @Test fun losVolumenesSePartenYSeVuelvenAJuntar() {
        val origen = File(d, "origen").apply { mkdirs() }
        val a = File(origen, "uno.bin").apply { writeBytes(ByteArray(2500) { (it % 251).toByte() }) }
        val b = File(origen, "dos.bin").apply { writeBytes(ByteArray(700) { (it % 7).toByte() }) }
        val c = File(origen, "tres.bin").apply { writeBytes(ByteArray(1000) { 9 }) }
        val vol = File(d, "vol")
        val e = Empaquetador(vol, "linux-x64", tope = 1000)
        e.anadir("dialogo", "v1", "2026-12-01", a); e.anadir("efesto", "v2", "2026-12-02", b); e.anadir("rol", "v3", "2026-12-03", c)
        val fs = e.cerrar()
        assertEquals(listOf("Suite-datos-linux-x64-0.dat", "Suite-datos-linux-x64-1.dat", "Suite-datos-linux-x64-2.dat", "Suite-datos-linux-x64-3.dat", "Suite-datos-linux-x64-4.dat", "Suite-datos-linux-x64-5.dat"), fs.map { it.name })
        assertTrue(fs.drop(1).all { it.length() <= 1000 }); assertEquals(4200L, fs.drop(1).sumOf { it.length() })
        assertNull(Volumenes.en(vol, "windows-x64"), "son de otro sistema")
        val v = assertNotNull(Volumenes.en(vol, "linux-x64"))
        assertEquals(listOf("dialogo", "efesto", "rol"), v.proyectos); assertTrue(v.faltan().isEmpty()); assertEquals(4200L, v.bytes)
        for ((id, f) in listOf("dialogo" to a, "efesto" to b, "rol" to c)) { val s = File(d, "$id.salida"); v.sacar(id, s); assertTrue(s.readBytes().contentEquals(f.readBytes()), id) }

        // La suite los usa sin tocar la red, y comprueba la huella de lo que saca.
        val l = en("linux-x64", datos = listOf(vol))
        assertTrue(l.publicado(dialogo)!!.sinConexion); assertEquals(0, red.consultas)
        assertTrue(l.descargar(dialogo).readBytes().contentEquals(a.readBytes())); assertEquals("v1", l.descargada(dialogo))
        File(vol, "Suite-datos-linux-x64-4.dat").writeBytes(ByteArray(1000) { 1 })
        assertTrue(assertFailsWith<ErrorHerramienta> { l.descargar(l.de("rol")) }.message!!.contains("huella"))
        File(vol, "Suite-datos-linux-x64-2.dat").delete()
        assertEquals(listOf("Suite-datos-linux-x64-2.dat"), Volumenes.en(vol, "linux-x64")!!.faltan())
        l.quitar(dialogo); assertTrue(assertFailsWith<ErrorHerramienta> { l.descargar(dialogo) }.message!!.contains("Suite-datos-linux-x64-2.dat"))
    }

    @Test fun unZipNoEscribeFueraDeSuCarpetaYSeEncuentraElPrograma() {
        fun zip(f: File, vararg e: Pair<String, String>) = ZipOutputStream(f.outputStream()).use { z -> e.forEach { (n, t) -> z.putNextEntry(ZipEntry(n)); z.write(t.toByteArray()); z.closeEntry() } }
        val malo = File(d, "malo.zip"); zip(malo, "../fuera.txt" to "x")
        assertFailsWith<ErrorHerramienta> { Proyectos.descomprimir(malo, File(d, "m").apply { mkdirs() }) }
        assertTrue(!File(d, "fuera.txt").exists())

        red.publicar("JosebaMuro/Dialogo", "v1.1.0", "Dialogo-1.1.0-windows-x64.zip" to "se cambia abajo")
        val w = en("windows-x64")
        val grande = "x".repeat(5000)
        val z = File(d, "bueno.zip"); zip(z, "Dialogo/dialogo.exe" to grande, "Dialogo/unins000.exe" to grande + grande, "Dialogo/datos/ayuda.exe" to grande + grande, "Dialogo/leeme.txt" to "hola")
        red.versiones.clear(); red.contenido.clear()
        val url = "https://api.github.com/x"; red.contenido[url] = z.readBytes()
        red.versiones["JosebaMuro/Dialogo"] = JSONArray(listOf(JSONObject().put("tag_name", "v1.1.0").put("assets", JSONArray(listOf(JSONObject().put("name", "Dialogo-1.1.0-windows-x64.zip").put("size", z.length()).put("url", url).put("digest", "sha256:" + Proyectos.huella(z)))))))
        w.descargar(dialogo)
        val carpeta = w.listo(dialogo); assertTrue(carpeta.isDirectory); assertEquals(carpeta, w.listo(dialogo), "no se desempaqueta dos veces")
        assertEquals("dialogo.exe", w.ejecutable(carpeta).name)
    }

    @Test fun elAgenteLosVeYAbrirPideConfirmacion() {
        var abierto: File? = null
        val s = Suite(File(d, "suite"), "1", object : Plataforma {
            override val nombre = "Linux"
            override val secretos = object : Secretos { override fun leer(k: String): String? = null; override fun guardar(k: String, v: String?) {} }
            override val imagenes: Imagenes get() = error("")
            override fun abrir(f: File) { abierto = f }
            override fun abrirWeb(url: String) {}
        })
        val todo = Agente("a", "", true, Seccion.entries.associateWith { Riesgo.CONFIRMAR })
        val l = s.nucleo.ejecutar(todo, "proyectos_lista", JSONObject()) as JSONObject
        assertEquals(Catalogo.todos.size, l.getJSONArray("proyectos").length()); assertTrue(l.getString("sistema").startsWith("Linux"))
        val id = s.guardar(Tablas.propios, JSONObject().put("nombre", "Mío").put("repo", "yo/mio"))
        assertFailsWith<ErrorHerramienta> { s.guardar(Tablas.propios, JSONObject().put("nombre", "Mal").put("repo", "https://github.com/yo/mio")) }
        assertEquals(Catalogo.todos.size + 1, (s.nucleo.ejecutar(todo, "proyectos_lista", JSONObject()) as JSONObject).getJSONArray("proyectos").length())
        assertEquals("yo/mio", s.proyectos.de(id).repo)
        // Nadie acepta: no se abre nada.
        assertFailsWith<ErrorHerramienta> { s.nucleo.ejecutar(todo, "proyectos_abrir", JSONObject().put("id", "dialogo")) }; assertNull(abierto)
        assertEquals("Abrir Diálogo en este equipo", s.nucleo.resumen("proyectos_abrir", JSONObject().put("id", "dialogo")))
        assertTrue(assertFailsWith<ErrorHerramienta> { s.abrirProyecto("dialogo") }.message!!.contains("no está descargado"))
        assertTrue(!Seccion.PROYECTOS.sensible, "un agente en la nube puede usarla: no guarda datos personales")
    }
}
