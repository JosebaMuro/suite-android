**Nuevo en la 2.0.3: tú decides si FreeLLMAPI ve tus datos.** En **Ajustes → Asistente → FreeLLMAPI incluido** hay un interruptor, **Dejar que vea también los datos personales y fiscales**. Viene apagado. Al encenderlo, un aviso explica adónde van esos datos y solo se activa si pulsas **Permitir**. Con él, el asistente puede hacer con FreeLLMAPI el trabajo completo: buscar un contacto, prepararle la factura y mandársela por correo.

**Agente ya lleva FreeLLMAPI dentro.** No hay que instalar nada más ni crear ninguna cuenta: en **Ajustes → Asistente → FreeLLMAPI incluido** el asistente empieza a contestar con los proveedores que no piden clave, que FreeLLMAPI activa él solo. Para tener más cupo y mejores modelos, pulsa **Abrir el panel** y pega la clave gratuita de los que quieras.

Además:

- **El modelo se descarga también con datos móviles.** Antes solo avanzaba con wifi. Ahora, si no estás en una wifi sin límite, te dice cuánto ocupa y eliges entre descargarlo ya o esperar. Una descarga que está esperando wifi se puede pasar a datos con un botón.
- **Agente despierta a las aplicaciones que no contestan.** Si el móvil ha parado Contactos, Facturación o cualquier otra, Agente la pone en marcha y sigue con el trabajo, en lugar de pedirte que la abras. Si el móvil no deja arrancarla en segundo plano, la abre un instante sin enseñar nada. Lo mismo hacen las demás aplicaciones entre ellas.
- Agente pasa de 14 a unos 58 MB, por Node y el servidor de FreeLLMAPI.

La Suite es un **ecosistema**: en Android son **12 aplicaciones** que instalas por separado y que trabajan juntas con un agente de IA. En Windows y Linux es un solo programa. Pídele «hazle a Ana una factura de dos rejas y mándasela»: busca el contacto, toma el precio del inventario, te enseña la factura y el correo y, si aceptas, la envía.

## Descargas para Android 12 o posterior

Instala **Agente** y las que te interesen. Para facturar hablando: Agente, Contactos, Facturación y Correo.

| Aplicación | Archivo | Tamaño |
| --- | --- | --- |
| Agente, con FreeLLMAPI dentro | `Suite-2.0.3-android-Agente.apk` | 58 MB |
| Contactos, Teléfono, Correo, Documentos, Facturación, Inventario, Proveedores, Fiscal y Nóminas | `Suite-2.0.3-android-….apk` | 3 MB cada una |
| Multimedia | `Suite-2.0.3-android-Multimedia.apk` | 5 MB |
| Navegador, con el motor de Firefox | `Suite-2.0.3-android-Navegador.apk` | 100 MB |

## Descargas para el ordenador

| Sistema | Archivo |
| --- | --- |
| Windows 10 y 11 | `Suite-2.0.3-windows-x64.msi`, o el `portable.zip` sin instalar |
| Debian, Ubuntu, Pop!_OS | `Suite-2.0.3-linux-x64.deb` |
| Otras distribuciones de Linux | `Suite-2.0.3-linux-x64-portable.tar.gz` |
| Código fuente | `Suite-2.0.3-codigo-fuente.zip` |

Manuales de usuario y técnico, en PDF y Markdown. `SHA256SUMS.txt` tiene la huella de cada archivo.

## Antes de usarla

- **Si tienes la 2.0.1 o la 2.0.2,** instala estas encima: se actualizan sin perder nada.
- **Si tienes la 2.0.0,** haz una copia de seguridad en Agente y desinstala sus aplicaciones antes de instalar estas: llevaba una firma provisional.
- **Con FreeLLMAPI, lo que preguntas viaja al proveedor que conteste.** Por eso, mientras no enciendas el interruptor, el asistente no ve los contactos, el teléfono, el correo, las facturas, los impuestos ni las nóminas. Si lo enciendes, lo que consulte de ellos sale a esos proveedores, que pueden guardarlo. Para que no salga nada del móvil, usa el modelo de dentro o uno en tu ordenador.
- FreeLLMAPI funciona mientras Agente está abierto o tiene su servidor en marcha, y solo se puede usar desde el propio móvil.
- Huella SHA-256 de la firma: `AA:E5:3F:73:A2:C5:1D:B4:46:C5:31:D5:6D:BC:96:36:A1:E7:7D:C0:1E:43:A1:EF:4C:06:92:2A:F1:21:81:E0`
- **Si tienes la 1.0.0,** haz una copia en ella y recupérala desde Agente.
- **Las facturas no tienen validez fiscal.** No incluye TicketBAI ni VERI\*FACTU.
- **Las nóminas y los impuestos son borradores** para revisar con tu asesoría.
- **El modelo del móvil es pequeño.** Las facturas pedidas en una frase ya no dependen de él; en lo demás puede equivocarse o preguntar de más. Lee siempre lo que vas a aceptar.
- **Está probado en un emulador, no en un teléfono real.** Ahí FreeLLMAPI arranca, crea su cuenta, activa los proveedores sin clave y abre su panel, pero no se ha probado con claves de proveedores de verdad, ni el despertar en móviles de Xiaomi, Huawei u Oppo, que son los que más limitan el arranque de aplicaciones. Gemma 4 E4B, la GPU, la NPU y las cuentas reales de Gmail u Outlook están sin probar.
- Cambian de nombre cuatro grupos de herramientas: las de memoria y rutinas empiezan ahora por `asistente_` en lugar de `contactos_`.
