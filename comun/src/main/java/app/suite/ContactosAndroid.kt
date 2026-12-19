package app.suite

import android.Manifest
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.ContactsContract
import android.provider.ContactsContract.CommonDataKinds.Email
import android.provider.ContactsContract.CommonDataKinds.Event
import android.provider.ContactsContract.CommonDataKinds.Note
import android.provider.ContactsContract.CommonDataKinds.Organization
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.ContactsContract.CommonDataKinds.StructuredName
import android.provider.ContactsContract.CommonDataKinds.StructuredPostal
import android.provider.ContactsContract.CommonDataKinds.Website
import android.provider.ContactsContract.Data
import android.provider.ContactsContract.RawContacts
import app.suite.core.Almacen
import app.suite.core.Contactos
import app.suite.core.ErrorHerramienta
import app.suite.core.Fuente
import org.json.JSONArray
import org.json.JSONObject

/**
 * Los contactos del teléfono. Al cambiar uno solo se tocan los datos que han cambiado, y solo los de su
 * cuenta principal: lo que ponen WhatsApp y otras apps no se modifica nunca.
 */
class ContactosAndroid(private val app: SuiteApp) : Fuente {
    private class Fila(val id: Long, val raw: Long, val mime: String, val v: String, val v2: String, val v3: String, val tipo: Int, val etiqueta: String)

    @Volatile private var memoria: Map<String, JSONObject>? = null
    private var observando = false

    private fun permiso(escribir: Boolean = false) {
        if (!app.tiene(if (escribir) Manifest.permission.WRITE_CONTACTS else Manifest.permission.READ_CONTACTS)) throw ErrorHerramienta("Falta el permiso de contactos. Abre ${app.pieza.titulo} y dalo.")
    }

    /** Leer todos cuesta; se guardan hasta que Android avise de un cambio. */
    @Synchronized
    private fun todos(): Map<String, JSONObject> {
        permiso()
        if (!observando) {
            app.contentResolver.registerContentObserver(ContactsContract.Contacts.CONTENT_URI, true, object : ContentObserver(Handler(Looper.getMainLooper())) { override fun onChange(s: Boolean) { memoria = null; app.suite.almacen.alCambiarLoMio.forEach { it() } } })
            observando = true
        }
        return memoria ?: cargar().also { memoria = it }
    }

    private fun cargar(): Map<String, JSONObject> {
        val r = LinkedHashMap<String, JSONObject>()
        val mimes = arrayOf(StructuredName.CONTENT_ITEM_TYPE, Phone.CONTENT_ITEM_TYPE, Email.CONTENT_ITEM_TYPE, Organization.CONTENT_ITEM_TYPE, StructuredPostal.CONTENT_ITEM_TYPE, Event.CONTENT_ITEM_TYPE, Website.CONTENT_ITEM_TYPE, Note.CONTENT_ITEM_TYPE)
        app.contentResolver.query(Data.CONTENT_URI, arrayOf(Data.CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4, Data.DATA5, Data.STARRED, Data.DISPLAY_NAME_PRIMARY, Data.NAME_RAW_CONTACT_ID, Data.RAW_CONTACT_ID),
            Data.MIMETYPE + " IN (" + mimes.joinToString { "?" } + ")", mimes, Data.CONTACT_ID)?.use { c ->
            while (c.moveToNext()) {
                val o = r.getOrPut(c.getString(0)) { JSONObject().put("id", c.getString(0)).put("favorito", c.getInt(7) == 1).put("nombre", c.getString(8).orEmpty()).put("telefonos", JSONArray()).put("correos", JSONArray()) }
                val v = c.getString(2).orEmpty()
                when (c.getString(1)) {
                    StructuredName.CONTENT_ITEM_TYPE -> if (c.getLong(9) == c.getLong(10)) { val n = listOf(c.getString(3), c.getString(6)).filter { !it.isNullOrBlank() }.joinToString(" "); if (n.isNotEmpty()) o.put("nombre", n).put("apellidos", c.getString(4).orEmpty()) }
                    Phone.CONTENT_ITEM_TYPE -> anadir(o.getJSONArray("telefonos"), Phone.getTypeLabel(app.resources, c.getInt(3), c.getString(4)).toString().lowercase() + ": " + v, Contactos::clave)
                    Email.CONTENT_ITEM_TYPE -> anadir(o.getJSONArray("correos"), v, String::lowercase)
                    Organization.CONTENT_ITEM_TYPE -> { if (v.isNotEmpty()) o.put("empresa", v); c.getString(5)?.let { o.put("cargo", it) } }
                    StructuredPostal.CONTENT_ITEM_TYPE -> if (v.isNotEmpty()) o.put("direccion", v)
                    Event.CONTENT_ITEM_TYPE -> if (c.getInt(3) == Event.TYPE_BIRTHDAY) Regex("(\\d{4}|-)-(\\d\\d)-(\\d\\d)").find(v)?.destructured?.let { (a, m, d) -> o.put("cumple", "${if (a == "-") "1900" else a}-$m-$d") }
                    Website.CONTENT_ITEM_TYPE -> o.put("web", v)
                    Note.CONTENT_ITEM_TYPE -> if (v.isNotBlank()) o.put("nota", v)
                }
            }
        }
        return r
    }

    private fun anadir(a: JSONArray, v: String, clave: (String) -> String) { if ((0 until a.length()).none { clave(a.getString(it)) == clave(v) }) a.put(v) }

    /** El mismo objeto mientras Android no avise de un cambio: así la búsqueda no se rehace en cada tecla. */
    override val marca: Any? get() = runCatching { todos() }.getOrNull()
    override fun listar(): List<JSONObject> = todos().values.map(Almacen::copia)
    override fun leer(id: String): JSONObject? = todos()[id]?.let(Almacen::copia)

    private fun filas(raw: Long): List<Fila> {
        val r = ArrayList<Fila>()
        app.contentResolver.query(Data.CONTENT_URI, arrayOf(Data._ID, Data.RAW_CONTACT_ID, Data.MIMETYPE, Data.DATA1, Data.DATA2, Data.DATA3, Data.DATA4), Data.RAW_CONTACT_ID + "=?", arrayOf("$raw"), null)?.use { c ->
            while (c.moveToNext()) r += Fila(c.getLong(0), c.getLong(1), c.getString(2), c.getString(3).orEmpty(), c.getString(4).orEmpty(), c.getString(6).orEmpty(), c.getInt(4), c.getString(5).orEmpty())
        }
        return r
    }

    /** La cuenta donde se guarda: la de Google si hay; nunca la de una app de mensajería. */
    private fun principal(contacto: String): Long {
        var mejor = -1L; var nota = 0
        app.contentResolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts._ID, RawContacts.ACCOUNT_TYPE), RawContacts.CONTACT_ID + "=? AND " + RawContacts.DELETED + "=0", arrayOf(contacto), null)?.use { c ->
            while (c.moveToNext()) {
                val t = c.getString(1)?.lowercase()
                val n = when { t == "com.google" -> 3; t == null || listOf("phone", "local", "device", "contact", "xiaomi", "huawei", "exchange").any { it in t } && "whatsapp" !in t -> 2; listOf("whatsapp", "telegram", "signal", "messenger", "viber", "skype").any { it in t } -> 0; else -> 1 }
                if (n > nota) { nota = n; mejor = c.getLong(0) }
            }
        }
        if (mejor < 0) throw ErrorHerramienta("Ese contacto lo lleva otra app y no se puede cambiar desde aquí.")
        return mejor
    }

    /** La cuenta de Google que más contactos tiene, o la del propio teléfono. */
    private fun cuentaNueva(): Pair<String?, String?> {
        val n = HashMap<String, Int>()
        app.contentResolver.query(RawContacts.CONTENT_URI, arrayOf(RawContacts.ACCOUNT_NAME), RawContacts.ACCOUNT_TYPE + "='com.google' AND " + RawContacts.DELETED + "=0", null, null)?.use { c -> while (c.moveToNext()) c.getString(0)?.let { n.merge(it, 1, Int::plus) } }
        return n.maxByOrNull { it.value }?.let { it.key to "com.google" } ?: (null to null)
    }

    override fun guardar(ficha: JSONObject): String {
        permiso(true)
        val id = ficha.optString("id")
        val ops = ArrayList<ContentProviderOperation>()
        val previas: List<Fila>
        val raw: Long?
        val antes: JSONObject
        if (id.isEmpty()) {
            val (n, t) = cuentaNueva()
            ops += ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_NAME, n).withValue(RawContacts.ACCOUNT_TYPE, t).build()
            previas = emptyList(); raw = null; antes = JSONObject()
        } else {
            antes = leer(id) ?: throw ErrorHerramienta("Ese contacto ya no existe.")
            raw = principal(id); previas = filas(raw)
        }
        fun nueva(mime: String, vararg v: Pair<String, Any?>) { ops += ContentProviderOperation.newInsert(Data.CONTENT_URI).apply { if (raw == null) withValueBackReference(Data.RAW_CONTACT_ID, 0) else withValue(Data.RAW_CONTACT_ID, raw); withValue(Data.MIMETYPE, mime); v.forEach { withValue(it.first, it.second) } }.build() }
        fun uri(f: Fila) = ContentUris.withAppendedId(Data.CONTENT_URI, f.id)
        fun t(o: JSONObject, k: String) = o.optString(k).trim()
        fun l(o: JSONObject, k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty()

        /** Una sola fila por tipo: se cambia, se crea o se quita. */
        fun unica(mime: String, claves: List<String>, vararg v: Pair<String, Any?>, filtro: (Fila) -> Boolean = { true }) {
            if (claves.all { t(antes, it) == t(ficha, it) }) return
            val f = previas.find { it.mime == mime && filtro(it) }
            if (claves.all { t(ficha, it).isEmpty() }) { if (f != null) ops += ContentProviderOperation.newDelete(uri(f)).build() }
            else if (f == null) nueva(mime, *v) else ops += ContentProviderOperation.newUpdate(uri(f)).apply { v.forEach { withValue(it.first, it.second) } }.build()
        }
        unica(StructuredName.CONTENT_ITEM_TYPE, listOf("nombre", "apellidos"), StructuredName.GIVEN_NAME to t(ficha, "nombre"), StructuredName.MIDDLE_NAME to null, StructuredName.FAMILY_NAME to t(ficha, "apellidos").ifEmpty { null })
        unica(Organization.CONTENT_ITEM_TYPE, listOf("empresa", "cargo"), Organization.COMPANY to t(ficha, "empresa"), Organization.TITLE to t(ficha, "cargo"))
        unica(StructuredPostal.CONTENT_ITEM_TYPE, listOf("direccion"), StructuredPostal.FORMATTED_ADDRESS to t(ficha, "direccion"))
        unica(Event.CONTENT_ITEM_TYPE, listOf("cumple"), Event.START_DATE to t(ficha, "cumple"), Event.TYPE to Event.TYPE_BIRTHDAY) { it.tipo == Event.TYPE_BIRTHDAY }
        unica(Website.CONTENT_ITEM_TYPE, listOf("web"), Website.URL to t(ficha, "web"))
        unica(Note.CONTENT_ITEM_TYPE, listOf("nota"), Note.NOTE to t(ficha, "nota"))

        fun varias(campo: String, mime: String, clave: (String) -> String, crear: (String) -> Unit) {
            val quiere = l(ficha, campo).map(clave).toSet(); val habia = l(antes, campo).associateBy(clave)
            previas.filter { it.mime == mime && clave(it.v) !in quiere }.forEach { ops += ContentProviderOperation.newDelete(uri(it)).build() }
            l(ficha, campo).forEach { x ->
                val k = clave(x)
                if (k !in habia) crear(x)
                // Mismo número con otra etiqueta o escrito de otra forma: se cambia en su sitio.
                else if (mime == Phone.CONTENT_ITEM_TYPE && habia[k] != x) previas.find { it.mime == mime && clave(it.v) == k }?.let { f -> val (e, n) = Contactos.partes(x); val (ti, la) = tipo(e); ops += ContentProviderOperation.newUpdate(uri(f)).withValue(Phone.NUMBER, n).withValue(Phone.TYPE, ti).withValue(Phone.LABEL, la).build() }
            }
        }
        varias("telefonos", Phone.CONTENT_ITEM_TYPE, Contactos::clave) { x -> val (e, n) = Contactos.partes(x); val (ti, la) = tipo(e); nueva(Phone.CONTENT_ITEM_TYPE, Phone.NUMBER to n, Phone.TYPE to ti, Phone.LABEL to la) }
        varias("correos", Email.CONTENT_ITEM_TYPE, { Contactos.partes(it).second.lowercase() }) { x -> nueva(Email.CONTENT_ITEM_TYPE, Email.ADDRESS to Contactos.partes(x).second, Email.TYPE to Email.TYPE_OTHER) }

        val r = if (ops.isEmpty()) emptyArray() else try { app.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops) } catch (e: Exception) { throw ErrorHerramienta("El teléfono no ha dejado guardar el contacto: ${e.message}") }
        val nuevoId = if (id.isNotEmpty()) id else app.contentResolver.query(r[0].uri!!, arrayOf(RawContacts.CONTACT_ID), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: throw ErrorHerramienta("No se ha podido guardar el contacto.")
        if (ficha.optBoolean("favorito") != antes.optBoolean("favorito")) app.contentResolver.update(ContactsContract.Contacts.CONTENT_URI, android.content.ContentValues().apply { put(ContactsContract.Contacts.STARRED, if (ficha.optBoolean("favorito")) 1 else 0) }, ContactsContract.Contacts._ID + "=?", arrayOf(nuevoId))
        memoria = null
        app.suite.almacen.alCambiarLoMio.forEach { it() }
        return nuevoId
    }

    private fun tipo(e: String): Pair<Int, String?> = when (e.lowercase()) {
        "", "móvil", "movil", "mobile" -> Phone.TYPE_MOBILE to null; "casa", "home" -> Phone.TYPE_HOME to null; "trabajo", "work" -> Phone.TYPE_WORK to null
        "principal", "main" -> Phone.TYPE_MAIN to null; "otro", "other" -> Phone.TYPE_OTHER to null; else -> Phone.TYPE_CUSTOM to e
    }

    override fun borrar(id: String): Boolean {
        permiso(true)
        val u = ContactsContract.Contacts.getLookupUri(app.contentResolver, ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id.toLongOrNull() ?: return false)) ?: return false
        return (app.contentResolver.delete(u, null, null) > 0).also { memoria = null; app.suite.almacen.alCambiarLoMio.forEach { f -> f() } }
    }
}
