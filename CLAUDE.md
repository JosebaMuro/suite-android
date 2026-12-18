# Suite para Android

- Código, textos y documentación en español. Interfaz en Jetpack Compose.
- `core/` es Kotlin sin Android: ahí va la lógica que se pueda probar sin móvil. Cada cambio lleva su prueba.
- Todo lo que pueda hacer un agente es una `Herramienta` registrada en `Nucleo`. No abras otros servidores.
- Llamar, enviar, emitir, presentar y borrar usan `Riesgo.CONFIRMAR`, sin excepciones.
- Una sección con datos personales o fiscales va con `sensible = true`.
- No subas claves de firma, certificados ni datos reales.
- Antes de subir: `./gradlew :core:test`. El plan está en `docs/FASES.md`.
