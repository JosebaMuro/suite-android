**Nuevo en la 2.1: todos los proyectos bajo un mismo panel.** La Suite pasa a ser el instalador y el panel del resto de programas: Agente IA, Infinito, FreeLLMAPI, Diálogo, CodeForge, Efesto, Amo del Calabozo, Artista, Agente Bolsa, LangGraph Chat, Cerebro local, Web Book Archiver, Juegos Reunidos y los demás. En la sección nueva, **Proyectos**, cada uno aparece con su estado, y desde ahí se trae, se abre y se cierra. Cada proyecto sigue siendo su propio programa, en su lenguaje.

- **Un instalador por sistema.** En Windows y Linux, el de siempre. En Android basta con instalar **Proyectos**: desde ella se instalan las demás aplicaciones de la Suite y el resto de programas.
- **Datos sin conexión en volúmenes de 2 GB.** Los archivos `Suite-datos-<sistema>-N.dat` llevan los programas de todos los proyectos. Con ellos se instala todo sin internet; sin ellos, cada proyecto se descarga de GitHub cuando lo pides.
- **Todo se comprueba.** Cada archivo, venga de los volúmenes o de internet, tiene que coincidir con su huella SHA-256 antes de abrirse.
- **El asistente también.** «Descarga Diálogo» o «abre Efesto» funcionan con las herramientas nuevas `proyectos_…`. Abrir, cerrar y borrar esperan a que lo aceptes.
- **Los proyectos privados también figuran**, desde la 2.1.1: Facturas IA, MEKARI Oficina IA, M5StickC Plus2 y cuatro más. Se traen con una clave de GitHub que pueda leerlos y no van en los volúmenes. Cualquier otro se añade en **Proyectos propios**.
- Por qué cada parte está en su lenguaje: [Qué lenguaje conviene en cada plataforma](https://github.com/JosebaMuro/suite-android/blob/main/docs/LENGUAJES.md).

## Datos sin conexión

Descarga todos los de tu sistema, incluido el `-0.dat`. En Windows y Linux déjalos en Descargas; en Android, tráelos desde **Proyectos → Traer volúmenes .dat**. Se suben un rato después que el resto de archivos.

| Sistema | Archivos | Tamaño aproximado |
| --- | --- | --- |
| Android | `Suite-datos-android-0.dat` a `-2.dat` | 3 GB |
| Windows | `Suite-datos-windows-x64-0.dat` a `-4.dat` | 6,5 GB |
| Linux | `Suite-datos-linux-x64-0.dat` a `-3.dat` | 6 GB |

La Suite es un **ecosistema**: en Android son **13 aplicaciones** que instalas por separado y que trabajan juntas con un agente de IA. En Windows y Linux es un solo programa. Pídele «hazle a Ana una factura de dos rejas y mándasela»: busca el contacto, toma el precio del inventario, te enseña la factura y el correo y, si aceptas, la envía.

## Descargas para Android 12 o posterior

Instala **Agente** y las que te interesen. Para facturar hablando: Agente, Contactos, Facturación y Correo.

| Aplicación | Archivo | Tamaño |
| --- | --- | --- |
| Agente, con FreeLLMAPI dentro | `Suite-2.1.1-android-Agente.apk` | 58 MB |
| Contactos, Teléfono, Correo, Documentos, Facturación, Inventario, Proveedores, Fiscal y Nóminas | `Suite-2.1.1-android-….apk` | 3 MB cada una |
| Multimedia | `Suite-2.1.1-android-Multimedia.apk` | 5 MB |
| Proyectos, el panel de todo lo demás | `Suite-2.1.1-android-Proyectos.apk` | 3 MB |
| Navegador, con el motor de Firefox | `Suite-2.1.1-android-Navegador.apk` | 100 MB |

## Descargas para el ordenador

| Sistema | Archivo |
| --- | --- |
| Windows 10 y 11 | `Suite-2.1.1-windows-x64.msi`, o el `portable.zip` sin instalar |
| Debian, Ubuntu, Pop!_OS | `Suite-2.1.1-linux-x64.deb` |
| Otras distribuciones de Linux | `Suite-2.1.1-linux-x64-portable.tar.gz` |
| Código fuente | `Suite-2.1.1-codigo-fuente.zip` |

Manuales de usuario y técnico, en PDF y Markdown. `SHA256SUMS.txt` tiene la huella de cada archivo.

## Antes de usarla

- **Si tienes la 2.0.1, la 2.0.2 o la 2.0.3,** instala estas encima: se actualizan sin perder nada.
- **Si tienes la 2.0.0,** haz una copia de seguridad en Agente y desinstala sus aplicaciones antes de instalar estas: llevaba una firma provisional.
- **Con FreeLLMAPI, lo que preguntas viaja al proveedor que conteste.** Por eso, mientras no enciendas el interruptor, el asistente no ve los contactos, el teléfono, el correo, las facturas, los impuestos ni las nóminas. Si lo enciendes, lo que consulte de ellos sale a esos proveedores, que pueden guardarlo. Para que no salga nada del móvil, usa el modelo de dentro o uno en tu ordenador.
- FreeLLMAPI funciona mientras Agente está abierto o tiene su servidor en marcha, y solo se puede usar desde el propio móvil.
- Huella SHA-256 de la firma: `AA:E5:3F:73:A2:C5:1D:B4:46:C5:31:D5:6D:BC:96:36:A1:E7:7D:C0:1E:43:A1:EF:4C:06:92:2A:F1:21:81:E0`
- **Si tienes la 1.0.0,** haz una copia en ella y recupérala desde Agente.
- **Las facturas no tienen validez fiscal.** No incluye TicketBAI ni VERI\*FACTU.
- **Las nóminas y los impuestos son borradores** para revisar con tu asesoría.
- **El modelo del móvil es pequeño.** Las facturas pedidas en una frase ya no dependen de él; en lo demás puede equivocarse o preguntar de más. Lee siempre lo que vas a aceptar.
- **Proyectos no desinstala.** En Android se hace desde el sistema. En Windows y Linux, lo que instales con un `.msi` o un `.deb` queda fuera de la Suite; el panel solo sabe si está en marcha lo que arrancó él.
- **Los proyectos sin versión publicada** (Científico, Johnny 5, Visita 3D y la ISO) aparecen como «Código»: se abre su página.
- **Está probado en un emulador, no en un teléfono real.** Ahí FreeLLMAPI arranca, crea su cuenta, activa los proveedores sin clave y abre su panel, pero no se ha probado con claves de proveedores de verdad, ni el despertar en móviles de Xiaomi, Huawei u Oppo, que son los que más limitan el arranque de aplicaciones. Gemma 4 E4B, la GPU, la NPU y las cuentas reales de Gmail u Outlook están sin probar.
- Cambian de nombre cuatro grupos de herramientas: las de memoria y rutinas empiezan ahora por `asistente_` en lugar de `contactos_`.
