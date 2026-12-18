"""Comprueba la conexión de un agente con la suite (Windows, Linux o Termux).

    pip install "mcp>=2"
    python probar_mcp.py http://IP-DEL-MOVIL:8765/mcp CLAVE [herramienta '{"dato": "valor"}']
"""
import asyncio
import json
import sys

import httpx2
from mcp.client import Client
from mcp.client.streamable_http import streamable_http_client


async def main(url, clave, nombre=None, args="{}"):
    async with httpx2.AsyncClient(headers={"Authorization": f"Bearer {clave}"}, timeout=120, trust_env=False) as http:
        async with Client(streamable_http_client(url, http_client=http)) as c:
            for h in (await c.list_tools()).tools:
                print(f"{h.name:28} {h.description}")
            if nombre:
                r = await c.call_tool(nombre, json.loads(args))
                print("\nERROR:" if r.is_error else "\nRESULTADO:", r.content[0].text)


if len(sys.argv) < 3:
    sys.exit(__doc__)
asyncio.run(main(*sys.argv[1:5]))
