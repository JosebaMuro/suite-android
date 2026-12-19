"""Recorre la app en un emulador o un móvil conectado: permisos, pantallas, agentes por MCP, contactos y navegador.

    python herramientas/probar_apk.py app-release.apk
"""
import json, os, re, subprocess, sys, time, urllib.request
import xml.etree.ElementTree as ET

P = 'app.suite'
SAL = 'capturas-movil'
os.makedirs(SAL, exist_ok=True)
fallos = []


def adb(*a, **k): return subprocess.run(['adb', *a], capture_output=True, timeout=k.get('t', 120)).stdout
def sh(*a): return adb('shell', *a).decode(errors='replace')


def arbol():
    for _ in range(6):
        sh('uiautomator', 'dump', '/sdcard/v.xml')
        t = adb('exec-out', 'cat', '/sdcard/v.xml').decode(errors='replace')
        if '<hierarchy' in t:
            try: ns = list(ET.fromstring(t[t.index('<?xml'):]).iter('node'))
            except ET.ParseError: ns = None
            ajeno = [n for n in ns or [] if n.get('text') == 'Wait']
            if ajeno: sh('input', 'tap', *map(str, centro(ajeno[0]))); time.sleep(3); continue
            if ns is not None: return ns
        time.sleep(1)
    return []


def textos(): return [n.get('text') for n in arbol() if n.get('text')]


def centro(n):
    a = list(map(int, re.findall(r'\d+', n.get('bounds'))))
    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2


def tocar(t, exacto=True, veces=6, obligatorio=True, i=0):
    for k in range(veces):
        ns = [n for n in arbol() if n.get('text') and (n.get('text') == t if exacto else t in n.get('text'))]
        if len(ns) > i:
            sh('input', 'tap', *map(str, centro(ns[i]))); time.sleep(1.2); return True
        if k % 3 == 2: sh('input', 'swipe', '540', '1700', '540', '900', '300')
        time.sleep(1)
    if obligatorio: fallos.append(f'no aparece «{t}»: {textos()[:40]}')
    return False


def esperar(t, s=40):
    f = time.time() + s
    while time.time() < f:
        if any(t in x for x in textos()): return True
        time.sleep(1)
    fallos.append(f'no llega «{t}»: {textos()[:40]}'); return False


def foto(n):
    open(f'{SAL}/{n}.png', 'wb').write(adb('exec-out', 'screencap', '-p'))
    subprocess.run(['convert', f'{SAL}/{n}.png', '-resize', '38%', '-quality', '70', f'{SAL}/{n}.jpg']); os.remove(f'{SAL}/{n}.png')


def atras(): sh('input', 'keyevent', '4'); time.sleep(1)


def reiniciar():
    sh('am', 'force-stop', P); time.sleep(1); sh('am', 'start', '-W', '-n', f'{P}/.MainActivity'); time.sleep(4)
    if any('Continuar' == x for x in textos()): tocar('Continuar')


def seccion(n): reiniciar(); tocar(n, i=0)


CLAVE = ''
def usar(h, **a):
    r = urllib.request.Request('http://127.0.0.1:8765/api/herramientas/' + h, json.dumps(a).encode(), {'Authorization': 'Bearer ' + CLAVE, 'Content-Type': 'application/json'})
    try: return json.load(urllib.request.urlopen(r, timeout=150))['resultado']
    except urllib.error.HTTPError as e: return {'error': json.load(e).get('error')}


def ver(n, ok, d=''):
    print(time.strftime('%H:%M:%S '), ('BIEN  ' if ok else 'MAL   ') + n + (f'  {d}' if d or not ok else ''), flush=True)
    if not ok: fallos.append(f'{n}: {d}')


RAIZ = '--raiz' in sys.argv  # solo en un emulador: permite poner archivos dentro de la app


def multimedia():
    """Un vídeo y una foto hechos en el propio emulador, editados por el agente."""
    d = f'/data/data/{P}/files/suite/multimedia'
    sh('input', 'keyevent', '3'); sh('screenrecord --time-limit 6 --bit-rate 2000000 /data/local/tmp/v.mp4 & for i in 1 2 3 4; do input swipe 500 1800 500 400 300; input swipe 500 400 500 1800 300; done; wait'); sh('screencap', '-p', '/data/local/tmp/f.png')
    sh(f'cp /data/local/tmp/v.mp4 /data/local/tmp/f.png {d}/ && chown $(stat -c %U:%G {d}) {d}/* && restorecon -R {d}'); sh('am', 'start', '-n', f'{P}/.MainActivity')
    ver('ve los archivos', len(usar('multimedia_lista')) == 2)
    ver('retoca una foto', 'hecho' in usar('multimedia_imagen', nombre='f.png', girar=1, ancho=300, filtro='sepia', brillo=10))
    for a, x in (('recortar', {'desde': '1', 'hasta': '2.5'}), ('quitar_audio', {}), ('unir', {})):
        t = time.time(); r = usar('multimedia_video', nombre='v.mp4|v.mp4' if a == 'unir' else 'v.mp4', accion=a, **x); ver('vídeo: ' + a, 'hecho' in r, f'{r} {time.time() - t:.1f} s')
    print(sh('ls', '-la', d))


def modelo(f):
    """Pone el modelo de verdad en su sitio, como si lo hubiera descargado la app, y le pregunta."""
    n = os.path.basename(f); d = f'/sdcard/Android/data/{P}/files/modelos'
    sh('am', 'force-stop', P); sh('mkdir', '-p', d); print(adb('push', f, f'{d}/{n}', t=900).decode()[-200:])
    u = sh('stat', '-c', '%U:%G', f'/data/data/{P}/files').strip(); x = f'/data/data/{P}/shared_prefs'
    open('m.xml', 'w').write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"archivo\">{n}</string><long name=\"bytes\" value=\"{os.path.getsize(f)}\" /></map>")
    adb('push', 'm.xml', '/data/local/tmp/m.xml'); sh(f'mkdir -p {x} && cp /data/local/tmp/m.xml {x}/motor.xml && chown -R {u} {x} && restorecon -R {x} && chown -R {u} {d}; chmod -R 777 {d}')
    def preguntar(t, s=420):
        tocar('Escribe aquí'); sh('input', 'text', t.replace(' ', '%s')); sh('input', 'keyevent', '111'); tocar('Enviar'); i = time.time(); time.sleep(4)
        while time.time() - i < s and any(x.endswith('…') for x in textos()): time.sleep(3)
        r = textos(); print(f'{time.time() - i:.0f} s', r[-8:], flush=True); return ' '.join(r[6:]).lower()
    reiniciar(); tocar('Autochequeo', exacto=False); time.sleep(1); foto('chequeo'); ver('reconoce el modelo', any('Gemma 4 E2B' in x for x in textos()), str(textos()[-16:])); atras()
    reiniciar(); tocar('Asistente', obligatorio=False, veces=1); sh('input', 'tap', '130', '280'); time.sleep(2)
    r = preguntar('Di solo la palabra verde'); foto('ia-1'); ver('el modelo contesta', 'verde' in r.replace('di solo la palabra verde', ''), r[:300])
    r = preguntar('Que citas tengo hoy'); foto('ia-2'); ver('consulta la agenda con una herramienta', 'dentista' in r, r[:400])
    print(sh('dumpsys', 'meminfo', P)[:1800])


def main(apk):
    if RAIZ: adb('root'); time.sleep(3); adb('wait-for-device')
    # Los avisos de otras apps («Pixel Launcher no responde») taparían la prueba
    sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); sh('input', 'keyevent', '3'); time.sleep(20)
    print('--- instalar', flush=True); print(adb('install', '-r', '-g', apk, t=600).decode())
    sh('settings', 'put', 'secure', 'long_press_timeout', '1500')
    print(sh('am', 'start', '-W', '-n', f'{P}/.MainActivity')); time.sleep(6)
    foto('01-arranque'); esperar('Pide algo a tu asistente'); foto('02-inicio')
    print('arranque en frío:', re.findall(r'TotalTime: (\d+)', sh('am', 'force-stop', P) + sh('am', 'start', '-W', '-n', f'{P}/.MainActivity')), 'ms')
    for s in ['Contactos', 'Teléfono', 'Proveedores', 'Inventario', 'Facturación', 'Correo', 'Documentos', 'Fiscal', 'Nóminas', 'Navegador', 'Multimedia']:
        seccion(s); foto('sec-' + re.sub('[^a-z]', '', s.lower())); ver('abre ' + s, P in sh('dumpsys', 'activity', 'activities').split('ResumedActivity')[-1][:200] and s in textos(), str(textos()[:8]))
    seccion('Teléfono'); tocar('Tonos y ajustes'); time.sleep(1); foto('tonos')

    # Un agente de verdad, creado desde la pantalla
    global CLAVE
    reiniciar(); tocar('Ajustes'); foto('ajustes'); tocar('Agentes externos'); tocar('Servidor'); time.sleep(4); foto('agentes'); esperar('127.0.0.1')
    tocar('Añadir agente'); tocar('Nombre'); sh('input', 'text', 'Atlas'); sh('input', 'keyevent', '111'); time.sleep(1); tocar('Su modelo funciona en mis equipos')
    for _ in range(14):
        ns = [n for n in arbol() if n.get('text') == 'Y lo delicado']
        for n in ns: sh('input', 'tap', *map(str, centro(n)))
        if any(n.get('text') == 'Crear' for n in arbol()): break
        sh('input', 'swipe', '540', '1700', '540', '1150', '400'); time.sleep(.6)
    foto('agente'); tocar('Crear'); time.sleep(2); foto('clave')
    CLAVE = next((x for x in textos() if re.fullmatch(r'suite_[0-9a-f]{48}', x)), ''); ver('crea un agente', bool(CLAVE), str(textos()[:10])); tocar('Copiar configuración')
    adb('forward', 'tcp:8765', 'tcp:8765')
    if CLAVE:
        c = usar('contactos_guardar', nombre='Ane', apellidos='Etxebarria', telefonos=['móvil: 600111222'], correos=['ane@a.es'], empresa='Mía', cumple='1980-12-19', nota='una nota', favorito=True); ver('crea contacto', 'id' in c, str(c))
        i = c.get('id', ''); f = usar('contactos_ver', id=i); ver('lo lee entero', f.get('apellidos') == 'Etxebarria' and f.get('empresa') == 'Mía' and f.get('cumple') == '1980-12-19' and f.get('favorito') is True and f.get('nota') == 'una nota', json.dumps(f, ensure_ascii=False))
        usar('contactos_guardar', id=i, telefonos=['trabajo: 600 111 222', 'casa: 944000111'], empresa='Otra', nota=''); f = usar('contactos_ver', id=i)
        ver('lo cambia', len(f.get('telefonos', [])) == 2 and f.get('empresa') == 'Otra' and 'nota' not in f and f.get('correos') == ['ane@a.es'] and f.get('nombre') == 'Ane', json.dumps(f, ensure_ascii=False))
        ver('Android lo tiene', 'Etxebarria' in sh('content', 'query', '--uri', 'content://com.android.contacts/contacts', '--projection', 'display_name'))
        ver('busca por número', usar('contactos_buscar', texto='944000111').get('total') == 1)
        ver('crea un documento', 'hecho' in usar('documentos_crear', nombre='Prueba.docx', texto='# Hola\nMundo')); ver('lo lee', len(usar('documentos_leer', nombre='Prueba.docx').get('parrafos', [])) == 2)
        ver('lo edita', 'hecho' in usar('documentos_editar', nombre='Prueba.docx', donde='1', texto='Cambiado')); ver('lo pasa a PDF', 'hecho' in usar('documentos_pdf', nombre='Prueba.docx'))
        usar('documentos_crear', nombre='Hoja.xlsx', texto='a;1,5\nb;2\nt;=SUMA(B1:B2)'); h = usar('documentos_leer', nombre='Hoja.xlsx'); ver('calcula una hoja', h.get('hojas', [{}])[0].get('celdas', {}).get('B3') == '3.5', str(h))
        usar('contactos_citas_guardar', asunto='Dentista', fecha=sh('date', '+%Y-%m-%d').strip(), hora='23:30'); ver('resumen del día', (usar('contactos_resumen_dia').get('citas') or [{}])[0].get('asunto') == 'Dentista')
        ver('programa el aviso', P in sh('dumpsys', 'alarm')); ver('registro de llamadas', isinstance(usar('telefono_registro'), list))
        w = usar('navegador_leer', url='https://example.com'); ver('lee una web', 'Example Domain' in str(w), str(w)[:200])
        import threading
        r = {}; h = threading.Thread(target=lambda: r.update(usar('contactos_borrar', id=i))); h.start(); time.sleep(3); foto('confirmar'); tocar('Aceptar'); h.join(); ver('borra solo al aceptar', 'hecho' in r, str(r)); ver('ya no está', 'error' in usar('contactos_ver', id=i))
        h = threading.Thread(target=lambda: r.update(usar('documentos_borrar', nombre='Hoja.xlsx'))); r.clear(); h.start(); time.sleep(3); tocar('Rechazar'); h.join(); ver('si se rechaza no borra', 'error' in r and 'Hoja' in str(usar('documentos_lista')), str(r))
        if RAIZ: multimedia()
    seccion('Documentos'); foto('documentos'); tocar('Prueba.docx'); time.sleep(2); foto('word'); seccion('Documentos'); tocar('Hoja.xlsx'); time.sleep(2); foto('excel')
    seccion('Navegador'); tocar('Dirección o búsqueda'); sh('input', 'text', 'example.com'); tocar('Ir'); time.sleep(12); foto('navegador'); ver('GeckoView enseña la página', any('example.com' in x for x in textos()), str(textos()[:10]))
    reiniciar(); tocar('Pide algo a tu asistente'); sh('input', 'text', 'hola'); tocar('Enviar'); time.sleep(5); foto('asistente'); ver('sin modelo, lo explica', any('descarga un modelo' in x for x in textos()), str(textos()[:12]))
    reiniciar(); tocar('Ajustes'); tocar('Asistente'); time.sleep(1); foto('modelo')
    if '--modelo' in sys.argv: modelo(sys.argv[sys.argv.index('--modelo') + 1])
    log = adb('logcat', '-d').decode(errors='replace')
    print('\n'.join([l[:400] for l in log.splitlines() if re.search(r'litert|tflite|LiteRt|Transformer|MuxerWrapper|ExoPlayerImpl.*rror', l)][-60:]))
    caidas = [l for l in log.splitlines() if 'FATAL EXCEPTION' in l or 'Fatal signal' in l and P in l]
    ver('sin cierres inesperados', not caidas, '\n'.join(caidas[:5]))
    if caidas: i = log.index('FATAL EXCEPTION') if 'FATAL EXCEPTION' in log else 0; print(log[i - 300:i + 5000])
    print(sh('dumpsys', 'meminfo', P)[:1500])
    subprocess.run([sys.executable, 'herramientas/volcar.py', SAL])
    print('\nFALLOS:' if fallos else '\nTODO BIEN', *fallos, sep='\n')
    sys.exit(1 if fallos else 0)


main(sys.argv[1])
