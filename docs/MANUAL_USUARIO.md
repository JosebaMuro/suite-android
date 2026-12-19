# Suite: manual de usuario

Versión 1.0.0, para Android, Windows y Linux.

La Suite reúne en una sola aplicación la agenda, el teléfono, el correo, los documentos, la gestión de un negocio pequeño, un navegador y un editor multimedia. Encima de todo hay un **asistente de IA** que trabaja con tus datos y hace de secretaría, y una puerta para que entre **tu propio agente de IA**.

## Contenido

1. [Instalar](#1-instalar)
2. [La primera vez](#2-la-primera-vez)
3. [El asistente](#3-el-asistente)
4. [Contactos, citas y tareas](#4-contactos-citas-y-tareas)
5. [Teléfono](#5-teléfono)
6. [Correo](#6-correo)
7. [Documentos](#7-documentos)
8. [Proveedores](#8-proveedores)
9. [Inventario](#9-inventario)
10. [Facturación](#10-facturación)
11. [Fiscal](#11-fiscal)
12. [Nóminas](#12-nóminas)
13. [Navegador](#13-navegador)
14. [Multimedia](#14-multimedia)
15. [Conectar un agente de fuera](#15-conectar-un-agente-de-fuera)
16. [Copias de seguridad](#16-copias-de-seguridad)
17. [Privacidad](#17-privacidad)
18. [Problemas frecuentes](#18-problemas-frecuentes)

## 1. Instalar

Descarga los archivos desde la página de [versiones](https://github.com/JosebaMuro/suite-android/releases).

### Android

Necesitas Android 12 o posterior y un móvil de 64 bits. Para usar la IA dentro del móvil, además, al menos 5 GB de memoria y 4 GB libres.

1. Descarga en el móvil `Suite-1.0.0-android-arm64.apk` y ábrelo.
2. Si Android pregunta, permite instalar aplicaciones desde el navegador.
3. Abre **Suite**.

### Windows

Windows 10 u 11 de 64 bits. No hace falta instalar Java.

- **Con instalador:** abre `Suite-1.0.0-windows-x64.msi`. Se instala solo para tu usuario y no pide permisos de administrador. Como el programa no está firmado con un certificado comercial, Windows puede avisar: pulsa **Más información** y **Ejecutar de todas formas**.
- **Sin instalar:** descomprime `Suite-1.0.0-windows-x64-portable.zip` y abre `Suite.exe`.

### Linux

Distribuciones de 64 bits con entorno gráfico.

- **Debian, Ubuntu, Pop!_OS y similares:** `sudo apt install ./Suite-1.0.0-linux-x64.deb`
- **Otras:** descomprime `Suite-1.0.0-linux-x64-portable.tar.gz` y abre `Suite/bin/Suite`.

Para editar audio y vídeo en el ordenador hace falta **ffmpeg**: `winget install ffmpeg` en Windows o `sudo apt install ffmpeg` en Linux.

### Comprobar la descarga

`SHA256SUMS.txt` contiene la huella de cada archivo. En Linux, `sha256sum -c SHA256SUMS.txt --ignore-missing`; en Windows, `Get-FileHash archivo`.

## 2. La primera vez

![Inicio en el móvil](img/movil-inicio.png) ![Inicio en el ordenador](img/pc-inicio.png)

Al abrir la Suite verás el **autochequeo**, que comprueba en un momento que todo está en orden. Si no hay fallos, continúa solo. Si algo falla, te dice qué es y puedes copiar el informe.

| Comprobación | Qué mira |
| --- | --- |
| Archivos de la app | Que no falte nada de la instalación |
| Almacenamiento | Que se pueda guardar y quede espacio |
| Base de datos | Que los datos estén íntegros y nadie haya cambiado un documento ya emitido |
| Servidor para agentes | Que responde y que rechaza claves falsas |
| Móvil o Equipo | Memoria, temperatura y batería en el móvil; núcleos y ffmpeg en el ordenador |
| Arranque anterior (Android) | Si el modelo de IA falló la última vez, ajusta su configuración |
| Modelo local (Android) | Que el modelo descargado esté completo |

Después llegas al **inicio**. Arriba está el día de hoy, con tus citas, tareas, cumpleaños y avisos: facturas sin cobrar, artículos por reponer y plazos de impuestos. Debajo, las secciones. En un ordenador o una tableta ancha, las secciones van en una columna a la izquierda.

Cada sección tiene su **avatar**, que te cuenta lo que pasa: parpadea en reposo, mira hacia arriba mientras la IA consulta algo, se concentra mientras crea o cambia algo y celebra cuando termina. Si has desactivado las animaciones de Android, se queda quieto.

Conviene empezar por dos cosas en **Ajustes**:

1. **Tu empresa:** nombre, NIF, dirección, IBAN y Hacienda (territorio común o Bizkaia). Salen en facturas, nóminas e impuestos.
2. **Asistente:** qué modelo de IA va a usar. Se explica a continuación.

## 3. El asistente

![Conversación con el asistente](img/asistente.png)

Escríbele en el inicio o en **Asistente**, o pulsa **Dictar** en el móvil. Algunos ejemplos:

- «¿Qué tengo hoy?»
- «Búscame un hueco de una hora el martes y pon una cita con Marta»
- «¿Qué facturas están sin cobrar?»
- «Prepara un borrador a Ane diciéndole que la obra termina el viernes»
- «¿Qué proveedor tiene más barata la chapa galvanizada?»
- «Recuerda que a Marta se la llama por la tarde»

### Lo que te pregunta antes

![Una confirmación](img/movil-confirmar.png)

Puede consultar, crear y cambiar cosas por su cuenta. Pero antes de **llamar, enviar, emitir, procesar nóminas o borrar** te enseña exactamente lo que va a hacer y espera a que pulses **Aceptar**. Si no contestas en dos minutos, no lo hace.

### Elegir el modelo

![Elegir el modelo](img/movil-modelo.png)

En **Ajustes → Asistente**:

| Opción | Dónde funciona | Ve tus datos sensibles |
| --- | --- | --- |
| **Dentro del móvil** (solo Android) | En el propio móvil, sin internet | Sí, porque no salen de él |
| **FreeLLMAPI** | En internet, con los planes gratuitos de varios proveedores | No |
| **Ollama u otro servidor tuyo** | En tu ordenador | Sí, si marcas «El modelo funciona en mis equipos» |

**Dentro del móvil.** Pulsa **Descargar** en el modelo recomendado: Gemma 4 E2B (2,5 GB) o E4B (3,5 GB, para móviles con mucha memoria). La descarga solo avanza con Wi-Fi y continúa aunque cierres la app. También puedes importar un archivo `.litertlm`. Al terminar, pulsa **Medir la velocidad**: prueba la GPU y la CPU y se queda con la más rápida. Son modelos pequeños: van bien para consultas sencillas, pero se equivocan más que los grandes en encargos con varios pasos.

**FreeLLMAPI.** Necesitas la aplicación [FreeLLMAPI para Android](https://github.com/JosebaMuro/Freellmapi-apk) o el programa en tu ordenador, en marcha y con alguna clave de proveedor. Copia su clave unificada en **Clave** y pulsa **Probar y ver modelos**. No hay que cambiar la dirección si está en el mismo equipo. Para usar desde el móvil el que tienes en el ordenador, escribe `http://IP-DEL-ORDENADOR:3001/v1`.

**Ollama.** Pulsa **Ollama** y después **Probar y ver modelos** para elegir uno. Desde el móvil, cambia `127.0.0.1` por la dirección de tu ordenador.

> **Datos sensibles** son los de contactos, teléfono, correo, facturación, fiscal y nóminas. Con un modelo de internet, el asistente ni siquiera sabe que esas secciones existen: solo trabaja con proveedores, inventario, documentos, navegador y multimedia. No marques «El modelo funciona en mis equipos» si usas FreeLLMAPI.

### Memoria

Le puedes decir «recuerda que…» o escribir notas tú en **Asistente → Memoria**. Tiene en cuenta las que vienen al caso en cada pregunta. Ahí mismo puedes hacer que olvide cualquiera.

### Rutinas

Encargos que hace solo a una hora. Para empezar, pulsa **Asistente → Rutinas → Crear un resumen cada mañana**. Cuando termina, te avisa y guarda el resultado en la misma pantalla.

Como nadie lo está mirando, en una rutina solo puede leer y preparar: un borrador de correo sí, enviarlo no. Las rutinas se hacen con la Suite abierta. En Android funcionan también en segundo plano si enciendes el servidor de agentes.

### Voz

En Android, pulsa **Voz: no** en la pantalla del asistente para que lea las respuestas en voz alta.

## 4. Contactos, citas y tareas

### Contactos

![Contactos](img/pc-contactos.png)

En **Android** son los del teléfono: lo que añadas o cambies aquí aparece también en la agenda, en WhatsApp y al recibir llamadas. Los nuevos se guardan en la cuenta de Google que más contactos tiene; si no hay ninguna, en el propio teléfono. En **Windows y Linux** la Suite lleva su propia agenda.

- **Buscar:** por nombre, teléfono, empresa o cualquier otro dato, sin importar las tildes.
- **Teléfonos y correos:** uno por línea. Puedes poner delante de qué tipo es: `móvil: 600 111 222`.
- **Desde la ficha:** llamar, mandar un SMS o un WhatsApp, escribir un correo o poner una cita.
- **Duplicados:** encuentra fichas que comparten teléfono, correo o nombre, y las une sin perder datos.
- **Importar y exportar:** en formato vCard (`.vcf`), que entienden todas las agendas. Sirve para pasar los contactos del móvil al ordenador.

Si un contacto viene solo de WhatsApp u otra app de mensajes, Android no deja cambiarlo desde aquí.

### Citas

Con fecha, hora, duración, lugar y con quién. Te avisa 15 minutos antes, o los que indiques. En Android el aviso llega aunque la app esté cerrada, si bien el sistema puede retrasarlo unos minutos para ahorrar batería. En el ordenador, la Suite tiene que estar abierta.

### Tareas

Con fecha, hora de aviso y prioridad. Las atrasadas siguen en el inicio hasta que las marques como hechas.

## 5. Teléfono

![Marcador](img/movil-telefono.png)

Solo en Android.

- **Marcador:** escribe el número o el nombre con las teclas. Por ejemplo, 262 encuentra a «Ana».
- **Recientes:** llamadas hechas, recibidas y perdidas. Toca una para volver a llamar.
- **Tonos y ajustes:** tono de llamada, de avisos y de alarmas; un tono propio para cada contacto; volúmenes; sonido o vibración. Para cambiar los tonos, Android pide activar «Permitir modificar ajustes».

La llamada se atiende en la pantalla de siempre de tu móvil: la Suite marca, pero no sustituye a la app de teléfono. Los códigos con `*` y `#` se quedan escritos para que los confirmes tú, porque pueden cambiar ajustes de la línea.

## 6. Correo

Un gestor de correo con varias cuentas y una bandeja que las junta todas.

### Añadir una cuenta

1. Escribe la dirección. La Suite propone los servidores.
2. Escribe la contraseña. **Gmail, Outlook y Yahoo no aceptan la normal:** hay que crear una *contraseña de aplicación* en la web de la cuenta, con la verificación en dos pasos activada. Algunas cuentas de empresa de Microsoft no lo permiten y no se pueden usar.
3. Pulsa **Comprobar y guardar**. Si algo no cuadra, pulsa **Ver servidores** y copia los datos que dé tu proveedor.

### Usarlo

Puedes leer, responder, responder a todos, reenviar, adjuntar, destacar, mover entre carpetas, buscar en el servidor, guardar borradores y borrar, que lleva a la papelera. Los adjuntos se guardan en **Documentos**.

Los mensajes se enseñan como texto, sin imágenes ni formato. Así se leen rápido y los remitentes no pueden saber cuándo los abres. La Suite no avisa de correos nuevos: pulsa **Actualizar**, o pide una rutina que los resuma. La conexión va siempre cifrada; si un servidor no lo admite, no se conecta.

## 7. Documentos

Guarda y edita archivos en la carpeta Documentos de la Suite.

| Tipo | Qué puedes hacer |
| --- | --- |
| Word (`.docx`) | Crear, leer, cambiar el texto de un párrafo, añadir párrafos, títulos y listas, y pasar a PDF |
| Excel (`.xlsx`) | Crear, ver las hojas, cambiar celdas y usar fórmulas |
| PowerPoint (`.pptx`) | Crear, leer, cambiar los textos y pasarlos a PDF |
| PDF | Crear desde los demás; verlos con otra app |
| Texto, Markdown y CSV | Crear, editar y pasar a PDF |

- **Word:** toca un párrafo para cambiarlo. Lo que no toques conserva su formato, sus tablas y sus imágenes. En el párrafo que cambies, todo el texto toma el formato del principio.
- **Excel:** toca una celda, escribe arriba y pulsa **Poner**. Las fórmulas empiezan por `=` y admiten `+ - * / ^ & %`, comparaciones, rangos, otras hojas y estas funciones: SUMA, PROMEDIO, MIN, MAX, CONTAR, CONTARA, SI, REDONDEAR, ABS, Y, O y NO. Si un archivo usa otras, se conservan y se ve el último resultado que guardó Excel. Se muestran hasta 500 filas y 52 columnas.

Para maquetar a fondo, usa Word o LibreOffice: pulsa **Abrir con otra app**.

En el ordenador los archivos están en `Suite/documentos`, dentro de tu carpeta de usuario. En Android, usa **Traer archivo** y **Guardar o compartir**.

## 8. Proveedores

Tres listas:

- **Proveedores:** datos fiscales, contacto, IBAN, condiciones de pago y plazo de entrega. El NIF y el IBAN se comprueban al guardar.
- **Facturas recibidas:** las compras y gastos. De aquí salen el IVA soportado y las retenciones de la sección Fiscal. Elige bien la categoría: «Alquiler» va al modelo 115 y las demás con retención, al 110 o 111.
- **Precios:** lo que te cobra cada proveedor por un artículo. Al abrir el artículo en Inventario los verás comparados, del más barato al más caro.

## 9. Inventario

- **Artículos:** nombre, código, coste, precio de venta, IVA, existencias mínimas y ubicación.
- **Por reponer:** los que están por debajo de su mínimo.
- **Movimientos:** todo lo que ha entrado y salido.

Abre un artículo para ver cuánto hay y anotar una **Entrada** o una **Salida**. Los albaranes y las facturas directas descuentan solos. Los movimientos no se borran: si te equivocas, anota el contrario.

## 10. Facturación

![Facturación](img/pc-facturacion.png)

> **Importante.** Las facturas de la Suite son para tu gestión interna y **no tienen validez fiscal**: el PDF lo dice arriba. En España, los programas que emiten facturas tienen que estar adaptados a TicketBAI (País Vasco) o a VERI\*FACTU (territorio común), y la Suite no lo está. Emite la factura oficial con un programa adaptado. Los presupuestos y los albaranes sí puedes usarlos tal cual.

### De un presupuesto a un cobro

1. Añade el **cliente**.
2. Crea un **documento de venta**: presupuesto, albarán o factura. Añade líneas libres o del inventario.
3. Pulsa **Emitir**. Recibe su número (`P-2026-0001`) y ya no se puede cambiar.
4. Pulsa **Pasar a albarán** o **Pasar a factura** cuando toque. Se crea un borrador con las mismas líneas.
5. Cuando te paguen, pulsa **Cobrar**. Para anotar un cobro parcial, pídeselo al asistente.

**Sin cobrar** reúne lo pendiente. Para anular una factura emitida, pulsa **Rectificar**: crea otra en negativo, con su propia numeración. Cada documento emitido queda enlazado con el anterior, y el autochequeo avisa si alguien ha modificado alguno.

## 11. Fiscal

![Fiscal](img/pc-fiscal.png)

Elige modelo, año y trimestre y verás el borrador, calculado con tus facturas, compras y nóminas.

| Modelo | Qué es | Territorio |
| --- | --- | --- |
| 303 y 390 | IVA trimestral y resumen anual | Los dos |
| 111 / 110 | Retenciones del trabajo y profesionales | Común / Bizkaia |
| 115 | Retenciones de alquileres | Los dos |
| 130 | Pago fraccionado de autónomos | Común |
| 347 | Operaciones con terceros de más de 3.005,06 € | Los dos |
| 200 | Resultado del año para Sociedades | Los dos |

También prepara los **libros de facturas** emitidas y recibidas en CSV, y enseña los **próximos plazos**.

Son **borradores para revisar**, no declaraciones: no presentan nada. No incluyen operaciones con el extranjero, prorrata, recargo de equivalencia, amortizaciones ni ajustes. Comprueba los importes y los días con tu asesoría o en la sede de tu Hacienda.

## 12. Nóminas

1. Añade a cada **empleado**: salario bruto anual, pagas, contrato, retención de IRPF, IBAN y fecha de alta. Al abrir su ficha verás la nómina del mes.
2. En **Nóminas**, elige el mes y pulsa **Procesar nóminas**. En Documentos tendrás un recibo en PDF por persona y, si están todos los IBAN, una **remesa SEPA** en XML para pagarlas de una vez desde la banca online.

El cálculo usa los tipos de cotización de 2026 del régimen general. Es **orientativo**: no contempla pluses de convenio, horas complementarias, bajas médicas, embargos, altas o bajas a mitad de mes ni la base mínima de cada grupo. La Suite tampoco comunica nada a la Seguridad Social. Revísalo con tu asesoría antes de pagar.

## 13. Navegador

En **Android** lleva dentro el motor de Firefox, con su protección estricta contra el rastreo. Tiene pestañas, marcadores y un **modo lectura** que deja solo el texto. Si una web no funciona por la protección, ábrela en otro navegador.

En **Windows y Linux** enseña las páginas en modo lectura y, con un botón, las abre en tu navegador habitual.

Escribe una dirección o lo que quieras buscar; las búsquedas van a DuckDuckGo.

## 14. Multimedia

Pulsa **Traer fotos, audio o vídeo**. Los originales no se tocan: cada cambio se guarda en un archivo nuevo.

- **Imágenes** (JPG, PNG y WebP): girar, espejo, recortar, cambiar de tamaño, brillo, contraste, saturación y filtros. **Deshacer** vuelve atrás hasta cinco pasos.
- **Audio y vídeo:** recortar por segundos, sacar el audio, quitarlo y unir varios archivos. El resultado es siempre `.mp4` o `.m4a`.

En Android, las fotos de más de 16 megapíxeles se abren reducidas para que quepan en memoria, y la copia sale con ese tamaño.

## 15. Conectar un agente de fuera

![Agentes externos](img/movil-agentes.png)

Cualquier agente compatible con **MCP** puede usar la Suite con los permisos que tú le des. También hay una API REST para programas propios.

1. Ve a **Ajustes → Agentes externos** y enciende el **Servidor**.
2. Si el agente está en otro equipo, activa **Admitir otros equipos de la red**. Hazlo solo en una red de confianza, porque la conexión no va cifrada; fuera de casa, usa una VPN como WireGuard o Tailscale.
3. Pulsa **Añadir agente**, ponle nombre y elige qué puede hacer en cada sección:
    - **Nada**
    - **Leer:** consultar
    - **Y cambiar:** también crear y modificar
    - **Y lo delicado:** también llamar, enviar, emitir, procesar y borrar, preguntándote cada vez
4. Marca **Su modelo funciona en mis equipos** solo si es verdad. Sin eso no ve las secciones sensibles.
5. Copia la configuración. La clave no se vuelve a enseñar; si la pierdes, quita el agente y crea otro.

Cuando un agente quiera hacer algo delicado, aparecerá un aviso con lo que pretende. En **Actividad** ves qué herramientas ha usado cada uno.

La lista completa está en [HERRAMIENTAS.md](HERRAMIENTAS.md), y los detalles para programadores, en el [manual técnico](MANUAL_TECNICO.md).

## 16. Copias de seguridad

En **Ajustes → Copias de seguridad**, escribe una contraseña de al menos 8 caracteres y pulsa **Hacer copia**. El archivo `.suite` va cifrado: **sin la contraseña no se puede recuperar**.

Lleva citas, tareas, rutinas, clientes, proveedores, inventario, ventas, compras, empleados, nóminas, marcadores, memoria, agentes y ajustes. **No lleva** los archivos de Documentos y Multimedia, las contraseñas de correo, la clave del modelo, el modelo descargado ni, en Android, los contactos.

La misma copia sirve para pasar los datos del móvil al ordenador y al revés. No hay sincronización automática entre equipos. Al recuperarla se sustituyen los datos actuales, que se guardan por si acaso en `datos-anteriores.jsonl`.

## 17. Privacidad

- Tus datos están en tu equipo. La Suite no tiene servidores propios, publicidad ni estadísticas de uso.
- Solo se conecta a lo que tú le pides: tu correo, las webs que abres, el modelo que elijas y Hugging Face para descargar el modelo local.
- Las contraseñas se guardan cifradas. En Android, con el almacén seguro del sistema. En el ordenador, con una clave que solo puede leer tu usuario.
- En el ordenador la base de datos no va cifrada: protege el disco con BitLocker o LUKS si guardas datos de otras personas.
- Los correos, webs y documentos pueden contener texto pensado para engañar a una IA. Por eso las acciones delicadas pasan siempre por ti: lee lo que vas a aceptar.

## 18. Problemas frecuentes

| Qué pasa | Qué hacer |
| --- | --- |
| «Primero descarga un modelo» | Ve a **Ajustes → Asistente** y descarga uno, o elige FreeLLMAPI u Ollama |
| La descarga del modelo no avanza | Solo usa Wi-Fi. Comprueba la conexión y que haya espacio |
| El asistente dice que no puede ver mis contactos o facturas | Estás usando un modelo de internet. Usa el del móvil u Ollama |
| El asistente se equivoca con encargos largos | Divídelos en pasos, o usa un modelo más grande por Ollama |
| La IA del móvil va muy lenta | Pulsa **Medir la velocidad**, cierra otras apps y prueba el modelo E2B |
| «Usuario o contraseña incorrectos» en el correo | Crea una contraseña de aplicación en la web de tu cuenta |
| Un agente no conecta | Comprueba que el servidor está encendido, que has activado «otros equipos de la red» y que los dos están en la misma red |
| «El puerto 8765 está ocupado» | Cierra el otro programa que lo usa, por ejemplo Mekari, o apaga el servidor y cambia el puerto en **Agentes externos** |
| «La Suite ya está abierta» | Solo puede haber una en el ordenador. Búscala en la barra de tareas |
| No llegan los avisos en Android | Da permiso de notificaciones y quita a la Suite de las apps con batería restringida |
| La app no arranca bien | Abre **Autochequeo**, pulsa **Copiar el informe** y [cuéntalo en GitHub](https://github.com/JosebaMuro/suite-android/issues) |
| Android no deja instalar una versión nueva encima | Las dos no están firmadas con la misma clave. Haz una copia de seguridad, desinstala la antigua e instala la nueva |
