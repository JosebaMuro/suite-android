# Suite para Android

Contactos, teléfono, correo, documentos, gestión de empresa, navegador y multimedia en el móvil, con un
servidor MCP común para que tu agente de IA pueda usarlo todo.

![Los avatares de las once secciones](docs/avatares.png)

## Estado

Repositorio preparado, antes de la fase 1. Hoy hay:

- `core/`: herramientas, permisos por agente, confirmación, registro de actividad, servidor MCP y API REST.
- `app/`: autochequeo de arranque, modelo de IA local y la pantalla de inicio. **Todavía no deja conectar agentes ni tiene secciones funcionando.**
- `avatares/`: una imagen de partida por sección, en el formato de [9000-tokens](https://github.com/JosebaMuro/9000-tokens).

El plan está en [docs/FASES.md](docs/FASES.md).

## Compilar

Cada cambio en `main` compila el APK en GitHub Actions. Está en la ejecución, en **Artifacts → suite-apk**.
Al subir una etiqueta `v…` se publica en *Releases*.

En tu equipo, con JDK 17 y el SDK de Android (`ANDROID_HOME`):

```bash
./gradlew :core:test             # pruebas del núcleo; no necesita el SDK
./gradlew :app:assembleRelease   # app/build/outputs/apk/release/app-release.apk
```

Requiere Android 12 o posterior y un móvil de 64 bits.

## Clave de firma

Sin clave propia, cada APK de GitHub sale con una firma distinta y Android obliga a desinstalar el anterior, lo que
borra los datos de la app. Créala **antes de guardar datos reales**:

```bash
keytool -genkeypair -keystore suite.jks -alias suite -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 suite.jks
```

En *Settings → Secrets and variables → Actions*, guarda el texto como `CLAVE_FIRMA_BASE64` y la contraseña como
`CLAVE_FIRMA_PASSWORD`. Conserva una copia del archivo: si se pierde, no podrás actualizar la app. No la subas al
repositorio.

## Documentación

- [Arquitectura](docs/ARQUITECTURA.md)
- [Motor local y autochequeo](docs/MOTOR.md)
- [Conectar un agente](docs/AGENTES.md)
- [Fases y decisiones pendientes](docs/FASES.md)

Licencia [MIT](LICENSE).
