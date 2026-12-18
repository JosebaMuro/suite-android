# Fases

| Fase | Contenido | De dónde parte |
| --- | --- | --- |
| **1** | Servidor en la app, gestión de agentes, avatares animados, contactos y teléfono | 9000-tokens |
| **2** | Proveedores, inventario y facturación | facturas-ia, mekari-oficina-ia |
| **3** | Correo y documentos | Thunderbird para Android |
| **4** | Fiscal y nóminas | mekari-oficina-ia |
| **5** | Navegador y multimedia | GeckoView |

## Hecho

- Núcleo, permisos y servidor MCP (sin conectar todavía a la app).
- Motor de IA local y autochequeo de arranque: ver [MOTOR.md](MOTOR.md).

## Decidido

- El correo será una versión propia basada en Thunderbird (Apache 2.0), con otro nombre y otro logo y con la parte de IA en
  un módulo separado para poder incorporar sus actualizaciones.
- El agente prepara; la persona confirma antes de llamar, enviar, emitir, presentar o borrar.
- Office: primero ver, crear y hacer ediciones básicas.

## Pendiente

- **¿Bizkaia o territorio común?** (antes de la fase 2) mekari-oficina-ia usa TicketBAI; en territorio común toca VERI\*FACTU.
- **Pasar la lógica de Mekari a Android** (antes de la fase 2): está en Python. Hay que elegir entre reescribirla en
  Kotlin o ejecutar Python dentro de la app.

## Límites conocidos

- Nóminas e impuestos se preparan como ficheros que sube la persona a la sede correspondiente.
- El envío de TicketBAI de Mekari no se ha probado todavía con el entorno de pruebas de Batuz.
