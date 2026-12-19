# Suite: manual técnico

Versión 1.0.0. Para quien quiera conectar un agente, compilar, modificar o revisar la Suite.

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
21. [Límites conocidos y decisiones](#21-límites-conocidos-y-decisiones)

## 1. Visión general

```
 Persona                         Agente externo (MCP o REST)
    │                                      │ clave propia
    ▼                                      ▼
 Pantallas (Compose)                   Servidor HTTP
    │        │                             │
    │        └── Asistente ──┐             │
    │            (modelo)    ▼             ▼
    │                      Núcleo: permisos → confirmación → ejecutar → registro
    │                                      │
    ▼                                      ▼
           Suite: ventas, inventario, nóminas, fiscal, correo, documentos…
                    │                                   │
                    ▼                                   ▼
             Almacén (datos.jsonl)            Plataforma (Android, Windows, Linux)
```

- Una sola base de código en **Kotlin 2.4**. Toda la lógica está en `core`, que no conoce Android ni las pantallas.
- Las pantallas son **Compose** y las comparten Android y el escritorio.
- El asistente interno y los agentes externos usan **las mismas herramientas** y pasan por el mismo control. No hay un camino aparte.

## 2. Módulos y archivos

| Carpeta | Contenido |
| --- | --- |
| `core/` | Lógica, servidor y pruebas. Kotlin para JVM 17, sin Android |
| `ui/src/` | Pantallas. No es un módulo de Gradle: `app` y `escritorio` compilan estos mismos archivos |
| `app/` | Aplicación Android |
| `escritorio/` | Aplicación para Windows y Linux |
| `avatares/` | Un paquete de avatar por sección |
| `herramientas/` | Guiones de Python: avatares, prueba del APK, cliente MCP de ejemplo |
| `docs/` | Manuales |
| `.github/workflows/` | Compilación, pruebas y publicación |

### core

| Archivo | Responsabilidad |
| --- | --- |
| `Suite.kt` | Une todo: ajustes, agentes, servidor, correo y registro de herramientas. Define `Plataforma` |
| `Nucleo.kt` | `Herramienta`, `Riesgo`, `Agente`, permisos, confirmación, registro y estados de avatar |
| `Seccion.kt` | Las once secciones y cuáles son sensibles |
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
3. **Confirmación**, con un resumen de lo que va a pasar escrito por la Suite, no por el agente.
4. **Ejecución.** Los errores previstos (`ErrorHerramienta`) se enseñan tal cual. Los internos se sustituyen por un mensaje genérico.
5. **Registro.** Quién, qué herramienta y cómo acabó. Nunca los datos. Se guardan en memoria los últimos 200.

Una sección es **sensible** cuando sus datos no deben salir a una IA en la nube: contactos, teléfono, facturación, correo, fiscal y nóminas. Solo la ve un agente marcado como `local`. La Suite no puede comprobar dónde funciona un modelo: esa marca la pone la persona.

Las herramientas `_buscar`, `_ver`, `_guardar` y `_borrar` de cada ficha se generan a partir de `Tablas.kt`. La referencia completa está en [HERRAMIENTAS.md](HERRAMIENTAS.md).

## 4. Conectar un agente por MCP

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

- `ModeloHttp`: cualquier servidor compatible con OpenAI (`/v1/chat/completions`). Manda `X-Session-Id` para que FreeLLMAPI mantenga el mismo modelo durante la charla.
- `ModeloTexto`: para el modelo del móvil, que solo recibe texto. Le describe las herramientas en una línea cada una y entiende la respuesta `{"herramienta": …, "datos": …}`.

**Selección de herramientas.** Mandar las cerca de cien herramientas en cada paso gastaría miles de tokens. `Asistente.elegir` puntúa cada una según las palabras de la pregunta, las de las preguntas recientes y lo ya usado, y manda 10 al modelo local o 24 al de red.

**Memoria.** Hasta 200 notas. En cada pregunta se incluyen las 12 más relacionadas. Es recuperación de notas, no entrenamiento del modelo.

**Rutinas.** Se miran cada 30 segundos. El asistente las ejecuta con el riesgo limitado a `ESCRIBIR`, así que las herramientas delicadas ni siquiera aparecen en su lista. La fecha se anota antes de empezar, para que un fallo no las repita sin fin. Se guardan los últimos 100 informes.

## 7. Datos

### Dónde están

| Sistema | Carpeta |
| --- | --- |
| Android | `files/suite/`, privada de la app |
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

`.suite` = `SUITE1` + sal de 16 bytes + vector de 12 bytes + diario cifrado con AES-256-GCM. La clave se deriva de la contraseña con PBKDF2-HMAC-SHA256 y 210 000 vueltas. Al recuperar, el contenido se comprueba entero antes de tocar los datos actuales.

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

Solo en Android, con **LiteRT-LM 0.20.0**. Es el motor de facturas-ia, en una versión más nueva.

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

## 12. Partes propias de Android

| Archivo | Qué hace |
| --- | --- |
| `ContactosAndroid.kt` | Los contactos del sistema como una `Fuente` más. Al guardar toca solo lo que ha cambiado y solo en la cuenta principal, nunca lo de WhatsApp y similares. Los lee una vez y los conserva hasta que Android avisa de un cambio |
| `PlataformaAndroid.kt` | Secretos con Android Keystore, imágenes, registro de llamadas y edición de vídeo con Media3 |
| `ServicioAgentes.kt` | Servicio en primer plano (`specialUse`) que mantiene el servidor. Solo si se admite la red impide que se duerman la wifi y el procesador |
| `Avisos.kt` | Alarma para el siguiente aviso de la agenda; se reprograma al sonar, al cambiar los datos y al encender el móvil |
| `Navegador.kt` | GeckoView 162 con protección estricta. El motor se carga al abrir la primera página |
| `Tonos.kt` | Tonos, volúmenes y tono por contacto |
| `motor/` | LiteRT-LM, descarga y autoajuste |

**Permisos:** contactos, llamadas y registro se piden al entrar en su sección; las notificaciones, junto con los contactos o al encender el servidor. «Modificar ajustes» solo para cambiar tonos. `usesCleartextTraffic` está activo porque FreeLLMAPI y Ollama hablan HTTP en la red local.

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

Medido en un servidor de dos núcleos, con 10 000 artículos y 50 000 movimientos:

| Operación | Tiempo |
| --- | --- |
| Abrir la base de datos | 0,2 s |
| Buscar entre todos los artículos | 0,15 s |
| Calcular todas las existencias | 0,07 s |
| Guardar un movimiento | 4 ms |
| Listar 50 correos de una carpeta de 300 | 0,06 s, con el servidor en el mismo equipo |

Decisiones que más ayudan:

- Las listas de correo traen solo cabeceras, y la conexión se reutiliza.
- Los deslizadores del editor de imágenes trabajan sobre una copia de 900 píxeles; el tamaño real se calcula al guardar.
- El desenfoque tarda lo mismo con cualquier radio.
- El asistente manda al modelo solo las herramientas que vienen a cuento.
- En reposo los avatares solo se redibujan al parpadear, y no se animan si el sistema lo pide.
- GeckoView y el modelo de IA no se cargan hasta que se usan.

En la compilación: los módulos se compilan en paralelo, con caché de Gradle y de configuración; cada cambio cancela la compilación anterior de su rama; los cambios que solo tocan documentos no compilan nada; la prueba en el emulador se hace solo fuera de `main`.

## 17. Compilar

Hace falta JDK 17. Para Android, además, su SDK y la variable `ANDROID_HOME`; sin ella, Gradle omite `app`.

```bash
./gradlew :core:test                           # pruebas de la lógica
./gradlew :escritorio:run                      # abre la versión de escritorio
./gradlew :escritorio:packageDeb               # en Linux
./gradlew :escritorio:packageMsi               # en Windows
./gradlew :escritorio:createDistributable      # carpeta portátil
./gradlew :app:assembleRelease                 # APK para móviles
./gradlew :app:assembleRelease -Pabi=x86_64    # APK para el emulador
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

El código no se reduce con R8: JavaMail y LiteRT-LM buscan clases por su nombre, y casi todo el peso del APK son bibliotecas nativas.

### Clave de firma

Sin una clave propia, cada APK de GitHub sale con una firma de depuración distinta. Android no deja instalar uno encima de otro, y desinstalar borra los datos.

```bash
keytool -genkeypair -keystore suite.jks -alias suite -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 suite.jks
```

En *Settings → Secrets and variables → Actions* del repositorio, guarda el texto como `CLAVE_FIRMA_BASE64` y la contraseña como `CLAVE_FIRMA_PASSWORD`. Conserva el archivo: si se pierde, no se podrá actualizar la app instalada. No lo subas nunca al repositorio.

## 18. Pruebas

| Prueba | Qué cubre |
| --- | --- |
| `NucleoTest` | Permisos, confirmación, secciones sensibles, servidor y protocolo |
| `ArranqueTest` | Autoajuste del motor y autochequeo |
| `SuiteTest` | Datos, ventas, nóminas, fiscal, contactos, Office, web, imagen, asistente, secretaría y rendimiento |
| `ReferenciaTest` | Que `docs/HERRAMIENTAS.md` coincide con el código |
| `herramientas/probar_apk.py` | La app en un Android real o emulado: abre las secciones, crea un agente desde la pantalla y trabaja con él. Con `--raiz`, solo en emulador, edita además una foto y un vídeo; con `--modelo ARCHIVO`, carga el modelo de verdad, le habla y comprueba que consulta la agenda |

Si cambias una herramienta, regenera la referencia: `REGENERAR=1 ./gradlew :core:test`.

La prueba del APK corre en GitHub en un emulador de Android 14, en cualquier rama que no sea `main`. También sirve con un móvil por USB, pero usa uno de pruebas: crea y borra un contacto.

## 19. Publicar una versión

1. Cambia el número de `VERSION` y escribe `docs/NOVEDADES.md`.
2. Regenera los PDF de los manuales: `python herramientas/manuales.py`.
3. Súbelo a una rama y espera a que pase todo, incluido el emulador.
4. Llévalo a `main`. Al terminar la compilación, GitHub Actions crea la versión con los programas, el código fuente, los manuales y `SHA256SUMS.txt`.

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

**Otro sistema.** Implementa `Plataforma` (lógica) y `Vista` (pantallas).

## 21. Límites conocidos y decisiones

| Tema | Situación |
| --- | --- |
| Facturación oficial | Sin TicketBAI ni VERI\*FACTU. Las facturas llevan la leyenda «sin validez fiscal» |
| Correo | Cliente propio en lugar de una variante de Thunderbird para Android, que no funciona en Windows ni Linux. A cambio no tiene OAuth, cifrado PGP, vista HTML ni avisos de correo nuevo |
| Teléfono | No es la app de teléfono predeterminada: las llamadas se atienden en la del sistema. Una pantalla de llamada propia con un fallo podría impedir contestar o llamar a emergencias |
| Office | Edición de textos y celdas. No es un procesador completo |
| Navegador en el escritorio | Solo modo lectura; las páginas completas se abren en el navegador del sistema |
| IA local | Solo en Android. En el ordenador, por Ollama u otro servidor |
| FreeLLMAPI | No va incluido: se conecta al que ya tengas en marcha |
| Sincronización | No hay. Los datos se pasan con una copia |
| Comunicación con agentes | HTTP sin TLS |
