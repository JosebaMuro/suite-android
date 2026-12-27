# Qué lenguaje conviene en cada plataforma

La Suite reúne 27 repositorios escritos en ocho lenguajes. Este documento explica en qué está hecha cada parte, qué se ha valorado para Android, Windows y Linux, y por qué los proyectos se unen bajo un panel en lugar de reescribirse.

## Resumen

| Plataforma | Lenguaje elegido para la Suite | Por qué |
| --- | --- | --- |
| Android | **Kotlin** con Compose | Es el lenguaje del sistema: llega a todo (instalar aplicaciones, servicios, permisos, NPU con LiteRT-LM) y R8 deja cada aplicación en 2 o 3 MB |
| Windows | **Kotlin** sobre la JVM con Compose Desktop | El mismo código que en Android, pantallas incluidas. El instalador trae su propio Java recortado y ocupa unos 60 MB |
| Linux | **Kotlin** sobre la JVM con Compose Desktop | Lo mismo que en Windows: un `.deb` y un `tar.gz` portable salen de la misma compilación |

La lógica (`core/`) es Kotlin sin nada de Android, así que se prueba en cualquier ordenador y es idéntica en los tres sistemas. Las pantallas (`ui/src`) también son las mismas. Solo cambia la capa fina que habla con cada sistema: `comun/` y `app/` en Android, `escritorio/` en Windows y Linux.

## Lo que se ha comparado

| Opción | A favor | En contra | Dónde encaja |
| --- | --- | --- | --- |
| **Kotlin + Compose** | Un solo código para los tres sistemas; nativo en Android; tipos estrictos; R8 | En el escritorio lleva una JVM: unos 60 MB y uno o dos segundos de arranque | El panel, la oficina y todo lo que deba ser igual en los tres |
| **Python** | El ecosistema de IA: llama.cpp, ONNX, OpenVINO, LangGraph | Instaladores de 1,4 a 2 GB con los motores dentro; en Android pesa unos 240 MB frente a los 70 de la misma aplicación en Kotlin; arranque lento | Motores de inferencia y agentes: Agente IA, CodeForge, Científico |
| **Go** | Un ejecutable sin dependencias para cada sistema y arquitectura; compila en segundos | No tiene interfaz gráfica propia; en Android necesita un envoltorio | Servidores y herramientas de consola: Infinito, Diálogo |
| **Dart con Flutter** | Una interfaz gráfica rica para móvil y escritorio, también iPhone | Hablar con otras aplicaciones y trabajar en segundo plano en Android exige código Kotlin aparte | Aplicaciones muy visuales: Efesto, Amo del Calabozo |
| **C y C++** | El más rápido y el más pequeño; obligatorio en microcontroladores | Una interfaz por sistema y mucho más trabajo por función. La edición en C++ de Agente IA se dejó por eso | Firmware (Flipper Zero, M5Stick, NexusLED) y motores nativos |
| **TypeScript con Tauri (Rust)** | Instaladores pequeños; interfaz web | La lógica queda repartida entre tres lenguajes | LangGraph Chat, que ya nace de una interfaz web |
| **JavaScript con Electron o Capacitor** | Rápido de hacer | Pesado en el escritorio y limitado en Android | Prototipos: Johnny 5, Visita 3D |

## Por qué no se reescribe todo en un lenguaje

- **Cada proyecto ya está en el lenguaje que mejor le va.** Los motores de IA viven en Python y C++; pasarlos a Kotlin sería volver a escribir lo que ya hacen llama.cpp u ONNX Runtime.
- **Juntos ocupan más de 6 GB por sistema.** Un único ejecutable con todo dentro no cabría en un archivo de GitHub (2 GB) ni se instalaría bien como APK.
- **Reescribir son meses y no cambia nada para quien lo usa.** Unirlos bajo un panel se hace una vez y sirve para los proyectos que vengan.

Por eso la unión se hace por fuera: la Suite es el **instalador y el panel**, y cada proyecto sigue siendo su propio programa.

## Cómo se unen

- **Un panel.** La sección **Proyectos** enseña todos los programas, con su estado: descargado, instalado o en marcha. Desde ahí se traen, se abren y se cierran. El asistente y los agentes externos hacen lo mismo con las herramientas `proyectos_…`.
- **Un instalador por sistema.** Se instala la Suite y ella trae lo demás.
- **Datos en volúmenes de 2 GB.** Junto al instalador van los archivos `Suite-datos-<sistema>-N.dat`: los programas de los demás proyectos, puestos uno tras otro y partidos en trozos de 2 GB. Con ellos todo se instala sin conexión. Sin ellos, cada proyecto se descarga de GitHub cuando se pide.
- **Cada archivo se comprueba** con su huella SHA-256 antes de abrirlo, venga de los volúmenes o de internet.

## En qué está cada proyecto

| Proyecto | Lenguaje | Android | Windows | Linux |
| --- | --- | --- | --- | --- |
| Suite (este repositorio) | Kotlin | sí | sí | sí |
| Agente IA (Nexus-AI) | Python | sí | sí | sí |
| Infinito (9000 tokens) | Go | sí | sí | sí |
| FreeLLMAPI | Kotlin y Node | sí | sí | sí |
| Diálogo | Go | sí | sí | sí |
| CodeForge (Programador) | Python | sí | sí | sí |
| LangGraph Chat | TypeScript, Rust y Python | sí | sí | sí |
| Cerebro local | Python y Kotlin | sí | sí | sí |
| Studio IA Local (Prueba) | Python y Kotlin | sí | sí | no |
| Agente Bolsa | Kotlin | sí | sí | sí |
| Efesto (Herrero) | Dart con Flutter | sí | sí | sí |
| Artista | Kotlin y C++ | sí | sí | sí |
| Web Book Archiver | Python y Kotlin | sí | sí | sí |
| Amo del Calabozo (Rol-master) | Dart con Flutter | sí | sí | sí |
| Juegos Reunidos | Kotlin y Python | sí | no | sí |
| Flipper Zero | C y Kotlin | mando | no | no |
| Científico, Johnny 5, Visita 3D, ISO de la suite | Python, JavaScript, Bash | solo código | solo código | solo código |

| Facturas IA (privado) | Kotlin y Python | sí | no | no |
| MEKARI Oficina IA (privado) | Python | sí | sí | sí |
| M5StickC Plus2 (privado) | Kotlin y C++ | grabador | grabador | grabador |
| Cerebro local (desarrollo), Agente IA edición C++, NexusLED, IA Studio (privados) | Python, C++ | solo código | solo código | solo código |

Los proyectos privados figuran en el catálogo, pero solo los puede traer quien ponga en **Proyectos → Ajustes** una clave de GitHub que pueda leerlos, y no viajan en los volúmenes `.dat`, que son públicos.
