package app.suite.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Date
import java.util.Properties
import javax.mail.Address
import javax.mail.AuthenticationFailedException
import javax.mail.FetchProfile
import javax.mail.Flags
import javax.mail.Folder
import javax.mail.Message
import javax.mail.MessagingException
import javax.mail.Multipart
import javax.mail.Part
import javax.mail.Session
import javax.mail.UIDFolder
import javax.mail.internet.InternetAddress
import javax.mail.internet.MimeBodyPart
import javax.mail.internet.MimeMessage
import javax.mail.internet.MimeMultipart
import javax.mail.internet.MimeUtility
import javax.mail.search.BodyTerm
import javax.mail.search.FromStringTerm
import javax.mail.search.OrTerm
import javax.mail.search.SubjectTerm

/**
 * Una cuenta de correo por IMAP y SMTP. La conexión se reutiliza entre operaciones.
 *
 * [cuenta]: correo, nombre, usuario, imap, imap_puerto, smtp, smtp_puerto. Siempre cifrado: TLS directo
 * en 993 y 465, y STARTTLS obligatorio en los demás puertos.
 */
class Buzon(val cuenta: JSONObject, private val clave: () -> String, private val sinCifrar: Boolean = false) {
    private var almacen: javax.mail.Store? = null
    private val usuario = cuenta.texto("usuario").ifEmpty { cuenta.texto("correo") }

    private fun propiedades(proto: String, puerto: Int, directo: Int) = Properties().apply {
        val tls = puerto == directo && !sinCifrar
        put("mail.$proto.ssl.enable", "$tls")
        put("mail.$proto.starttls.enable", "${!tls && !sinCifrar}")
        put("mail.$proto.starttls.required", "${!tls && !sinCifrar}")
        put("mail.$proto.ssl.checkserveridentity", "true")
        put("mail.$proto.connectiontimeout", "15000"); put("mail.$proto.timeout", "30000"); put("mail.$proto.writetimeout", "30000")
        put("mail.$proto.partialfetch", "false")
        put("mail.mime.address.strict", "false")
    }

    private fun <T> traducir(f: () -> T): T = try { f() } catch (e: AuthenticationFailedException) {
        throw ErrorHerramienta("${cuenta.texto("correo")}: usuario o contraseña incorrectos. Gmail, Outlook y Yahoo piden una contraseña de aplicación.")
    } catch (e: MessagingException) {
        throw ErrorHerramienta("${cuenta.texto("correo")}: ${e.message ?: "el servidor no responde"}")
    }

    @Synchronized
    private fun conectar(): javax.mail.Store {
        almacen?.takeIf { it.isConnected }?.let { return it }
        val puerto = cuenta.optInt("imap_puerto", 993)
        return Session.getInstance(propiedades("imap", puerto, 993)).getStore("imap").also { it.connect(cuenta.texto("imap"), puerto, usuario, clave()); almacen = it }
    }

    @Synchronized fun cerrar() { runCatching { almacen?.close() }; almacen = null }

    /** Comprueba la entrada y la salida. */
    fun probar() = traducir { conectar(); val p = cuenta.optInt("smtp_puerto", 465); Session.getInstance(propiedades("smtp", p, 465)).getTransport("smtp").use { it.connect(cuenta.texto("smtp"), p, usuario, clave()) } }

    private fun <T> carpeta(nombre: String, escribir: Boolean = false, f: (Folder) -> T): T = synchronized(this) {
        traducir {
            val c = conectar().getFolder(nombre)
            if (!c.exists()) throw ErrorHerramienta("No existe la carpeta «$nombre».")
            c.open(if (escribir) Folder.READ_WRITE else Folder.READ_ONLY)
            try { f(c) } finally { if (c.isOpen) c.close(false) }
        }
    }

    fun carpetas(): List<String> = traducir { conectar().defaultFolder.list("*").filter { it.type and Folder.HOLDS_MESSAGES != 0 }.map { it.fullName }.sortedBy { if (it.equals("INBOX", true)) "" else it.lowercase() } }

    /** Busca la carpeta por su uso (\Trash, \Sent…) y, si el servidor no lo dice, por los nombres habituales. */
    private fun especial(atributo: String, vararg nombres: String): String? {
        val todas = conectar().defaultFolder.list("*")
        return (todas.find { f -> (f as? com.sun.mail.imap.IMAPFolder)?.attributes?.any { it.equals(atributo, true) } == true }
            ?: todas.find { f -> nombres.any { it.equals(f.name, true) } })?.fullName
    }
    private fun papelera() = especial("\\Trash", "Trash", "Papelera", "Deleted Items", "Elementos eliminados", "Deleted")
    private fun enviados() = especial("\\Sent", "Sent", "Enviados", "Sent Items", "Elementos enviados", "Sent Mail")
    private fun borradores() = especial("\\Drafts", "Drafts", "Borradores", "Draft")

    private fun nombre(a: Address?): String = (a as? InternetAddress)?.let { it.personal?.let { p -> "$p <${it.address}>" } ?: it.address } ?: a?.toString().orEmpty()
    private fun lista(a: Array<out Address>?) = a.orEmpty().joinToString(", ", transform = ::nombre)

    /** Los más recientes primero. Solo trae cabeceras, así que es rápido aunque la carpeta sea enorme. */
    fun listar(carpeta: String, busca: String = "", limite: Int = 50, desde: Int = 0): List<JSONObject> = carpeta(carpeta) { c ->
        val ms: List<Message> = if (busca.isBlank()) {
            val fin = c.messageCount - desde
            if (fin < 1) emptyList() else c.getMessages(maxOf(1, fin - limite + 1), fin).toList().asReversed()
        } else c.search(OrTerm(arrayOf(SubjectTerm(busca), FromStringTerm(busca), BodyTerm(busca)))).toList().asReversed().drop(desde).take(limite)
        c.fetch(ms.toTypedArray(), FetchProfile().apply { add(FetchProfile.Item.ENVELOPE); add(FetchProfile.Item.FLAGS); add(UIDFolder.FetchProfileItem.UID); add(FetchProfile.Item.CONTENT_INFO) })
        ms.map { m -> cabecera(m, (c as UIDFolder).getUID(m)).put("carpeta", carpeta) }
    }

    private fun cabecera(m: Message, uid: Long) = JSONObject().put("id", uid.toString()).put("cuenta", cuenta.texto("correo")).put("de", nombre(m.from?.firstOrNull()))
        .put("para", lista(m.getRecipients(Message.RecipientType.TO))).put("asunto", m.subject ?: "(sin asunto)").put("fecha", (m.receivedDate ?: m.sentDate)?.toInstant()?.toString() ?: "")
        .put("leido", m.isSet(Flags.Flag.SEEN)).put("destacado", m.isSet(Flags.Flag.FLAGGED)).put("adjuntos", m.isMimeType("multipart/mixed"))

    private fun mensaje(c: Folder, id: String): Message = (id.toLongOrNull()?.let { (c as UIDFolder).getMessageByUID(it) }) ?: throw ErrorHerramienta("No existe ese mensaje.")

    fun leer(carpeta: String, id: String, marcar: Boolean = true): JSONObject = carpeta(carpeta, marcar) { c ->
        val m = mensaje(c, id)
        val textos = StringBuilder(); val html = StringBuilder(); val adj = JSONArray()
        partes(m) { p ->
            val n = p.fileName?.let { runCatching { MimeUtility.decodeText(it) }.getOrDefault(it) }
            when {
                n != null || Part.ATTACHMENT.equals(p.disposition, true) -> adj.put(JSONObject().put("nombre", n ?: "adjunto").put("bytes", p.size))
                p.isMimeType("text/plain") -> textos.append(contenido(p))
                p.isMimeType("text/html") -> html.append(contenido(p))
            }
        }
        if (marcar) m.setFlag(Flags.Flag.SEEN, true)
        cabecera(m, id.toLong()).put("carpeta", carpeta).put("cc", lista(m.getRecipients(Message.RecipientType.CC))).put("responder_a", lista(m.replyTo))
            .put("message_id", m.getHeader("Message-ID")?.firstOrNull().orEmpty()).put("adjuntos", adj)
            .put("texto", textos.toString().ifBlank { Web.texto(html.toString()) }.trim().take(200_000))
    }

    private fun contenido(p: Part): String = try { p.content as? String ?: p.inputStream.readBytes().decodeToString() } catch (_: java.io.UnsupportedEncodingException) { p.inputStream.readBytes().toString(Charsets.ISO_8859_1) }
    private fun partes(p: Part, f: (Part) -> Unit) {
        if (p.isMimeType("multipart/*")) (p.content as Multipart).let { m -> for (i in 0 until m.count) partes(m.getBodyPart(i), f) }
        else if (p.isMimeType("message/rfc822") && p.fileName == null) partes(p.content as Part, f) else f(p)
    }

    fun adjunto(carpeta: String, id: String, numero: Int, destino: File): File = carpeta(carpeta) { c ->
        var i = 0; var r: File? = null
        partes(mensaje(c, id)) { p ->
            if (p.fileName != null || Part.ATTACHMENT.equals(p.disposition, true)) {
                if (i++ == numero) r = Archivos.libre(destino, runCatching { MimeUtility.decodeText(p.fileName ?: "adjunto") }.getOrDefault("adjunto")).also { f -> f.outputStream().use { p.inputStream.copyTo(it) } }
            }
        }
        r ?: throw ErrorHerramienta("No existe ese adjunto.")
    }

    fun marcar(carpeta: String, id: String, leido: Boolean? = null, destacado: Boolean? = null) = carpeta(carpeta, true) { c ->
        val m = mensaje(c, id)
        leido?.let { m.setFlag(Flags.Flag.SEEN, it) }; destacado?.let { m.setFlag(Flags.Flag.FLAGGED, it) }
    }

    fun mover(carpeta: String, id: String, destino: String) = carpeta(carpeta, true) { c ->
        val d = conectar().getFolder(destino)
        if (!d.exists()) throw ErrorHerramienta("No existe la carpeta «$destino».")
        val m = arrayOf(mensaje(c, id))
        c.copyMessages(m, d)
        c.setFlags(m, Flags(Flags.Flag.DELETED), true)
        (c as com.sun.mail.imap.IMAPFolder).expunge(m)
    }

    /** A la papelera. Si ya está en ella, o la cuenta no tiene, se borra del todo. */
    fun borrar(carpeta: String, id: String) {
        val p = traducir { synchronized(this) { papelera() } }
        if (p != null && p != carpeta) mover(carpeta, id, p)
        else carpeta(carpeta, true) { c -> arrayOf(mensaje(c, id)).let { m -> c.setFlags(m, Flags(Flags.Flag.DELETED), true); (c as com.sun.mail.imap.IMAPFolder).expunge(m) } }
    }

    private fun componer(s: Session, m: JSONObject, adjuntos: List<File>): MimeMessage = MimeMessage(s).apply {
        setFrom(InternetAddress(cuenta.texto("correo"), cuenta.texto("nombre").ifEmpty { null }, "UTF-8"))
        fun dir(k: String, t: Message.RecipientType) { if (m.texto(k).isNotBlank()) setRecipients(t, try { InternetAddress.parse(m.texto(k).replace(';', ',')).onEach { it.validate() } } catch (_: MessagingException) { throw ErrorHerramienta("Hay una dirección que no es válida: ${m.texto(k)}") }) }
        dir("para", Message.RecipientType.TO); dir("cc", Message.RecipientType.CC); dir("cco", Message.RecipientType.BCC)
        setSubject(m.texto("asunto").replace(Regex("[\\r\\n]+"), " "), "UTF-8")
        sentDate = Date()
        m.texto("en_respuesta_a").takeIf { Regex("<[^<>\\s]+>").matches(it) }?.let { setHeader("In-Reply-To", it); setHeader("References", it) }
        if (adjuntos.isEmpty()) setText(m.texto("texto"), "UTF-8") else setContent(MimeMultipart().apply {
            addBodyPart(MimeBodyPart().apply { setText(m.texto("texto"), "UTF-8") })
            adjuntos.forEach { f -> addBodyPart(MimeBodyPart().apply { attachFile(f); fileName = MimeUtility.encodeText(f.name, "UTF-8", null) }) }
        })
        saveChanges()
    }

    fun enviar(m: JSONObject, adjuntos: List<File> = emptyList()): Unit = traducir {
        val puerto = cuenta.optInt("smtp_puerto", 465)
        val s = Session.getInstance(propiedades("smtp", puerto, 465))
        val x = componer(s, m, adjuntos)
        if (x.allRecipients.isNullOrEmpty()) throw ErrorHerramienta("Falta el destinatario.")
        s.getTransport("smtp").use { it.connect(cuenta.texto("smtp"), puerto, usuario, clave()); it.sendMessage(x, x.allRecipients) }
        // Gmail ya lo guarda solo; si lo hiciéramos también, saldría dos veces. Un fallo aquí no es un fallo de envío.
        if ("gmail" !in cuenta.texto("smtp")) runCatching { synchronized(this) { enviados()?.let { guardarEn(it, x, Flags(Flags.Flag.SEEN)) } } }
    }

    fun borrador(m: JSONObject, adjuntos: List<File> = emptyList()): Unit = traducir {
        synchronized(this) {
            val d = borradores() ?: throw ErrorHerramienta("La cuenta no tiene carpeta de borradores.")
            guardarEn(d, componer(Session.getInstance(Properties()), m, adjuntos), Flags(Flags.Flag.DRAFT).apply { add(Flags.Flag.SEEN) })
        }
    }

    private fun guardarEn(c: String, m: MimeMessage, f: Flags) { m.setFlags(f, true); conectar().getFolder(c).appendMessages(arrayOf(m)) }

    companion object {
        private class P(val imap: String, val smtp: String, val puerto: Int)
        private val CONOCIDOS = mapOf(
            "gmail.com" to P("imap.gmail.com", "smtp.gmail.com", 465), "outlook.com" to P("outlook.office365.com", "smtp.office365.com", 587), "hotmail.com" to P("outlook.office365.com", "smtp.office365.com", 587),
            "outlook.es" to P("outlook.office365.com", "smtp.office365.com", 587), "hotmail.es" to P("outlook.office365.com", "smtp.office365.com", 587), "yahoo.es" to P("imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465),
            "yahoo.com" to P("imap.mail.yahoo.com", "smtp.mail.yahoo.com", 465), "icloud.com" to P("imap.mail.me.com", "smtp.mail.me.com", 587), "gmx.es" to P("imap.gmx.com", "mail.gmx.com", 465),
        )
        /** Propone los servidores a partir de la dirección. */
        fun servidores(correo: String): JSONObject = correo.substringAfter('@').lowercase().let { d ->
            val p = CONOCIDOS[d] ?: P("imap.$d", "smtp.$d", 465)
            JSONObject().put("imap", p.imap).put("imap_puerto", 993).put("smtp", p.smtp).put("smtp_puerto", p.puerto)
        }
    }
}

object Archivos {
    fun limpio(n: String): String = n.substringAfterLast('/').substringAfterLast('\\').replace(Regex("[\\x00-\\x1f<>:\"|?*]"), "_").trim(' ', '.').take(120).ifEmpty { "archivo" }

    /** Un archivo que todavía no existe dentro de [carpeta]: «informe.pdf», «informe (2).pdf»… */
    fun libre(carpeta: File, nombre: String): File {
        carpeta.mkdirs()
        val n = limpio(nombre)
        val b = n.substringBeforeLast('.', n); val e = n.drop(b.length)
        return generateSequence(1) { it + 1 }.map { File(carpeta, if (it == 1) n else "$b ($it)$e") }.first { !it.exists() }
    }

    /** El archivo que pide el agente, siempre dentro de [carpeta]. */
    fun de(carpeta: File, nombre: String): File = File(carpeta, limpio(nombre)).takeIf { it.isFile } ?: throw ErrorHerramienta("No existe «$nombre».")
}
