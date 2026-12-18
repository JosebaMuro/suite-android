# Arquitectura

```
Agente externo ── MCP o REST ──> Servidor ──> Nucleo ──> herramientas de cada sección
                  (con clave)                   │
                                                ├─ permisos del agente
                                                ├─ confirmación en el móvil
                                                ├─ registro de actividad
                                                └─ avatar de la sección
```

Todo lo que hace un agente pasa por `Nucleo.ejecutar`. Ninguna sección abre su propio servidor ni se salta los permisos.

## Aplicaciones

| APK | Contenido | Motivo |
| --- | --- | --- |
| Suite | Núcleo, contactos, documentos, proveedores, inventario, facturación, fiscal y nóminas | Comparten base de datos |
| Teléfono | Marcador, llamadas y tonos | Tiene que ser la app de teléfono predeterminada |
| Correo | Versión propia basada en Thunderbird para Android | Código muy grande y con su propio ritmo; irá en otro repositorio |
| Navegador | GeckoView | Ocupa mucho |
| Multimedia | Edición de imagen, audio y vídeo | Ocupa mucho |

Las otras APK registrarán sus herramientas en la Suite mediante un servicio protegido con un permiso `signature`: solo
responderá a apps firmadas con la misma clave.

## Añadir una herramienta

```kotlin
nucleo.registrar(
    Herramienta(
        nombre = "inventario_anadir",           // siempre con el prefijo de la sección
        seccion = Seccion.INVENTARIO,
        descripcion = "Da de alta un artículo.", // es lo que lee el agente
        riesgo = Riesgo.ESCRIBIR,
        esquema = JSONObject("""{"type":"object","properties":{"nombre":{"type":"string"}},"required":["nombre"]}"""),
    ) { datos -> almacen.anadir(datos.getString("nombre")) },
)
```

| Riesgo | Qué cubre | Confirmación |
| --- | --- | --- |
| `LEER` | Consultar | No |
| `ESCRIBIR` | Crear o cambiar dentro de la suite | No |
| `CONFIRMAR` | Llamar, enviar, emitir, presentar o borrar | Siempre, en el móvil |

## Seguridad

- Cada agente tiene su clave y solo se guarda su huella SHA-256. Las secciones empiezan cerradas.
- Contactos, teléfono, correo, facturación, fiscal y nóminas son **sensibles**: solo las ve un agente marcado como
  local. La suite no puede comprobar dónde funciona el modelo, así que esa marca la pone la persona.
- El servidor escucha solo en el propio móvil salvo que se abra a la red. Aun así, rechaza direcciones públicas y páginas web.
- La conexión es HTTP **sin cifrar**. En una red que no sea de confianza, usa una VPN como WireGuard.
- El registro guarda qué agente usó qué herramienta, nunca los datos.

## Avatares

Cada carpeta de `avatares/` es un paquete Muse de 9000-tokens y lleva el nombre de su sección. Para animarla, abre
`avatar.webp` con Infinito Avatares, genera los estados y sustituye la carpeta por el paquete exportado.

| Estado | Cuándo lo envía el núcleo |
| --- | --- |
| `idle` | En reposo |
| `working` | Consultando |
| `making_something` | Creando o cambiando algo |
| `milestone_level_up` | Al terminar un cambio |
