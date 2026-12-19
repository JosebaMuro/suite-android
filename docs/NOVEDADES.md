**Las aplicaciones de Android ya llevan su firma definitiva.** Desde esta versión se actualizan unas encima de otras sin perder datos, y se entienden aunque sean de versiones distintas.

Además, tras una revisión completa:

- **Más rápida.** Buscar entre 10 000 artículos pasa de 50 a unos 5 milisegundos, y emitir una factura habiendo miles, de 19 a 2,5. Las existencias y lo pendiente de cobro se recuerdan hasta que cambian.
- **Las facturas pedidas hablando ya no esperan al modelo.** «Hazle a Ana una factura de dos rejas y mándasela» tardaba cerca de un minuto con la IA del móvil. Ahora se resuelve con reglas fijas y sale bien las cinco veces de cinco en la prueba.
- **Más ligera.** Las aplicaciones pequeñas bajan de 4,2 a 3 MB: cada una lleva solo su avatar y lo que usa.
- El autochequeo hace todas sus comprobaciones a la vez.
- El agente externo encuentra todas las aplicaciones aunque el móvil se acabe de encender y nadie haya abierto Agente.
- En una factura pedida hablando mandan tus palabras: si el modelo se deja una línea o un precio, se recupera.
- Los datos de otra aplicación solo se vuelven a pedir cuando han cambiado.

La Suite es un **ecosistema**: en Android son **12 aplicaciones** que instalas por separado y que trabajan juntas con un agente de IA. En Windows y Linux es un solo programa. Pídele «hazle a Ana una factura de dos rejas y mándasela»: busca el contacto, toma el precio del inventario, te enseña la factura y el correo y, si aceptas, la envía.

## Descargas para Android 12 o posterior

Instala **Agente** y las que te interesen. Para facturar hablando: Agente, Contactos, Facturación y Correo.

| Aplicación | Archivo | Tamaño |
| --- | --- | --- |
| Agente | `Suite-2.0.1-android-Agente.apk` | 14 MB |
| Contactos, Teléfono, Correo, Documentos, Facturación, Inventario, Proveedores, Fiscal y Nóminas | `Suite-2.0.1-android-….apk` | 3 MB cada una |
| Multimedia | `Suite-2.0.1-android-Multimedia.apk` | 5 MB |
| Navegador, con el motor de Firefox | `Suite-2.0.1-android-Navegador.apk` | 100 MB |

## Descargas para el ordenador

| Sistema | Archivo |
| --- | --- |
| Windows 10 y 11 | `Suite-2.0.1-windows-x64.msi`, o el `portable.zip` sin instalar |
| Debian, Ubuntu, Pop!_OS | `Suite-2.0.1-linux-x64.deb` |
| Otras distribuciones de Linux | `Suite-2.0.1-linux-x64-portable.tar.gz` |
| Código fuente | `Suite-2.0.1-codigo-fuente.zip` |

Manuales de usuario y técnico, en PDF y Markdown. `SHA256SUMS.txt` tiene la huella de cada archivo.

## Antes de usarla

- **Si tienes la 2.0.0,** haz una copia de seguridad en Agente y desinstala sus aplicaciones antes de instalar estas: llevaba una firma provisional. Es la última vez.
- Huella SHA-256 de la firma: `AA:E5:3F:73:A2:C5:1D:B4:46:C5:31:D5:6D:BC:96:36:A1:E7:7D:C0:1E:43:A1:EF:4C:06:92:2A:F1:21:81:E0`
- **Si tienes la 1.0.0,** haz una copia en ella y recupérala desde Agente.
- **Las facturas no tienen validez fiscal.** No incluye TicketBAI ni VERI\*FACTU.
- **Las nóminas y los impuestos son borradores** para revisar con tu asesoría.
- **El modelo del móvil es pequeño.** Las facturas pedidas en una frase ya no dependen de él; en lo demás puede equivocarse o preguntar de más. Lee siempre lo que vas a aceptar.
- **Está probado en un emulador, no en un teléfono real.** Gemma 4 E4B, la GPU, la NPU y las cuentas reales de Gmail u Outlook están sin probar.
- Cambian de nombre cuatro grupos de herramientas: las de memoria y rutinas empiezan ahora por `asistente_` en lugar de `contactos_`.
