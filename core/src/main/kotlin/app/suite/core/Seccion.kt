package app.suite.core

/**
 * Las secciones de la suite. [id] da nombre a la carpeta de su avatar (avatares/<id>) y es el
 * prefijo de sus herramientas (contactos_buscar, correo_enviar…).
 *
 * [sensible]: sus datos no deben salir a una IA en la nube. Un agente solo las ve si está marcado
 * como local.
 */
enum class Seccion(val id: String, val titulo: String, val resumen: String, val fase: Int, val sensible: Boolean) {
    /** Aquí viven la conversación, la memoria, las rutinas y los agentes. En Android es la aplicación Agente. */
    ASISTENTE("asistente", "Agente", "Asistente, memoria y rutinas", 1, true),
    CONTACTOS("contactos", "Contactos", "Agenda del teléfono", 1, true),
    TELEFONO("telefono", "Teléfono", "Marcador, llamadas y tonos", 1, true),
    PROVEEDORES("proveedores", "Proveedores", "Fichas, precios y condiciones", 2, false),
    INVENTARIO("inventario", "Inventario", "Existencias y movimientos", 2, false),
    FACTURACION("facturacion", "Facturación", "Presupuestos, facturas y cobros", 2, true),
    CORREO("correo", "Correo", "Bandejas, borradores y envíos", 3, true),
    DOCUMENTOS("documentos", "Documentos", "Word, Excel, PowerPoint y PDF", 3, false),
    FISCAL("fiscal", "Fiscal", "Modelos, plazos y borradores", 4, true),
    NOMINAS("nominas", "Nóminas", "Recibos, altas y bajas", 4, true),
    NAVEGADOR("navegador", "Navegador", "Pestañas, marcadores y lectura", 5, false),
    MULTIMEDIA("multimedia", "Multimedia", "Imagen, audio y vídeo", 5, false),

    /** El panel desde el que se instalan, se abren y se paran los demás programas de la casa. */
    PROYECTOS("proyectos", "Proyectos", "Todos tus programas en un solo panel", 6, false);

    companion object {
        /** Las de trabajo, sin el propio asistente. */
        val deOficina: List<Seccion> by lazy { entries - ASISTENTE }
        fun deId(id: String): Seccion? = entries.find { it.id == id }
    }
}
