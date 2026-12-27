# Suite: manual técnico

Versión 2.1.1. Para quien quiera conectar un agente, compilar, modificar o revisar la Suite.

## Contenido

1. [Visión general](#1-visión-general)
2. [Módulos y archivos](#2-módulos-y-archivos)
3. [El núcleo: herramientas, permisos y confirmaciones](#3-el-núcleo-herramientas-permisos-y-confirmaciones)
4. [Conectar un agente por MCP](#4-conectar-un-agente-por-mcp)
5. [API REST](#5-api-rest)
6. [El asistente interno y la secretaría](#6-el-asistente-interno-y-la-secretaría)
7. [Datos](#7-datos)
8. [Lógica de negocio](#8-lógica-de-negocio)
9. [Documentos de Office y PDF](#9-documentos-de-office-y-pdf)
10. [Correo](#10-correo)
11. [Motor de IA local](#11-motor-de-ia-local)
12. [Partes propias de Android](#12-partes-propias-de-android)
13. [Partes propias del escritorio](#13-partes-propias-del-escritorio)
14. [Pantallas y avatares](#14-pantallas-y-avatares)
15. [Seguridad](#15-seguridad)
16. [Rendimiento](#16-rendimiento)
17. [Compilar](#17-compilar)
18. [Pruebas](#18-pruebas)
19. [Publicar una versión](#19-publicar-una-versión)
20. [Ampliar la Suite](#20-ampliar-la-suite)
21. [El ecosistema en Android](#21-el-ecosistema-en-android)
22. [Límites conocidos y decisiones](#22-límites-conocidos-y-decisiones)
23. [Proyectos y datos sin conexión](#23-proyectos-y-datos-sin-conexión)

## 1. Visión general

En **Android** son trece aplicaciones que se hablan entre ellas. En **Windows y Linux**, un solo programa con todo dentro. El código es el mismo.

```
 Persona            Agente externo (MCP o REST)
    │                        │ clave propia
    ▼                        ▼
 ┌──────────────── Agente (app.suite.asistente) ────────────────┐
 │ Asistente · memoria · rutinas · permisos · confirmaciones    │
 └───────┬───────────┬───────────┬───────────┬──────────────────┘
         │  puente: solo entre aplicaciones con la misma firma
         ▼           ▼           ▼           ▼
    Contactos   Facturación  Inventario    Correo   … hasta doce
     sus datos    sus datos    sus datos   sus datos
         ▲           │   │          ▲          ▲
         └───────────┘   └──────────┴──────────┘
        también se piden cosas entre ellas, sin pasar por Agente
```

- Una sola base de código en **Kotlin 2.4**. Toda la lógica está en `core`, que no conoce Android ni las pantallas.
- Las pantallas son **Compose** y las comparten Android y el escritorio.
- `Suite(carpeta, version, plataforma, secciones, vecinos)` es la pieza central. El escritorio la crea con todas las secciones. Cada aplicación de Android, con la suya y con `vecinos`, que es como llega a las demás.
- El asistente interno y los agentes externos usan **las mismas herramientas** y pasan por el mismo control. No hay un camino aparte.

## 2. Módulos y archivos

| Carpeta | Contenido |
| --- | --- |
| `core/` | Lógica, servidor y pruebas. Kotlin para JVM 17, sin Android |
| `ui/src/` | Pantallas. No es un módulo de Gradle: `comun` y `escritorio` compilan estos mismos archivos |
| `comun/` | Biblioteca con lo que comparten las aplicaciones de Android: pantallas, puente y acceso al sistema |
| `app/` | Las trece aplicaciones de Android, una variante de Gradle por sección. `app/src/<sección>` lleva sus permisos, su icono y, si lo tiene, su código propio |
| `escritorio/` | Aplicación para Windows y Linux |
| `avatares/` | Un paquete de avatar por sección |
| `herramientas/` | Guiones de Python: avatares, prueba del APK, cliente MCP de ejemplo |
| `docs/` | Manuales |
| `.github/workflows/` | Compilación, pruebas y publicación |

### core

| Archivo | Responsabilidad |
| --- | --- |
| `Suite.kt` | Une todo: ajustes, agentes, servidor, correo y registro de herramientas. Define `Plataforma` |
| `Vecinos.kt` | Lo que une las aplicaciones: `Datos`, `Reparto`, `Vecinos` y `Puente` |
| `Oficina.kt` | Encargos que cruzan varias secciones |
| `Nucleo.kt` | `Herramienta`, `Riesgo`, `Agente`, permisos, confirmación, registro y estados de avatar |
| `Seccion.kt` | Las doce secciones, el propio Agente y cuáles son sensibles |
| `Servidor.kt` | Servidor HTTP mínimo |
| `Mcp.kt` | Model Context Protocol sobre JSON-RPC |
| `Almacen.kt` | Base de datos en un archivo de diario |
| `Tablas.kt` | Definición de todas las fichas, validación y formatos (NIF, IBAN, euros, fechas) |
| `Gestion.kt` | Ventas, existencias y precios |
| `Laboral.kt` | Nóminas, finiquito y remesa SEPA |
| `Fiscal.kt` | Borradores de modelos, calendario y libros |
| `Secretaria.kt` | Agenda, huecos, avisos, memoria y rutinas |
| `Asistente.kt` | Conversación con el modelo y selección de herramientas |
| `MotorLocal.kt` | Catálogo de modelos, elección de acelerador y autoajuste |
| `Autochequeo.kt` | Comprobaciones de arranque con plazo y reparación |
| `Office.kt` | Word, Excel (con fórmulas) y PowerPoint |
| `Pdf.kt` | Generador de PDF |
| `Correo.kt` | IMAP y SMTP; también nombres de archivo seguros |
| `Web.kt` | Lectura de páginas como texto |
| `Imagen.kt` | Retoque de imágenes |
| `Contactos.kt` | vCard, duplicados y búsqueda por teclas |
| `Copias.kt` | Cifrado de copias y secretos |

## 3. El núcleo: herramientas, permisos y confirmaciones

Una `Herramienta` tiene nombre, sección, descripción, esquema JSON de sus datos, riesgo y la función que la ejecuta.

| Riesgo | Cubre | Al ejecutarla |
| --- | --- | --- |
| `LEER` | Consultar | Se ejecuta |
| `ESCRIBIR` | Crear o cambiar dentro de la Suite, o preparar un borrador | Se ejecuta |
| `CONFIRMAR` | Llamar, enviar, emitir, procesar nóminas, borrar o crear una rutina | Espera hasta 120 s a que la persona acepte. Sin respuesta, se rechaza |

`Nucleo.ejecutar` sigue siempre este orden:

1. **Permiso.** Si el agente no puede usarla, responde lo mismo que si no existiera, para no revelar lo que está cerrado.
2. **Datos obligatorios.**
3. **Confirmación**, con un resumen de lo que va a pasar escrito por la Suite, no por el agente. Al aceptar se vuelve a calcular: si los datos han cambiado entretanto, no se hace.
4. **Ejecución.** Los errores previstos (`ErrorHerramienta`) se enseñan tal cual. Los internos se sustituyen por un mensaje genérico.
5. **Registro.** Quién, qué herramienta y cómo acabó. Nunca los datos. Se guardan en memoria los últimos 200.

Una sección es **sensible** cuando sus datos no deben salir a una IA en la nube: contactos, teléfono, facturación, correo, fiscal y nóminas. Solo la ve un agente marcado como `local`. La Suite no puede comprobar dónde funciona un modelo: esa marca la pone la persona.

Las herramientas `_buscar`, `_ver`, `_guardar` y `_borrar` de cada ficha se generan a partir de `Tablas.kt`. La memoria y las rutinas empiezan por `asistente_`. La referencia completa está en [HERRAMIENTAS.md](HERRAMIENTAS.md).

## 4. Conectar un agente por MCP

En Android, el servidor está en la aplicación **Agente** y da acceso a todas las instaladas. No hay que conectar cada una.

Dirección: `http://EQUIPO:8765/mcp`. Cabecera: `Authorization: Bearer suite_…`.

```json
{
  "mcpServers": {
    "suite": {
      "type": "http",
      "url": "http://192.168.1.50:8765/mcp",
      "headers": { "Authorization": "Bearer suite_…" }
    }
  }
}
```

El nombre exacto de los campos cambia según el programa.

- **Transporte:** HTTP con respuestas JSON. Sin sesiones ni SSE; `GET /mcp` devuelve 405.
- **Versiones:** 2025-11-25, 2025-06-18 y 2025-03-26. Los clientes que prueban primero `server/discover` (versión de 2026) reciben «método no admitido» y deben bajar al saludo clásico. El SDK oficial de Python 2.3 lo hace solo.
- **Métodos:** `initialize`, `ping`, `tools/list` y `tools/call`. `tools/list` solo enseña lo que ese agente puede usar.
- **Anotaciones:** `readOnlyHint` en las de leer y `destructiveHint` en las delicadas.
- **Espera:** una herramienta delicada puede tardar hasta 120 s en contestar. Pon en el cliente un límite mayor.

Para probar desde Windows, Linux o Termux:

```bash
pip install "mcp>=2"
python herramientas/probar_mcp.py http://192.168.1.50:8765/mcp suite_… contactos_resumen_dia
```

Desde el propio móvil (Termux u otra app), la dirección es `http://127.0.0.1:8765/mcp` y no hace falta abrir la red.

### Consejos para el agente

- Empezar por `suite_secciones`.
- Buscar antes de guardar: las referencias (cliente, artículo, proveedor) se dan por su `id`.
- Para cambiar una ficha basta con mandar el `id` y los campos que cambian. Las **listas se sustituyen enteras**: para añadir un teléfono hay que mandar también los que ya había.
- Fechas `AAAA-MM-DD`, horas `HH:MM` e importes con punto decimal, aunque se acepta la coma.

## 5. API REST

| Petición | Qué hace |
| --- | --- |
| `GET /api/herramientas` | Las herramientas que puede usar ese agente, con su esquema |
| `POST /api/herramientas/{nombre}` | Ejecuta una. El cuerpo son sus datos en JSON |

```bash
curl -H "Authorization: Bearer suite_…" -d '{"texto":"chapa"}' \
     http://192.168.1.50:8765/api/herramientas/inventario_buscar
```

La respuesta es `{"resultado": …}` o `{"error": "…"}`.

| Código | Significado |
| --- | --- |
| 400 | Petición o JSON mal formados |
| 401 | Falta la clave o no es válida |
| 403 | Viene de una página web o de fuera de la red privada |
| 404, 405 | Ruta o método que no existen |
| 413 | Más de 1 MB |
| 422 | Sin permiso, datos incorrectos o acción rechazada. El motivo va en `error` |

## 6. El asistente interno y la secretaría

`Asistente` mantiene la conversación y repite, hasta diez veces, el ciclo de preguntar al modelo, ejecutar las herramientas que pida y devolverle el resultado.

**Modelos.** Todos cumplen `ModeloIA`:

- `FreeLlm`: el FreeLLMAPI que va dentro de Agente. Ver «FreeLLMAPI incluido» en la sección 11.
- `ModeloHttp`: cualquier servidor compatible con OpenAI (`/v1/chat/completions`). Manda `X-Session-Id` para que FreeLLMAPI mantenga el mismo modelo durante la charla.
- `ModeloTexto`: para el modelo del móvil, que solo recibe texto. Le describe las herramientas en una línea cada una y entiende la respuesta `{"herramienta": …, "datos": …}`. Quita los huecos que los modelos pequeños rellenan con «[por definir]»; si aun así el JSON no vale, se lo devuelve para que lo repita, sin enseñárselo a la persona.

**Selección de herramientas.** Mandar las cerca de cien herramientas en cada paso gastaría miles de tokens. `Asistente.elegir` puntúa cada una según las palabras de la pregunta, las de las preguntas recientes y lo ya usado, y manda 10 al modelo local o 24 al de red. Las palabras que aparecen en muchas herramientas pesan menos, unas pocas equivalencias («manda», «cuántas quedan», «el IVA») acercan el habla a los nombres, y ninguna sección ocupa más de un tercio del sitio: un encargo suele tocar varias.

**Memoria.** Hasta 200 notas. En cada pregunta se incluyen las 12 más relacionadas. Es recuperación de notas, no entrenamiento del modelo.

**Rutinas.** Se miran cada 30 segundos. El asistente las ejecuta con el riesgo limitado a `ESCRIBIR`, así que las herramientas delicadas ni siquiera aparecen en su lista. La fecha se anota antes de empezar, para que un fallo no las repita sin fin. Se guardan los últimos 100 informes.

## 7. Datos

### Dónde están

| Sistema | Carpeta |
| --- | --- |
| Android | `files/suite/`, privada de cada aplicación |
| Windows | `%USERPROFILE%\Suite\` |
| Linux | `~/Suite/` |

La variable `SUITE_CARPETA` la cambia en el escritorio. Dentro están `datos/`, `documentos/` y `multimedia/`. En el escritorio, `abierta.lock` impide abrir dos a la vez.

### Formato

`datos/datos.jsonl` es un diario. Cada línea es una transacción completa:

```json
[{"t":"clientes","id":"1","d":{"id":"1","nombre":"Ana S.L."}},{"t":"_numeros","id":"clientes","d":{"n":1}}]
```

`d` vale `null` al borrar. Las propiedades que esto garantiza:

- **Todo o nada.** Una transacción se escribe en una sola operación, seguida de `fsync`. Si falla algo antes, se deshace también en memoria.
- **Resiste cortes.** Una línea a medias se aparta a `datos-danados.txt` y el resto se conserva.
- **No repite identificadores,** ni siquiera después de borrar.
- **Se compacta solo** al abrir, cuando más de la mitad del diario es historia.

Todo se tiene en memoria. Está pensado para un negocio pequeño: decenas de miles de fichas, no millones.

### Tablas

`contactos` (en el escritorio), `citas`, `tareas`, `rutinas`, `proveedores`, `precios`, `compras`, `articulos`, `movimientos`, `clientes`, `ventas`, `empleados`, `nominas`, `marcadores`, `memoria`, `informes`, `cuentas`, `agentes` y `ajustes`.

Los campos de cada una, sus tipos y sus comprobaciones están en `Tablas.kt`. De ahí salen a la vez el formulario, la validación y el esquema para el agente.

### Copias

`.suite` = `SUITE1` + sal de 16 bytes + vector de 12 bytes + diario cifrado con AES-256-GCM. La clave se deriva de la contraseña con PBKDF2-HMAC-SHA256 y 210 000 vueltas. Al recuperar, el contenido se comprueba entero antes de tocar los datos actuales. La copia de Agente junta los diarios de todas las aplicaciones; al recuperarla, cada una toma sus tablas, y la que no tiene ninguna en la copia no se toca. El formato es el mismo en el escritorio y en la versión 1.

## 8. Lógica de negocio

Los importes son `BigDecimal`, redondeados a céntimos hacia arriba en el medio. El IVA se calcula por tipo sobre la suma de sus bases.

### Ventas

`borrador → emitido → cobrado`. Al emitir:

1. Se comprueba que la fecha no sea anterior a la de la última factura de la serie.
2. Se asigna el número, correlativo por tipo y año: `P`, `A`, `F` y `R` (rectificativas).
3. Se calcula la huella SHA-256 del contenido y de la huella del documento anterior de la serie.
4. Un albarán, o una factura que no venga de un albarán, descuenta existencias.

`Gestion.alterados()` recorre las cadenas y el autochequeo avisa si algo no cuadra. Esta huella es un control interno: **no** es la de TicketBAI ni la de VERI\*FACTU. No se generan XML firmados, códigos QR ni envíos.

### Nóminas

Régimen general con los parámetros de 2026 de mekari-oficina-ia (Orden PJC/297/2026):

| Concepto | Trabajador | Empresa |
| --- | --- | --- |
| Contingencias comunes | 4,70 % | 23,60 % |
| MEI | 0,15 % | 0,75 % |
| Desempleo, indefinido | 1,55 % | 5,50 % |
| Desempleo, temporal | 1,60 % | 6,70 % |
| Formación profesional | 0,10 % | 0,60 % |
| FOGASA | | 0,20 % |
| Accidentes de trabajo | | 1,50 %, orientativo; depende de la actividad |

Base máxima, 5.101,20 €; mínima general, 1.424,40 €, proporcional a la jornada. Por encima de la máxima se aplica la cuota de solidaridad. Para otro año hay que cambiar las constantes de `Laboral.kt`; mientras tanto, la nómina lleva un aviso.

La remesa es `pain.001.001.03` con propósito `SALA`.

### Fiscal

`Fiscal.borrador` agrupa por concepto, no por casilla. Los plazos están en `Fiscal.plazos`: 20 del mes siguiente en territorio común y 25 en Bizkaia, con las excepciones del cuarto trimestre. No tienen en cuenta los festivos.

## 9. Documentos de Office y PDF

**Office.** `Paquete` abre el ZIP y solo reescribe las partes que cambian, así que estilos, imágenes y macros se conservan. Se rechazan los archivos con `DOCTYPE`, para evitar entidades externas, y los que descomprimidos pasan de 200 MB.

**Fórmulas.** Se guardan en inglés, como hace Excel por dentro, aunque se escriban en español. El evaluador detecta referencias circulares (`#ERROR`). Si una fórmula usa algo que no conoce, enseña el último valor guardado. Al guardar se marca `fullCalcOnLoad` para que Excel lo recalcule todo.

**PDF.** Versión 1.4, A4, con Helvetica sin incrustar y codificación Windows-1252. Los caracteres de fuera de esa tabla, como el chino o los emojis, salen como `?`.

## 10. Correo

JavaMail 1.6.7 en su variante para Android, la misma en el escritorio. Cada cuenta mantiene abierta una conexión IMAP.

- TLS directo en los puertos 993 y 465; `STARTTLS` **obligatorio** en los demás. Se comprueba el certificado y que corresponda al servidor.
- Los mensajes se marcan para borrar de uno en uno con `UID EXPUNGE`, para no llevarse otros.
- Las carpetas de enviados, papelera y borradores se localizan por su atributo (`\Sent`, `\Trash`, `\Drafts`) y, si el servidor no lo da, por los nombres habituales.
- El HTML se convierte a texto. No se descargan imágenes ni se ejecuta nada.
- No hay OAuth. Gmail, Outlook y Yahoo necesitan una contraseña de aplicación.

## 11. Motor de IA local

Solo en la aplicación Agente, con **LiteRT-LM 0.20.0**. Es el motor de facturas-ia, en una versión más nueva.

| Modelo | Descarga | Memoria |
| --- | --- | --- |
| Gemma 4 E2B | 2,5 GB | 5 GB o más |
| Gemma 4 E4B | 3,5 GB | 10 GB o más |

Los mínimos de memoria son una estimación prudente, no una medida.

- **Descarga:** la lleva el gestor de Android. Antes se pide a Hugging Face el tamaño y la huella SHA-256 publicados en ese momento, y al terminar se comprueban.
- **Versión fija:** cada dirección del catálogo apunta a una revisión concreta. A finales de 2026 cambiaron el archivo de E2B por un formato que LiteRT-LM 0.18.1 no sabe abrir, y con la dirección genérica la app habría dejado de funcionar. Al subir de versión el motor, hay que probar y actualizar las dos cosas a la vez.
- **Acelerador:** GPU y, si falla, CPU. La NPU solo se prueba con modelos compilados para ese chip, que lo llevan en el nombre (`…_Google_Tensor_G5.litertlm`).
- **Medición:** tres respuestas por acelerador. Se queda con el de mejor mediana.

**Autoajuste.** Antes de cargar o generar se escribe en `motor.json` qué se está haciendo. Si el proceso muere en medio, en el siguiente arranque se junta esa nota con el motivo que da Android:

| Qué pasó | Qué hace |
| --- | --- |
| Faltó memoria | Contexto a la mitad, hasta 2048 |
| Se cayó al cargar en GPU o NPU | Descarta ese acelerador con ese modelo |
| La persona cerró la app | Nada |
| Sesión estable después de reducir | Recupera el contexto |
| Menos de 4 tokens/s | Propone un modelo más pequeño |
| App o Android actualizados | Olvida los fallos y vuelve a medir |

### FreeLLMAPI incluido

El APK de Agente lleva el servidor FreeLLMAPI 0.16.55 y Node.js 24.23.0 para Android, tomados del APK que publica [Freellmapi-apk](https://github.com/JosebaMuro/Freellmapi-apk) (`v0.16.55-android.2`). La tarea `:app:freellmapi` lo descarga al compilar, comprueba su SHA-256 y saca de él `server.zip`, los certificados, la lista de bibliotecas y los `.so`. Para actualizarlo, publica allí una versión nueva y cambia la versión y las sumas en `app/build.gradle.kts`.

| Pieza | Qué hace |
| --- | --- |
| `core/FreeLlm.kt` | Crea la cuenta (`POST /api/auth/setup`, o `login` si ya existe), pide la clave unificada (`GET /api/settings/api-key`) en cada turno, por si se cambia en el panel, y entrega un `ModeloHttp` que conserva la sesión |
| `freellm/NodoIncluido.kt` | El proceso: extrae el servidor la primera vez y tras cada actualización, enlaza las bibliotecas de Node con su nombre original y lo arranca en `127.0.0.1:3001`, o en un puerto libre si ese está ocupado |
| `freellm/Panel.kt` | El panel en un `WebView`, con la sesión ya iniciada, y la pantalla de Ajustes |

- Node viaja como `libnode_exec.so` porque Android solo deja ejecutar lo que está en la carpeta de bibliotecas nativas. Por eso `useLegacyPackaging` sigue activo.
- La contraseña de la cuenta y la clave que cifra las claves de los proveedores son aleatorias y se guardan con `Secretos` (Android Keystore). Si se pierden, hay que volver a poner las claves.
- No se usa el modo `FREEAPI_DESKTOP`, que abre sesión a cualquier programa del mismo equipo. Otra aplicación del móvil puede llegar al puerto, pero sin la clave recibe un 401.
- Es un servidor de modelos, no una puerta para agentes: no da acceso a ninguna herramienta ni a ningún dato de la Suite, y por eso no choca con la regla de no abrir otros servidores.
- Si Agente muere de golpe, su Node puede seguir vivo: al arrancar se buscan en `/proc` los procesos lanzados con ese `index.js` y se cierran.
- Se para con `SIGTERM` al elegir otro modelo o con **Parar FreeLLMAPI**.
- En una instalación nueva, FreeLLMAPI activa él solo los proveedores que no piden clave en cuanto consigue su catálogo por internet (`keyless-defaults`). Hasta entonces, y si no hay ninguno, responde 503 con `no_providers_configured`; `ModeloHttp` lo convierte en «aún no tiene ningún proveedor listo».

### Descarga del modelo

La lleva `DownloadManager`. `Modelos.avisoDatos` decide si hay que preguntar: con una conexión de pago (`isActiveNetworkMetered`) se enseña el tamaño y la persona elige. `descargar(modelo, conDatos)` pone `setAllowedOverMetered` y `setAllowedOverRoaming` según lo elegido. Una descarga en `PAUSED_QUEUED_FOR_WIFI` se puede volver a pedir con datos; empieza de cero, que es donde estaba.

## 12. Partes propias de Android

| Archivo | Qué hace |
| --- | --- |
| `ContactosAndroid.kt` | Los contactos del sistema como una `Fuente` más. Al guardar toca solo lo que ha cambiado y solo en la cuenta principal, nunca lo de WhatsApp y similares. Los lee una vez y los conserva hasta que Android avisa de un cambio |
| `Puente.kt` | El puente entre aplicaciones y `Extras`, lo que solo tiene alguna |
| `SuiteApp.kt` | Sabe qué sección es por el final de su paquete |
| `PlataformaAndroid.kt` | Secretos con Android Keystore, imágenes, llamadas y registro |
| `app/src/multimedia/…/Propio.kt` | Edición de audio y vídeo con Media3 |
| `ServicioAgentes.kt` | Servicio en primer plano (`specialUse`) que mantiene el servidor. Solo si se admite la red impide que se duerman la wifi y el procesador |
| `Avisos.kt` | Alarma para el siguiente aviso de la agenda; se reprograma al sonar, al cambiar los datos y al encender el móvil |
| `Navegador.kt` | GeckoView 162 con protección estricta. El motor se carga al abrir la primera página |
| `Tonos.kt` | Tonos, volúmenes y tono por contacto |
| `motor/` | LiteRT-LM, descarga y autoajuste |

**Permisos.** Cada aplicación declara solo los suyos:

| Aplicación | Permisos |
| --- | --- |
| Agente | Internet, estado de la red y la wifi, servicio en primer plano, notificaciones y arranque |
| Contactos | Contactos, notificaciones y arranque |
| Teléfono | Contactos, llamar, registro y modificar ajustes |
| Correo, Navegador | Internet y estado de la red; el Navegador, además, audio |
| Multimedia | Los que añade Media3: estado de la red y no dormir |
| Las demás | Ninguno |
 «Modificar ajustes» solo para cambiar tonos. `usesCleartextTraffic` solo está activo en Agente y en el Navegador: FreeLLMAPI y Ollama hablan HTTP en la red local.

## 13. Partes propias del escritorio

`escritorio/` usa Compose Multiplatform 1.11 con un Java recortado dentro.

- **Secretos:** AES-256-GCM con una clave en `datos/secretos.clave`, legible solo por el usuario en Linux. En Windows depende de los permisos de la carpeta del usuario. Protege frente a otros usuarios y frente a copias sueltas de `secretos.bin`, no frente a un programa que se ejecute con tu cuenta.
- **Imágenes:** se leen con Skia. WebP se puede abrir, pero se guarda con formato PNG.
- **Audio y vídeo:** con el `ffmpeg` del `PATH`.

| Opción | Uso |
| --- | --- |
| `--version` | Enseña la versión |
| `--chequeo` | Pasa el autochequeo y termina con 0 si no hay fallos |
| `--capturas CARPETA` | Guarda imágenes de todas las pantallas con datos inventados |

En Windows el programa no tiene consola, así que no se ve lo que escriben; el código de salida sí funciona.

## 14. Pantallas y avatares

`Vista` es lo que las pantallas piden a cada sistema: elegir archivos, compartir, dictar, navegador… Lo que un sistema no ofrece vale `null` y la pantalla se adapta.

`Lista`, `Detalle` y `Formulario` (`Fichas.kt`) sirven para cualquier `Tabla`. El trabajo pesado va siempre en segundo plano, con `Tarea` o `calcular`.

Cada carpeta de `avatares/` es un paquete Muse de [9000-tokens](https://github.com/JosebaMuro/9000-tokens):

| Archivo | Uso |
| --- | --- |
| `avatar.json`, `avatar.webp` | Manifiesto e imagen fija |
| `animations/*.mp4` | Clips para Infinito. No van dentro de las aplicaciones |
| `cuadros/*.webp` | Los ocho cuadros que anima la Suite: dos por estado |

| Estado | Cuándo |
| --- | --- |
| `idle` | En reposo |
| `working` | Una herramienta está consultando |
| `making_something` | Está creando o cambiando algo |
| `milestone_level_up` | Ha terminado un cambio |

`python herramientas/avatares.py` los vuelve a dibujar.

## 15. Seguridad

| Riesgo | Medida |
| --- | --- |
| Que otra aplicación del móvil lea los datos | El puente solo contesta a las que llevan la misma firma. La prueba del emulador lo intenta como administrador del sistema y es rechazado |
| Que entre alguien de fuera | El servidor escucha solo en el propio equipo salvo que se abra a la red. Aun así, solo admite direcciones privadas, locales o de VPN (100.64.0.0/10) |
| Que una web use el servidor | Se rechaza cualquier petición con cabecera `Origin` |
| Robo de claves | Solo se guarda su huella SHA-256. Cada fallo cuesta 300 ms. Se comparan en tiempo constante |
| Escuchar la red | La conexión es HTTP **sin cifrar**. Fuera de una red de confianza, hay que usar una VPN |
| Instrucciones escondidas en correos, webs o documentos | Se avisa al modelo de que son datos. La defensa de verdad es que lo delicado lo aprueba siempre la persona, con el resumen que escribe la Suite |
| Que el agente curiosee la red de casa | `navegador_leer` rechaza direcciones privadas, también después de una redirección |
| Salirse de la carpeta | Los nombres de archivo se limpian y solo se usan dentro de Documentos o Multimedia |
| Códigos de línea (`*21*…#`) | El agente no puede marcarlos directamente: se quedan escritos para que los confirme la persona |
| Fórmulas en los CSV | Los textos que empiezan por `=`, `+` o `@` se neutralizan |

Lo que **no** cubre: un móvil o un ordenador ya comprometidos, ni un modelo en la nube marcado a propósito como local.

## 16. Rendimiento

Medido en un servidor de dos núcleos, ya en caliente, con 10 000 artículos, 50 000 movimientos, 2 000 clientes y 5 000 facturas. Un móvil va varias veces más despacio, pero la proporción se mantiene.

| Operación | Versión 2.0.0 | Versión 2.0.1 |
| --- | --- | --- |
| Abrir la base de datos | 0,19 s | 0,18 s |
| Buscar entre 10 000 artículos | 50 ms | 3 a 7 ms |
| Buscar entre 5 000 facturas | 63 ms | 1 a 13 ms |
| Listar 10 000 artículos | 18 ms | 6 a 8 ms |
| Existencias de todo el inventario | 23 ms | Al momento, hasta que cambian |
| Emitir una factura habiendo 5 000 | 19 ms | 2,5 ms |
| Preparar una factura pedida hablando | 93 ms | 8 ms |
| Borrador del IVA de un trimestre | 24 ms | 10 ms |
| Pedir una factura y mandarla, con el modelo del móvil en el emulador | 46 a 60 s | 16 s, casi todo lo que tarda la propia prueba en leer la pantalla y pulsar Aceptar |

Decisiones que más ayudan:

- Cada tabla tiene una **marca** que cambia cuando cambian sus fichas (`Datos.marca`). Con ella se guardan el índice de búsqueda, ya ordenado y sin tildes, las existencias y lo pendiente de cobro, y solo se rehacen cuando hace falta.
- Las fichas se copian pieza a pieza, no escribiendo y volviendo a leer su JSON, y los cálculos que solo leen no copian nada.
- Un encargo dicho entero («hazle a Ana una factura de dos rejas y mándasela») se resuelve con reglas fijas (`Asistente.atajo`), sin pasar por el modelo. Si algo no está claro, sigue el modelo con el aviso delante.
- El autochequeo pasa todas sus comprobaciones a la vez, y pregunta a la vez a todas las aplicaciones.

- Las listas de correo traen solo cabeceras, y la conexión se reutiliza.
- Los deslizadores del editor de imágenes trabajan sobre una copia de 900 píxeles; el tamaño real se calcula al guardar.
- El desenfoque tarda lo mismo con cualquier radio.
- El asistente manda al modelo solo las herramientas que vienen a cuento.
- En reposo los avatares solo se redibujan al parpadear, y no se animan si el sistema lo pide.
- GeckoView y el modelo de IA no se cargan hasta que se usan.

- En Android, R8 quita de cada aplicación lo que no usa, y cada una lleva solo su avatar y las bibliotecas que necesita.
- Una tabla de otra aplicación solo viaja si ha cambiado: cada aplicación lleva la cuenta de sus cambios y contesta con ese número.

En la compilación: los módulos se compilan en paralelo, con caché de Gradle y de configuración; cada cambio cancela la compilación anterior de su rama; los cambios que solo tocan documentos no compilan nada; la prueba en el emulador se hace solo fuera de `main`.

## 17. Compilar

Hace falta JDK 17. Para Android, además, su SDK y la variable `ANDROID_HOME`; sin ella, Gradle omite `app` y `comun`.

```bash
./gradlew :core:test                           # pruebas de la lógica
./gradlew :escritorio:run                      # abre la versión de escritorio
./gradlew :escritorio:packageDeb               # en Linux
./gradlew :escritorio:packageMsi               # en Windows
./gradlew :escritorio:createDistributable      # carpeta portátil
./gradlew :app:assembleRelease                 # las trece aplicaciones
./gradlew :app:assembleCorreoRelease           # solo una
./gradlew :app:assembleRelease -Pabi=x86_64    # para el emulador
```

| Pieza | Versión |
| --- | --- |
| Gradle / Android Gradle Plugin | 9.7.1 / 9.3.2 |
| Kotlin | 2.4.0 |
| Compose Multiplatform / Compose BOM | 1.11.1 / 2025.04.01 |
| SDK de Android | Mínimo 31, objetivo 35, compila con 37.2 |
| GeckoView | 162 |
| Media3 | 1.10.1 |
| LiteRT-LM | 0.20.0 |

R8 reduce el código, pero no cambia los nombres. JavaMail, LiteRT-LM y las clases `Propio` se conservan en `app/reglas.pro` porque se buscan por su nombre.

### Clave de firma

Desde la 2.0.1 todas las aplicaciones van firmadas con la clave del proyecto. Por eso se actualizan unas encima de otras y se hablan aunque sean de versiones distintas. Su huella SHA-256 es:

`AA:E5:3F:73:A2:C5:1D:B4:46:C5:31:D5:6D:BC:96:36:A1:E7:7D:C0:1E:43:A1:EF:4C:06:92:2A:F1:21:81:E0`

Compruébala con `apksigner verify --print-certs archivo.apk`. Un APK con otra huella no es de este proyecto, y las demás aplicaciones no le contestarán.

La clave no está en el repositorio. Quien publica tiene el archivo `suite.jks`, con el alias `suite`, y su contraseña. **Si se pierden, no se podrá actualizar ninguna aplicación instalada**: guárdalos en un gestor de contraseñas y en una copia aparte.

Hay dos formas de firmar:

- **Automática.** En *Settings → Secrets and variables → Actions* del repositorio, guarda el archivo en base64 (`base64 -w0 suite.jks`) como `CLAVE_FIRMA_BASE64` y la contraseña como `CLAVE_FIRMA_PASSWORD`. Desde entonces GitHub firma y publica solo.
- **A mano.** Sin esos secretos, GitHub firma con una clave de un solo uso y publica la versión como **provisional**. `herramientas/firmar.sh v2.0.2 suite.jks contraseña.txt` descarga los APK, los firma y los deja en la rama `firmados`. Allí, GitHub comprueba que llevan la huella de `HUELLA_FIRMA`, los pone en la versión y la marca como definitiva. Después se borra la rama.
- **De desarrollo.** Mientras se prueba, `firmar.sh` admite también la clave de desarrollo, cuya huella está en `HUELLA_DESARROLLO`. Los APK se ponen en la versión igual, pero esta sigue siendo **provisional**. Sirve para que las versiones de prueba se instalen unas encima de otras; no se instalan encima de las definitivas ni al revés. Esa clave tampoco está en el repositorio.

Una bifurcación del proyecto necesita su propia clave (`keytool -genkeypair -keystore suite.jks -alias suite -keyalg RSA -keysize 4096 -validity 10000`) y otro nombre de paquete: sus aplicaciones no se mezclan con estas.

## 18. Pruebas

| Prueba | Qué cubre |
| --- | --- |
| `NucleoTest` | Permisos, confirmación, secciones sensibles, servidor y protocolo |
| `ArranqueTest` | Autoajuste del motor y autochequeo |
| `SuiteTest` | Datos, ventas, nóminas, fiscal, contactos, Office, web, imagen, asistente, secretaría y rendimiento |
| `EcosistemaTest` | Varias aplicaciones en la misma máquina: del contacto al correo, entregas sin repetir, aplicaciones que faltan, que no contestan o que hay que despertar, archivos y copias |
| `FreeLlmTest` | El FreeLLMAPI incluido contra uno de mentira con sus mismas respuestas. Con `SUITE_PRUEBA_FREELLM=carpeta-de-server.zip-descomprimido` y Node 22.13 o posterior, también contra el servidor de verdad |
| `ReferenciaTest` | Que `docs/HERRAMIENTAS.md` coincide con el código |
| `herramientas/probar_android.py` | Las trece en un emulador: cada una sola, y todas con un agente creado desde la pantalla. Con `--correo`, manda la factura a un servidor real con TLS y abre el PDF que llega. Con `--modelo ARCHIVO`, se lo encarga al modelo del móvil. También quita aplicaciones a mitad y prueba que un extraño no entra por el puente |

Si cambias una herramienta, regenera la referencia: `REGENERAR=1 ./gradlew :core:test`.

La prueba corre en GitHub en un emulador de Android 14, en cualquier rama que no sea `main`. Necesita permiso de administrador y cambia contactos: no la pases en tu móvil. Para el correo, `correo_prueba.sh` levanta Dovecot y un SMTP con un certificado de mentira, que solo acepta lo compilado con `-Pprueba`.

## 19. Publicar una versión

1. Cambia el número de `VERSION` y escribe `docs/NOVEDADES.md`.
2. Regenera los PDF de los manuales: `python herramientas/manuales.py`.
3. Súbelo a una rama y espera a que pase todo, incluido el emulador.
4. Llévalo a `main`. Al terminar la compilación, GitHub Actions crea la versión con los programas, el código fuente, los manuales y `SHA256SUMS.txt`.
5. Si la clave no está en los secretos, la versión sale como provisional: fírmala con `herramientas/firmar.sh`.
6. Tras crear la versión, la tarea `datos` empaqueta los demás proyectos y sube sus volúmenes `.dat`, uno por sistema. Tarda bastante más que el resto: hasta que termine, la versión no tiene datos sin conexión.

Si la versión de `VERSION` ya está publicada, no hace nada.

## 20. Ampliar la Suite

**Un campo nuevo.** Añádelo a su `Tabla` en `Tablas.kt`. Aparecerá en el formulario, en la ficha, en la búsqueda y en las herramientas del agente.

**Una herramienta nueva.** En `Suite.registrar`:

```kotlin
h("inventario_etiqueta", Seccion.INVENTARIO, "Guarda en Documentos la etiqueta de un artículo.", Riesgo.ESCRIBIR,
    esquema("id", "id" to "id del artículo")) { a ->
    hecho(crearEtiqueta(a.texto("id")).name)
}
```

El nombre empieza siempre por el de su sección. Todo lo que salga de la Suite o no se pueda deshacer es `CONFIRMAR`, con un `resumen` que diga exactamente qué va a pasar. La descripción es lo que leen el modelo y el selector de herramientas: usa las palabras que usaría una persona.

**Una aplicación nueva.** Añade su sección a `Seccion`, sus tablas a `Tablas`, sus herramientas a `Suite.registrar` y su pantalla a `ContenidoSeccion`. Después, su avatar, su línea en `piezas` (`app/build.gradle.kts`), su paquete en `<queries>` y `app/src/<sección>/AndroidManifest.xml` si necesita permisos. Agente la encontrará sola.

**Otro sistema.** Implementa `Plataforma` (lógica) y `Vista` (pantallas).

## 21. El ecosistema en Android

### Qué es de quién

`Tablas.duena(tabla)` dice qué sección guarda cada tabla. `Reparto` es lo que ven los cálculos: si la tabla es propia, va al almacén; si no, se la pide a su aplicación. Por eso `Gestion`, `Fiscal` o `Secretaria` son iguales en una aplicación suelta y en el programa de escritorio.

| Operación con una tabla ajena | Qué ocurre |
| --- | --- |
| Leer | Se pide entera y se guarda en memoria. A los dos segundos, o cuando la otra avisa de un cambio, se vuelve a preguntar, y solo viaja si ha cambiado |
| Guardar | Se le pide a su aplicación, que la valida con sus reglas |
| Borrar | No se puede: se hace desde su aplicación |
| La aplicación no está | Se lee vacía. `falta(tabla)` dice cuál es, y Fiscal marca el borrador como INCOMPLETO |

### El puente

Cada aplicación publica un `ContentProvider` (`ProveedorPuente`) en `app.suite.<sección>.puente`. Solo atiende `call()`. Android la arranca si no está en marcha, sin enseñar nada.

**Seguridad.** Antes de hacer nada comprueba con `checkSignatures` que quien llama lleva la misma firma. Después usa `clearCallingIdentity`, así que trabaja con sus propios permisos: Facturación puede leer contactos a través de Contactos sin tener ella el permiso. Se comprueba en el código y no con un permiso de Android propio porque, al desinstalar la aplicación que lo define, las demás podrían perderlo.

| Orden | Para qué |
| --- | --- |
| `herramientas`, `estado` | Qué ofrece, qué versión es y qué le falta |
| `resumen`, `ejecutar` | Explicar y hacer una herramienta. Las delicadas exigen `confirmada` |
| `tabla`, `guardar`, `entregar` | Leer, guardar y recibir entregas |
| `empresa` | Igualar los datos de la empresa; gana el cambio más nuevo |
| `archivos`, `archivo` | Listar y abrir archivos |
| `exportar`, `importar` | Copias de seguridad |
| `pantalla` | Qué enseñar cuando se ponga delante |

Los textos de más de 100 000 caracteres viajan en un archivo temporal ya borrado cuyo descriptor se pasa abierto, porque Android no deja pasar más de 1 MB por llamada. Se usa `acquireUnstableContentProviderClient`: si la otra aplicación se cierra de golpe, llega un error en lugar de cerrarse también la que llama.

### Confirmar y hacer

1. Agente pide el `resumen` a la aplicación dueña. Lo escribe ella, no el modelo.
2. La persona lo acepta en Agente.
3. Agente vuelve a pedir el resumen. Si ha cambiado, no se hace nada.
4. Agente manda `ejecutar` con `confirmada`.

### Entregas que no se pierden ni se repiten

Al emitir, Facturación tiene que descontar existencias en Inventario. En la misma transacción que la factura se guarda una fila en `_salidas` con una clave única. Al terminar se entrega; si Inventario no contesta, se reintenta al abrir la aplicación o en la siguiente operación. Inventario apunta las claves recibidas en `_recibidas` y descarta las repetidas. El autochequeo dice cuántas quedan por entregar.

### Identificadores y archivos

- Los identificadores llevan tres letras propias de cada instalación y tabla, como `kqz12`. Si se reinstala Inventario, un artículo nuevo no puede confundirse con el que guarda una factura antigua. En el escritorio son números.
- Los archivos se nombran `facturacion/Factura F-2026-0001.pdf`. `Suite.archivo()` los busca con o sin la sección delante y trae una copia. Nunca se usan carpetas públicas.

### Trabajos completos

`Oficina` reúne los encargos que cruzan secciones. Un modelo pequeño se pierde encadenando cinco herramientas; con dos, acierta más.

| Herramienta | Qué hace |
| --- | --- |
| `facturacion_preparar` | Busca al cliente; si no existe, lo crea desde Contactos. Recibe en `encargo` las palabras de la persona («2 rejas y un montaje de 80 euros») y `Encargo` las convierte en líneas con reglas fijas. Completa los precios con Inventario y deja el borrador y su PDF. Ante dos resultados, no elige: los devuelve |
| `facturacion_enviar` | Emite, si hace falta, y manda el PDF con Correo. Una sola confirmación, con la factura y el correo enteros. Si el correo falla, al repetir no se vuelve a emitir |

En el emulador, cinco formas de pedir una factura a Gemma 4 E2B dieron entre 0 y 5 aciertos de 5 según se fue ajustando, y con el mismo código variaba de una pasada a otra. Por eso el encargo completo ya no depende de él: las cantidades y los precios salen de las palabras de la persona (`Encargo`), y el modelo solo interviene cuando la frase no se entiende o falta algo.

### Agente

`Suite.descubrir()` apunta en el núcleo de Agente las herramientas de cada aplicación instalada. El catálogo se guarda con la fecha de instalación de cada una, para no arrancarlas todas al abrir. Al instalar o quitar una, Android avisa y se rehace.

### Despertar a la que no contesta

Android para las aplicaciones que no se usan, y algunos fabricantes no dejan que otra las arranque. Cuando el puente de una aplicación no se puede abrir, `VecinosAndroid.llamar` lanza `SinContestar`, que significa que la orden **no ha llegado**: se puede repetir sin miedo a hacerla dos veces. `Vecinos.insistir` llama entonces a `despertar(aplicación, paso)` y repite la orden:

| Paso | Qué hace | Cuándo |
| --- | --- | --- |
| 0 | Envía un aviso a `app.suite.Despertador` con `FLAG_INCLUDE_STOPPED_PACKAGES` y espera hasta 1,5 s a que el puente conteste | Siempre |
| 1 | Abre `app.suite.Despierta`, una actividad sin pantalla (`Theme.NoDisplay`) que se cierra en `onCreate`, y espera hasta 5 s | Solo si quien llama está a la vista: Android no deja abrir actividades desde segundo plano |

Ni `Despertador` ni `Despierta` hacen nada: basta con que el proceso arranque. Están exportados sin permiso porque no dan acceso a ningún dato; lo único que consigue quien los use es arrancar la aplicación. Si la aplicación se cierra **a mitad** de una orden, solo se repiten las consultas (`herramientas`, `estado`, `resumen`, `tabla`, `empresa`, `archivos`, `archivo`); en las demás se avisa, porque pueden haber llegado a hacerse. En el hilo de la pantalla la espera se queda en 0,3 s.

Una aplicación que no está en pantalla no puede abrir otras. Si una herramienta tiene que enseñar algo, devuelve `abrir` y lo abre Agente; si Agente tampoco está delante, pone una notificación.

## 22. Límites conocidos y decisiones

| Tema | Situación |
| --- | --- |
| Facturación oficial | Sin TicketBAI ni VERI\*FACTU. Las facturas llevan la leyenda «sin validez fiscal» |
| Correo | Cliente propio en lugar de una variante de Thunderbird para Android, que no funciona en Windows ni Linux. A cambio no tiene OAuth, cifrado PGP, vista HTML ni avisos de correo nuevo |
| Teléfono | No es la app de teléfono predeterminada: las llamadas se atienden en la del sistema. Una pantalla de llamada propia con un fallo podría impedir contestar o llamar a emergencias |
| Office | Edición de textos y celdas. No es un procesador completo |
| Navegador en el escritorio | Solo modo lectura; las páginas completas se abren en el navegador del sistema |
| IA local | Solo en Android. En el ordenador, por Ollama u otro servidor |
| FreeLLMAPI | Va dentro de Agente en Android (arm64). En el escritorio se conecta al que ya tengas en marcha |
| FreeLLMAPI y datos sensibles | El incluido reparte entre proveedores de internet. Solo ve las secciones sensibles si la persona lo permite (`ia_incluido_sensible`, `Suite.incluidoVeSensible`), tras un aviso; `ia_propia` no lo enciende. Viene apagado |
| FreeLLMAPI en segundo plano | Es un proceso hijo de Agente. Android puede cerrarlo si Agente lleva tiempo sin estar a la vista y sin su servidor en marcha; arranca otra vez con la siguiente pregunta |
| Despertar aplicaciones | El aviso funciona en Android sin modificar. Donde el fabricante bloquea el arranque en segundo plano hace falta que quien despierta esté en pantalla |
| Sincronización | No hay. Los datos se pasan con una copia |
| Aplicaciones de terceros | No pueden entrar por el puente. Para ellas están MCP y REST, con clave y permisos |
| Avisos de Facturación en Agente | Se calculan al abrir Agente, no en segundo plano |
| Comunicación con agentes | HTTP sin TLS |

## 23. Proyectos y datos sin conexión

La sección `PROYECTOS` es el panel de los demás repositorios. No es sensible: no guarda datos personales, así que un agente en la nube puede usarla. Todo está en `core/.../Proyectos.kt`; por qué se une así y no reescribiendo, en [LENGUAJES.md](https://github.com/JosebaMuro/suite-android/blob/main/docs/LENGUAJES.md).

| Pieza | Qué hace |
| --- | --- |
| `Catalogo.todos` | Los proyectos públicos: repositorio, lenguaje, paquete de Android y un patrón por sistema que elige el archivo entre los de una versión |
| `Catalogo.piezas` | Las demás aplicaciones de la Suite, que en Android se instalan desde Proyectos |
| Tabla `propios` | Repositorios que añade la persona. Sin patrones: `Proyectos.elegir` puntúa por extensión y descarta lo de otro sistema o arquitectura |
| `Proyectos` | `publicado` (qué hay), `descargar` (con huella), `listo` (desempaqueta zip y tar.gz), `ejecutable` (qué arrancar dentro de una carpeta), `quitar` |
| `Red` / `RedGitHub` | Las consultas a GitHub. Solo acepta `api.github.com`, `github.com` y `*.githubusercontent.com`, sigue las redirecciones a mano y no manda la clave fuera de `api.github.com` |
| `Programas` | Lo que pone cada sistema: en Android, saber si un paquete está instalado, abrirlo o entregar el APK al instalador; en el escritorio, arrancar el proceso, saber si sigue vivo y pararlo (`ProgramasPc`) |
| `Volumenes` / `Empaquetador` | Leer y escribir los volúmenes `.dat` |

**Elección de versión.** Se piden las diez últimas versiones del repositorio y se toma la más nueva que tenga archivo para el sistema, porque no todas las versiones traen todos los sistemas. El resultado se recuerda media hora: sin clave, GitHub admite 60 consultas por hora.

**Sistemas.** `android`, `windows-x64`, `linux-x64`, `windows-arm64` y `linux-arm64`, según `Plataforma.nombre` y `os.arch`.

**Volúmenes.** `Suite-datos-<sistema>-0.dat` es el índice, en JSON: `formato`, `sistema`, la lista de `volumenes` (archivo, bytes, sha256) y la de `proyectos` (id, versión, archivo, bytes, sha256 y `desde`, su posición en el conjunto). Los volúmenes `-1.dat` en adelante son los archivos concatenados y cortados cada 2 000 000 000 bytes, por debajo de los 2 GiB que admite GitHub. Un archivo puede empezar en un volumen y acabar en otro. `Volumenes.sacar` lo copia leyendo solo los volúmenes que toca, y `Proyectos.descargar` comprueba después su huella.

La Suite busca el índice en `proyectos/datos` (adonde se traen en Android), en la carpeta escrita en los ajustes y en las de `Plataforma.carpetasDatos()`: Descargas, Escritorio y la carpeta desde la que se abrió.

**Crear los volúmenes.** `./gradlew :core:empaquetar -Psistema=windows-x64 -Pdestino=/ruta` descarga lo último de cada proyecto del catálogo, lo añade y borra la descarga antes de pasar al siguiente, de modo que basta con el espacio de los volúmenes más el del archivo mayor. Con `-Psolo=dialogo,juegos` se limita a unos pocos; así se prueba en cada compilación. Al acabar vuelve a leer lo escrito y compara una huella.

**Seguridad.** Abrir, cerrar y borrar son `CONFIRMAR`. Un zip no puede escribir fuera de su carpeta. Las claves de GitHub van en `Secretos`. En Android la instalación la hace siempre el instalador del sistema, con la persona delante.

**Límites.** No hay desinstalación: en Android se hace desde el sistema, y en el escritorio lo que se instala con un `.msi` o un `.deb` queda fuera de la Suite. El panel solo sabe si está en marcha lo que arrancó él. Los proyectos sin versión publicada aparecen como «Código» y solo se abre su página.
