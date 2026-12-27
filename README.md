# Suite

Un ecosistema de aplicaciones de oficina que un agente de IA puede usar por ti. En **Android** son 13 aplicaciones sueltas: instalas las que te interesen y se entienden entre ellas. En **Windows y Linux**, un solo programa. Desde la 2.1 es también el **panel de todos los demás proyectos**: los instala, los abre y los cierra, con o sin conexión.

> «Hazle a Ana una factura de dos rejas y mándasela.»
>
> Busca el contacto, toma el precio del inventario, prepara la factura, te enseña todo y, cuando aceptas, la envía por correo.

Trae su propio asistente, y tu agente puede usar las mismas herramientas por **MCP**.

![Los avatares de las secciones](docs/avatares.png)

**[Descargar la última versión](https://github.com/JosebaMuro/suite-android/releases/latest)**

| | |
| --- | --- |
| ![Agente en el móvil](docs/img/movil-inicio.png) | ![Una factura antes de mandarla](docs/img/movil-factura.png) |

![Cuatro de las aplicaciones](docs/img/movil-apps.png)

## Qué hace

- **Asistente y secretaría:** agenda, huecos libres, avisos, memoria y rutinas diarias. Con un modelo dentro del móvil, el FreeLLMAPI que Agente lleva incluido, Ollama o cualquier servidor compatible con OpenAI.
- **Cerca de cien herramientas para agentes**, con permisos por sección. Llamar, enviar, emitir y borrar esperan siempre a que lo aceptes en pantalla.
- **Contactos, citas y tareas**, marcador y tonos.
- **Correo** con varias cuentas (IMAP y SMTP).
- **Word, Excel, PowerPoint y PDF:** crear, leer y ediciones básicas.
- **Proveedores, inventario, presupuestos, albaranes, facturas internas, impuestos y nóminas.**
- **Navegador** con el motor de Firefox en Android, y **edición** de imagen, audio y vídeo.
- **Proyectos:** un panel con Agente IA, Infinito, FreeLLMAPI, Diálogo, CodeForge, Efesto, Amo del Calabozo, Artista y los demás. Se instalan sin conexión desde volúmenes `.dat` de 2 GB, o se descargan de GitHub.

Tus datos están en tu equipo. Los sensibles no se enseñan a una IA en la nube.

> Las facturas no tienen validez fiscal: no incluye TicketBAI ni VERI\*FACTU. Las nóminas y los impuestos son borradores para revisar.

## Documentación

- [Manual de usuario](docs/MANUAL_USUARIO.md)
- [Manual técnico](docs/MANUAL_TECNICO.md)
- [Herramientas para agentes](docs/HERRAMIENTAS.md)
- [Qué lenguaje conviene en cada plataforma](docs/LENGUAJES.md)

## Compilar

```bash
./gradlew :core:test           # pruebas; basta con JDK 17
./gradlew :escritorio:run      # versión de escritorio
./gradlew :app:assembleRelease # los 13 APK; necesita el SDK de Android
```

Los detalles, incluida la clave de firma, están en el [manual técnico](docs/MANUAL_TECNICO.md#17-compilar).

## Licencia

[MIT](LICENSE). Incluye o usa GeckoView (MPL 2.0), LiteRT-LM, Media3 y Compose (Apache 2.0) y JavaMail (CDDL 1.1 o GPL 2 con excepción de Classpath). Los avatares son originales, en el formato de [9000-tokens](https://github.com/JosebaMuro/9000-tokens).
