# Suite: manual de usuario

Versión 2.1.1, para Android, Windows y Linux.

La Suite son piezas de oficina que trabajan juntas: agenda, teléfono, correo, documentos, gestión de un negocio pequeño, navegador y multimedia. Un **asistente de IA** las usa por ti para adelantar trabajo: busca un contacto, le prepara la factura y se la manda por correo cuando tú la aceptas. También puedes conectar **tu propio agente de IA**.

- En **Android** cada pieza es una aplicación aparte. Instalas solo las que te interesen.
- En **Windows y Linux** es un solo programa con todas dentro.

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
19. [Proyectos: todos tus programas en un panel](#19-proyectos-todos-tus-programas-en-un-panel)

## 1. Instalar

Descarga los archivos desde la página de [versiones](https://github.com/JosebaMuro/suite-android/releases).

### Android

Necesitas Android 12 o posterior y un móvil de 64 bits. Para usar la IA dentro del móvil, además, al menos 5 GB de memoria y 4 GB libres.

| Aplicación | Para qué | Trabaja mejor con |
| --- | --- | --- |
| **Agente** | El asistente, su memoria y sus rutinas, y la conexión con agentes de fuera | Todas |
| **Contactos** | Contactos, citas y tareas | Facturación, Correo |
| **Teléfono** | Marcador, llamadas recientes y tonos | Contactos |
| **Correo** | Varias cuentas de correo | Contactos, Facturación |
| **Documentos** | Word, Excel, PowerPoint y PDF | Todas: enseña lo que crean |
| **Facturación** | Clientes, presupuestos, albaranes y facturas | Contactos, Inventario, Correo |
| **Inventario** | Artículos y existencias | Facturación, Proveedores |
| **Proveedores** | Compras, gastos y precios | Inventario, Fiscal |
| **Fiscal** | Borradores de impuestos y plazos | Facturación, Proveedores, Nóminas |
| **Nóminas** | Empleados, recibos y remesa para el banco | Fiscal |
| **Navegador** | Navegar con el motor de Firefox | |
| **Multimedia** | Retocar fotos, audio y vídeo | |
| **Proyectos** | El panel de los demás programas: los instala, los abre y también instala el resto de la Suite | Todas |

**La forma corta:** instala solo `Suite-2.1.1-android-Proyectos.apk` y, desde ella, las demás aplicaciones de la Suite y el resto de programas. Está explicado en [Proyectos](#19-proyectos-todos-tus-programas-en-un-panel).

O una a una:

1. Descarga en el móvil los archivos `Suite-2.1.1-android-….apk` que quieras y ábrelos uno a uno.
2. Si Android pregunta, permite instalar aplicaciones desde el navegador.
3. Abre cada una. Cada cual pide solo los permisos que necesita; las de gestión y Documentos no piden ninguno, ni siquiera internet.

![Cuatro de las aplicaciones](img/movil-apps.png)

Cada aplicación funciona por su cuenta. Si además instalas **Agente**, la IA trabaja con las que haya. Puedes añadir o quitar piezas cuando quieras: Agente se entera solo.

**Para hacer facturas y mandarlas hablando** hacen falta cuatro: Agente, Contactos, Facturación y Correo.

> **Descárgalas solo de esta página.** Las aplicaciones solo se hablan si llevan la misma firma, para que ninguna ajena pueda leer tus datos. Desde la 2.0.1 todas llevan la firma definitiva, así que las versiones nuevas se instalan encima sin perder nada y puedes mezclar aplicaciones de versiones distintas.

### Si tienes la 2.0.0

Llevaba una firma provisional y Android no deja instalar encima las siguientes. Solo esta vez: haz una copia de seguridad desde **Agente**, desinstala las aplicaciones, instala las nuevas y recupera la copia. Las cuentas de correo y los archivos de Documentos y Multimedia no van en la copia: guárdalos antes.

### Si vienes de la versión 1

La 1.0.0 era una sola aplicación, y las nuevas no la sustituyen. Haz en ella una copia de seguridad, instala las nuevas y recupera la copia desde **Agente**: reparte los datos entre las aplicaciones que tengas. Comprueba que está todo y desinstala la antigua.

### Windows

Windows 10 u 11 de 64 bits. No hace falta instalar Java.

- **Con instalador:** abre `Suite-2.1.1-windows-x64.msi`. Se instala solo para tu usuario y no pide permisos de administrador. Como el programa no está firmado con un certificado comercial, Windows puede avisar: pulsa **Más información** y **Ejecutar de todas formas**.
- **Sin instalar:** descomprime `Suite-2.1.1-windows-x64-portable.zip` y abre `Suite.exe`.

### Linux

Distribuciones de 64 bits con entorno gráfico.

- **Debian, Ubuntu, Pop!_OS y similares:** `sudo apt install ./Suite-2.1.1-linux-x64.deb`
- **Otras:** descomprime `Suite-2.1.1-linux-x64-portable.tar.gz` y abre `Suite/bin/Suite`.

Para editar audio y vídeo en el ordenador hace falta **ffmpeg**: `winget install ffmpeg` en Windows o `sudo apt install ffmpeg` en Linux.

### Comprobar la descarga

`SHA256SUMS.txt` contiene la huella de cada archivo. En Linux, `sha256sum -c SHA256SUMS.txt --ignore-missing`; en Windows, `Get-FileHash archivo`.

## 2. La primera vez

![Inicio en el móvil](img/movil-inicio.png) ![Inicio en el ordenador](img/pc-inicio.png)

Al abrir la Suite en el ordenador, o **Agente** en el móvil, verás el **autochequeo**, que comprueba en un momento que todo está en orden. Si no hay fallos, continúa solo. Si algo falla, te dice qué es y puedes copiar el informe.

| Comprobación | Qué mira |
| --- | --- |
| Archivos de la app | Que no falte nada de la instalación |
| Almacenamiento | Que se pueda guardar y quede espacio |
| Base de datos | Que los datos estén íntegros y nadie haya cambiado un documento ya emitido |
| Aplicaciones (Android) | Que las que tienes instaladas contestan, son de la misma versión y tienen sus permisos |
| Servidor para agentes | Que responde y que rechaza claves falsas |
| Móvil o Equipo | Memoria, temperatura y batería en el móvil; núcleos y ffmpeg en el ordenador |
| Arranque anterior (Android) | Si el modelo de IA falló la última vez, ajusta su configuración |
| Modelo local (Android) | Que el modelo descargado esté completo |

Después llegas al **inicio**. Arriba está el día de hoy, con tus citas, tareas, cumpleaños y avisos: facturas sin cobrar, artículos por reponer y plazos de impuestos. Debajo, las secciones. En el móvil son las aplicaciones que tienes instaladas, y al tocar una se abre. En un ordenador o una tableta ancha, las secciones van en una columna a la izquierda.

Cada sección tiene su **avatar**, que te cuenta lo que pasa: parpadea en reposo, mira hacia arriba mientras la IA consulta algo, se concentra mientras crea o cambia algo y celebra cuando termina. Si has desactivado las animaciones de Android, se queda quieto.

Conviene empezar por dos cosas en **Ajustes**:

1. **Tu empresa:** nombre, NIF, dirección, IBAN y Hacienda (territorio común o Bizkaia). Salen en facturas, nóminas e impuestos. En el móvil se escriben una vez y los comparten todas.
2. **Asistente:** qué modelo de IA va a usar. Se explica a continuación.

## 3. El asistente

![Conversación con el asistente](img/asistente.png)

Escríbele en el inicio o en **Asistente**, o pulsa **Dictar** en el móvil. Algunos ejemplos:

- «¿Qué tengo hoy?»
- «Hazle a Ana una factura de dos rejas y mándasela por correo»
- «Búscame un hueco de una hora el martes y pon una cita con Marta»
- «¿Qué facturas están sin cobrar?»
- «Prepara un borrador a Ane diciéndole que la obra termina el viernes»
- «¿Qué proveedor tiene más barata la chapa galvanizada?»
- «Recuerda que a Marta se la llama por la tarde»

### Un encargo completo: la factura de Ana

![La factura, antes de mandarla](img/movil-factura.png)

Cuando pides «hazle a Ana una factura de dos rejas y mándasela», el asistente:

1. Busca a Ana entre tus clientes. Si no está, la crea con su teléfono, correo y dirección de **Contactos**.
2. Busca el precio de la reja en **Inventario**, si no se lo has dicho.
3. Prepara la factura en borrador, con su PDF.
4. Te enseña en una sola pantalla la factura y el correo enteros. Si algo no está bien, pulsa **Rechazar** y dile qué cambiar.
5. Al aceptar, la emite, la manda y descuenta las existencias.

Si lo dices en una frase, con para quién y qué, no hay que esperar al modelo: tarda un par de segundos. Las cantidades y los precios salen de tus palabras y del inventario, no de lo que suponga la IA. Si hay dos Anas, o falta un precio o un correo, te lo pregunta en lugar de elegir. Si el correo no sale, la factura queda emitida y al reintentarlo no se repite.

### Lo que te pregunta antes

![Una confirmación](img/movil-confirmar.png)

Puede consultar, crear y cambiar cosas por su cuenta. Pero antes de **llamar, enviar, emitir, procesar nóminas o borrar** te enseña exactamente lo que va a hacer y espera a que pulses **Aceptar**. Si no contestas en dos minutos, no lo hace. En el móvil, si Agente no está a la vista, te llega un aviso.

### Elegir el modelo

![Elegir el modelo](img/movil-modelo.png)

En **Ajustes → Asistente**:

| Opción | Dónde funciona | Ve tus datos sensibles |
| --- | --- | --- |
| **Dentro del móvil** (solo Android) | En el propio móvil, sin internet | Sí, porque no salen de él |
| **FreeLLMAPI incluido** (solo Android) | En internet, con los planes gratuitos de varios proveedores | No |
| **Ollama u otro servidor tuyo** | En tu ordenador | Sí, si marcas «El modelo funciona en mis equipos» |

**Dentro del móvil.** Pulsa **Descargar** en el modelo recomendado: Gemma 4 E2B (2,5 GB) o E4B (3,5 GB, para móviles con mucha memoria). La descarga continúa aunque cierres la aplicación. Con wifi empieza sin más; con datos móviles te dice antes cuánto ocupa y eliges entre **Descargar ya** o **Esperar a la wifi**. Si la dejas esperando, puedes pasarla a datos después con **Descargar ahora con datos móviles**. También puedes importar un archivo `.litertlm`. Al terminar, pulsa **Medir la velocidad**: prueba la GPU y la CPU y se queda con la más rápida. Son modelos pequeños: van bien para consultas sencillas, pero se equivocan más que los grandes en encargos con varios pasos. Por eso los encargos de facturas dichos enteros no dependen de él: se resuelven con reglas fijas, en un par de segundos. En lo demás puede equivocarse o preguntar de más, pero nunca manda nada sin enseñártelo antes.

**FreeLLMAPI incluido.** Agente lleva dentro [FreeLLMAPI](https://github.com/tashfeenahmed/freellmapi), que reparte tus preguntas entre los planes gratuitos de muchos proveedores. No hay que instalar nada ni crear ninguna cuenta:

1. Pulsa **FreeLLMAPI incluido**. La primera vez tarda un poco, porque se instala. Con internet, a los pocos segundos activa él solo los proveedores que no piden clave y ya puede contestar: pone «Tiene 7 proveedores listos», o los que haya.
2. Escribe algo en **Pregunta de prueba** para comprobarlo.
3. Para tener más cupo y mejores modelos, pulsa **Abrir el panel**. Se abre con la sesión ya iniciada.
4. Pulsa **Add key**, elige un proveedor y pega su clave. Cada proveedor la da gratis en su web. Puedes poner varios. El panel está en inglés.

El panel guarda las claves cifradas en el móvil; se borran si desinstalas Agente. FreeLLMAPI arranca solo cuando el asistente lo necesita y solo se puede usar desde el propio móvil. Si ya tienes la aplicación FreeLLMAPI por separado, pueden convivir, pero cada una guarda sus claves.

**Otro servidor: un FreeLLMAPI de fuera.** En Windows y Linux, o para usar desde el móvil el FreeLLMAPI de tu ordenador, elige **Otro servidor**, pulsa **FreeLLMAPI**, copia su clave unificada en **Clave** y pulsa **Probar y ver modelos**. Desde el móvil, escribe `http://IP-DEL-ORDENADOR:3001/v1`.

**Ollama.** Pulsa **Ollama** y después **Probar y ver modelos** para elegir uno. Desde el móvil, cambia `127.0.0.1` por la dirección de tu ordenador.

> **Datos sensibles** son los de contactos, teléfono, correo, facturación, fiscal y nóminas. Con un modelo de internet, el asistente ni siquiera sabe que esas secciones existen: solo trabaja con proveedores, inventario, documentos, navegador y multimedia. No marques «El modelo funciona en mis equipos» si usas un FreeLLMAPI de fuera.
>
> Con el **FreeLLMAPI incluido** lo decides tú, con el interruptor **Dejar que vea también los datos personales y fiscales**. Viene apagado. Al encenderlo, un aviso explica que lo que el asistente consulte de esas secciones, también lo de otras personas, se envía a proveedores de internet que pueden guardarlo; solo se activa si pulsas **Permitir**. Puedes apagarlo cuando quieras, pero lo ya enviado no se recupera. Lo que llama, envía, emite, presenta o borra te sigue pidiendo confirmación.

### Memoria

Le puedes decir «recuerda que…» o escribir notas tú en **Asistente → Memoria**. Tiene en cuenta las que vienen al caso en cada pregunta. Ahí mismo puedes hacer que olvide cualquiera.

### Rutinas

Encargos que hace solo a una hora. Para empezar, pulsa **Asistente → Rutinas → Crear un resumen cada mañana**. Cuando termina, te avisa y guarda el resultado en la misma pantalla.

Como nadie lo está mirando, en una rutina solo puede leer y preparar: un borrador de correo sí, enviarlo no. Las rutinas se hacen con la Suite abierta o, en el móvil, con Agente abierto. En Android funcionan también en segundo plano si enciendes el servidor de agentes.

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

Puedes leer, responder, responder a todos, reenviar, adjuntar, destacar, mover entre carpetas, buscar en el servidor, guardar borradores y borrar, que lleva a la papelera. Los adjuntos que guardes se ven después en **Documentos**.

En Android puedes elegir **Correo** para abrir los enlaces de direcciones de correo.

Los mensajes se enseñan como texto, sin imágenes ni formato. Así se leen rápido y los remitentes no pueden saber cuándo los abres. La Suite no avisa de correos nuevos: pulsa **Actualizar**, o pide una rutina que los resuma. La conexión va siempre cifrada; si un servidor no lo admite, no se conecta.

## 7. Documentos

Guarda y edita archivos en la carpeta Documentos de la Suite. En Android, **De las demás aplicaciones** reúne las facturas, nóminas y adjuntos que han creado las otras; al abrir uno se guarda aquí una copia.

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

1. Añade el **cliente**, o pulsa **Traer de Contactos** para no volver a escribir sus datos.
2. Crea un **documento de venta**: presupuesto, albarán o factura. Añade líneas libres o del inventario.
3. Pulsa **Emitir**. Recibe su número (`P-2026-0001`) y ya no se puede cambiar.
4. Pulsa **Pasar a albarán** o **Pasar a factura** cuando toque. Se crea un borrador con las mismas líneas.
5. Pulsa **Mandar por correo** para enviarlo en PDF. Si es un borrador, antes lo emite.
6. Cuando te paguen, pulsa **Cobrar**. Para anotar un cobro parcial, pídeselo al asistente.

Si en el móvil no tienes Inventario, escribe las líneas a mano. Si lo tienes pero en ese momento no contesta, las existencias se descuentan en cuanto vuelva, una sola vez.

**Sin cobrar** reúne lo pendiente. Para anular una factura emitida, pulsa **Rectificar**: crea otra en negativo, con su propia numeración. Cada documento emitido queda enlazado con el anterior, y el autochequeo avisa si alguien ha modificado alguno.

## 11. Fiscal

![Fiscal](img/pc-fiscal.png)

Elige modelo, año y trimestre y verás el borrador, calculado con tus facturas, compras y nóminas. En el móvil, esos datos vienen de Facturación, Proveedores y Nóminas: si falta alguna, el borrador avisa en rojo de que está **incompleto**.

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
2. En **Nóminas**, elige el mes y pulsa **Procesar nóminas**. Tendrás un recibo en PDF por persona y, si están todos los IBAN, una **remesa SEPA** en XML para pagarlas de una vez desde la banca online.

El cálculo usa los tipos de cotización de 2026 del régimen general. Es **orientativo**: no contempla pluses de convenio, horas complementarias, bajas médicas, embargos, altas o bajas a mitad de mes ni la base mínima de cada grupo. La Suite tampoco comunica nada a la Seguridad Social. Revísalo con tu asesoría antes de pagar.

## 13. Navegador

En **Android** lleva dentro el motor de Firefox, con su protección estricta contra el rastreo. Tiene pestañas, marcadores y un **modo lectura** que deja solo el texto. Si una web no funciona por la protección, ábrela en otro navegador. Puedes elegirlo en los ajustes de Android como navegador para abrir enlaces.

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

En Android se hace desde la aplicación **Agente**, que da acceso a todas las demás: no hay que conectar cada una.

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

En Android, la copia que haces desde **Agente** lleva los datos de todas las aplicaciones instaladas. Si alguna no contesta, no se hace a medias: te dice cuál. Cada aplicación puede hacer también la suya. Al recuperar una copia desde Agente, cada dato vuelve a su aplicación; si falta alguna, te dice cuál instalar.

La misma copia sirve para pasar los datos del móvil al ordenador y al revés. No hay sincronización automática entre equipos. Al recuperarla se sustituyen los datos actuales, que se guardan por si acaso en `datos-anteriores.jsonl`.

## 17. Privacidad

- Tus datos están en tu equipo. La Suite no tiene servidores propios, publicidad ni estadísticas de uso.
- En Android, cada aplicación guarda sus datos por separado y solo contesta a las que llevan su misma firma. Facturación, Inventario, Proveedores, Fiscal, Nóminas y Documentos no pueden conectarse a internet.
- Solo se conecta a lo que tú le pides: tu correo, las webs que abres, el modelo que elijas y Hugging Face para descargar el modelo local.
- Las contraseñas se guardan cifradas. En Android, con el almacén seguro del sistema. En el ordenador, con una clave que solo puede leer tu usuario.
- En el ordenador la base de datos no va cifrada: protege el disco con BitLocker o LUKS si guardas datos de otras personas.
- Los correos, webs y documentos pueden contener texto pensado para engañar a una IA. Por eso las acciones delicadas pasan siempre por ti: lee lo que vas a aceptar.

## 18. Problemas frecuentes

| Qué pasa | Qué hacer |
| --- | --- |
| «Primero descarga un modelo» | Ve a **Ajustes → Asistente** y descarga uno, o elige FreeLLMAPI u Ollama |
| La descarga del modelo no avanza | Si pone «En espera», está aguardando una wifi: pulsa **Descargar ahora con datos móviles**. Comprueba también la conexión y que haya espacio |
| «FreeLLMAPI aún no tiene ningún proveedor listo» | La primera vez necesita internet y unos segundos. Si sigue igual, añade una clave en **Ajustes → Asistente → FreeLLMAPI incluido → Abrir el panel** |
| «FreeLLMAPI no arranca» | Cierra Agente del todo y vuelve a abrirlo. Si sigue igual, mira el **Autochequeo** |
| El asistente dice que no puede ver mis contactos o facturas | Estás usando un modelo de internet. Usa el del móvil u Ollama |
| «Para esto hace falta instalar la aplicación…» | Descárgala de la misma página. No hay que configurar nada más |
| «…no reconoce esta aplicación» | Una de las dos es de la 2.0.0 o no viene de la página oficial. Instala las dos desde la página de versiones |
| «…no contesta y no se ha podido despertar» | Agente intenta ponerla en marcha él solo. Si aun así no puede, ábrela una vez y, en los ajustes del móvil, permítele el **inicio automático** y quítale el ahorro de batería |
| El asistente se equivoca con encargos largos | Divídelos en pasos, o usa un modelo más grande por Ollama |
| La IA del móvil va muy lenta | Pulsa **Medir la velocidad**, cierra otras apps y prueba el modelo E2B |
| «Usuario o contraseña incorrectos» en el correo | Crea una contraseña de aplicación en la web de tu cuenta |
| Un agente no conecta | Comprueba que el servidor está encendido, que has activado «otros equipos de la red» y que los dos están en la misma red |
| «El puerto 8765 está ocupado» | Cierra el otro programa que lo usa, por ejemplo Mekari, o apaga el servidor y cambia el puerto en **Agentes externos** |
| «La Suite ya está abierta» | Solo puede haber una en el ordenador. Búscala en la barra de tareas |
| No llegan los avisos en Android | Da permiso de notificaciones y quita a Contactos y Agente de las aplicaciones con batería restringida |
| La app no arranca bien | Abre **Autochequeo**, pulsa **Copiar el informe** y [cuéntalo en GitHub](https://github.com/JosebaMuro/suite-android/issues) |
| Android no deja instalar una versión nueva encima | La que tienes es de la 2.0.0, con firma provisional. Haz una copia de seguridad, desinstálala e instala la nueva. No volverá a pasar |

## 19. Proyectos: todos tus programas en un panel

**Proyectos** reúne en una sola pantalla el resto de programas de la casa: Agente IA, Infinito, FreeLLMAPI, Diálogo, CodeForge, Efesto, Amo del Calabozo, Artista, Agente Bolsa, LangGraph Chat, Cerebro local, Web Book Archiver, Juegos Reunidos y los demás. Cada uno sigue siendo su propio programa; la Suite los trae, los abre y los cierra.

En cada fila ves su estado: **Descargado**, **Instalado**, **En marcha** o **Código**, cuando solo existe su código fuente. Al tocar uno:

- **Traer** lo descarga para tu sistema y comprueba su huella. Si no coincide, no se guarda.
- **Abrir** lo pone en marcha. En Android abre el instalador del sistema la primera vez, y la aplicación ya instalada las siguientes. En Windows y Linux arranca el programa; si lo que hay es un instalador (`.msi`, `.deb`), lo abre para que lo termines tú.
- **Cerrar** para lo que se abrió desde aquí. Solo en Windows y Linux.
- **Actualizar** aparece cuando hay una versión más nueva que la que tienes.
- **Página y manuales** abre su página, con la documentación.
- **Borrar la descarga** libera el espacio. Lo que ya esté instalado no se toca.

En Android, la primera vez que abras un instalador, el sistema te pedirá permiso para que Proyectos instale aplicaciones. En la lista salen también las demás aplicaciones de la Suite, para instalarlas desde aquí.

### Instalar sin conexión: los volúmenes .dat

Junto a los instaladores de cada versión hay unos archivos `Suite-datos-<sistema>-N.dat`. Son los programas de todos los proyectos, puestos uno tras otro y partidos en trozos de 2 GB como mucho. Con ellos no hace falta internet.

| Sistema | Archivos | Tamaño aproximado |
| --- | --- | --- |
| Android | `Suite-datos-android-0.dat` a `-2.dat` | 3 GB |
| Windows | `Suite-datos-windows-x64-0.dat` a `-4.dat` | 6,5 GB |
| Linux | `Suite-datos-linux-x64-0.dat` a `-3.dat` | 6 GB |

1. Descarga **todos** los de tu sistema, incluido el `-0.dat`, que es el índice y ocupa muy poco.
2. En Windows y Linux, déjalos en **Descargas** o en el **Escritorio**: la Suite los encuentra sola. Si están en otro sitio, escribe la carpeta en **Proyectos → Ajustes**.
3. En Android, pulsa **Traer volúmenes .dat** y elígelos. Se copian dentro de la aplicación, así que necesitas ese espacio dos veces mientras dure; después puedes borrar los originales.

La pantalla dice cuántos proyectos hay listos, o qué volumen falta. Con los volúmenes puestos, **Traer** saca el programa de ahí. Sin ellos, lo descarga de GitHub. No hace falta tenerlos todos para siempre: una vez traído un proyecto, ya no los necesita.

### Los proyectos privados

Siete proyectos del catálogo están en repositorios privados y la lista los marca como **Privado**: Facturas IA, MEKARI Oficina IA, M5StickC Plus2, Cerebro local (desarrollo), Agente IA edición C++, NexusLED e IA Studio. Para traerlos, pon en **Ajustes** una clave de GitHub que pueda leerlos; sin ella, GitHub contesta que no los encuentra. Siempre se descargan de internet: no van en los volúmenes `.dat`.

Para añadir otro proyecto, entra en **Proyectos propios** y escribe su nombre y su repositorio, como `usuario/repositorio`. Si es privado, vale la misma clave. La Suite elige sola el archivo de tu sistema entre los de su última versión.

### Con el asistente

«¿Qué programas tengo?», «descarga Diálogo», «abre Efesto». Abrir, cerrar y borrar esperan siempre a que lo aceptes en pantalla.

Por qué cada proyecto está en su lenguaje y cómo se han unido, en [Qué lenguaje conviene en cada plataforma](https://github.com/JosebaMuro/suite-android/blob/main/docs/LENGUAJES.md).
