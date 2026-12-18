# Conectar un agente

> El servidor ya funciona y está probado, pero la app lo activará en la fase 1. Hasta entonces esta guía describe cómo será.

## Por MCP

Dirección: `http://IP-DEL-MOVIL:8765/mcp`. En el propio móvil, `http://127.0.0.1:8765/mcp`.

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

El formato exacto cambia según el programa. Versiones del protocolo: 2025-03-26, 2025-06-18 y 2025-11-25. Los clientes
que prueban primero la de 2026 deben bajar a una de estas; el SDK oficial de Python 2.3 lo hace solo.

Para comprobarlo desde Windows, Linux o Termux:

```bash
pip install "mcp>=2"
python herramientas/probar_mcp.py http://192.168.1.50:8765/mcp suite_…
```

## Por REST

```bash
curl -H "Authorization: Bearer suite_…" http://192.168.1.50:8765/api/herramientas
curl -H "Authorization: Bearer suite_…" -d '{"nombre":"Tornillo M8"}' \
     http://192.168.1.50:8765/api/herramientas/inventario_anadir
```

| Código | Significado |
| --- | --- |
| 401 | Falta la clave o no es válida |
| 403 | La petición viene de una web o de fuera de la red privada |
| 422 | No hay permiso, faltan datos o la persona no confirmó; el motivo va en `error` |
