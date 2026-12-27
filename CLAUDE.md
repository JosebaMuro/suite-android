# Suite para Android

- Código, textos y documentación en español. Interfaz en Compose, en `ui/src`, compartida por Android y el escritorio: no uses ahí nada propio de un sistema; pídelo a `Vista`.
- En Android cada sección es una aplicación (variante de `app/`); en el escritorio van todas juntas. Una sección solo guarda sus tablas: lo de las demás se lee por `almacen` y se cambia pidiéndoselo a su aplicación. Lo que tiene que ocurrir sí o sí en otra va con `entregar`.
- Todo tiene que funcionar si falta cualquier otra aplicación, diciendo cuál.
- `core/` es Kotlin sin Android: ahí va la lógica que se pueda probar sin móvil. Cada cambio lleva su prueba.
- Todo lo que pueda hacer un agente es una `Herramienta` registrada en `Nucleo`. No abras otros servidores. El FreeLLMAPI incluido en Agente es un servidor de modelos, solo en `127.0.0.1` y con clave: no da acceso a herramientas ni a datos.
- Lo que sale a internet no ve las secciones sensibles. La única excepción es el FreeLLMAPI incluido cuando la persona lo permite en Ajustes (`incluidoVeSensible`): viene apagado y solo se enciende tras el aviso.
- Si una aplicación no llega a recibir una orden, lanza `SinContestar`: solo eso se repite tras despertarla.
- Llamar, enviar, emitir, presentar y borrar usan `Riesgo.CONFIRMAR`, sin excepciones.
- Una sección con datos personales o fiscales va con `sensible = true`.
- No subas claves de firma, certificados ni datos reales.
- La sección Proyectos es el panel de los demás repositorios: no copies aquí su código. Un proyecto público nuevo es una línea en `Catalogo` (`core/.../Proyectos.kt`); los privados llevan `privado = true` (Joseba pidió que figurasen): se nombran, pero nunca se empaquetan ni se copia nada suyo aquí, porque este repositorio es público.
- Si cambia una herramienta, regenera `docs/HERRAMIENTAS.md` con `REGENERAR=1 ./gradlew :core:test`.
- Antes de subir: `./gradlew :core:test`. Prueba en una rama: ahí corre también el emulador. Al llevar a `main` un `VERSION` nuevo, se publica solo.
