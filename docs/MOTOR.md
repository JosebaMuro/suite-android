# Motor local y autochequeo

## Motor

La IA funciona dentro del móvil con LiteRT-LM, el mismo motor y la misma versión que facturas-ia.

| Modelo | Descarga | Memoria mínima |
| --- | --- | --- |
| Gemma 4 E2B | 2,6 GB | 5 GB |
| Gemma 4 E4B | 3,7 GB | 10 GB |

Ambos son Apache 2.0 y se descargan sin cuenta. La memoria mínima es una estimación prudente, no una medida. También se
puede importar cualquier otro `.litertlm`.

- **Descarga:** la lleva el sistema, solo por Wi-Fi, y sigue con la app cerrada. Al terminar se comprueba la huella SHA-256.
- **Acelerador:** GPU y, si falla, CPU. La NPU se prueba primero solo con modelos compilados para ese chip, que lo
  llevan en el nombre (`…_Google_Tensor_G5.litertlm`).
- **Medir la velocidad:** prueba cada acelerador y se queda con el más rápido.

Desde el código: `app.motor.responder(instrucciones, texto)`, fuera del hilo principal.

## Autochequeo

Se pasa cada vez que arranca la app. Si no hay fallos, sigue sola; los avisos quedan a mano en el inicio.

| Comprobación | Qué mira |
| --- | --- |
| Archivos de la app | Que estén las once secciones |
| Almacenamiento | Que se pueda escribir y quede sitio |
| Servidor para agentes | Lo levanta un momento: con clave entra y sin ella no |
| Móvil | Chip, memoria, GPU, temperatura y batería |
| Arranque anterior | Aplica el autoajuste; si su archivo está dañado, lo rehace |
| Modelo local | Que esté entero |

Cada comprobación tiene un plazo, para que ninguna bloquee el arranque. Si algo se puede reparar, se intenta una vez.
El agente puede leer el resultado con la herramienta `suite_estado`.

## Autoajuste

Sigue la idea del autoajuste de Oficina. Antes de cada operación delicada se apunta en disco qué se está haciendo. Si la
app muere en medio, al volver a abrirla se combina esa nota con el motivo que da Android:

| Qué pasó | Qué hace |
| --- | --- |
| Faltó memoria | Reduce el contexto a la mitad, hasta 2048 |
| La GPU o la NPU se cayó al cargar | No vuelve a usarla con ese modelo |
| La persona cerró la app | Nada |
| Sesión estable después de reducir | Recupera el contexto |
| Menos de 4 tokens/s | Propone un modelo más pequeño |
| App o Android actualizados | Olvida los fallos y vuelve a medir |
