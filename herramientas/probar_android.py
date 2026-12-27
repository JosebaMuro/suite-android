"""Prueba las trece aplicaciones en un emulador: cada una por su lado, y todas juntas con un agente de verdad.

    python herramientas/probar_android.py app/build/outputs/apk [--correo] [--modelo gemma-4-E2B-it.litertlm]

Hace falta un emulador con permiso de administrador. Con --correo, antes hay que lanzar correo_prueba.sh
y compilar con -Pprueba. No la pases en tu móvil: crea y borra contactos.
"""
import email, email.policy, glob, json, os, re, subprocess, sys, threading, time, urllib.request
import xml.etree.ElementTree as ET

APPS = {'asistente': 'Agente', 'contactos': 'Contactos', 'telefono': 'Teléfono', 'proveedores': 'Proveedores', 'inventario': 'Inventario', 'facturacion': 'Facturación', 'correo': 'Correo', 'documentos': 'Documentos', 'fiscal': 'Fiscal', 'nominas': 'Nóminas', 'navegador': 'Navegador', 'multimedia': 'Multimedia', 'proyectos': 'Proyectos'}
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


def abrir(a, limpia=False):
    sh('cmd', 'statusbar', 'collapse')  # un gesto de la prueba puede dejar bajadas las notificaciones
    if limpia: sh('am', 'force-stop', 'app.suite.' + a); time.sleep(.5)
    r = sh('am', 'start', '-W', '-n', f'app.suite.{a}/app.suite.MainActivity'); time.sleep(3)
    if a == 'asistente':
        for _ in range(25):
            t = textos()
            if 'Continuar' in t: tocar('Continuar'); break
            if 'Pide algo a tu asistente' in t or 'Autochequeo' not in t: break
            time.sleep(1)
    return (re.findall(r'TotalTime: (\d+)', r) or ['?'])[0]


def delante(): return re.findall(r'app\.suite\.(\w+)/', sh('dumpsys', 'activity', 'activities').split('ResumedActivity')[-1][:200])
def escribe(t): sh('input', 'text', t.replace(' ', '%s')); sh('input', 'keyevent', '111'); time.sleep(.6)
def rellena(campo, t):
    """Cambia el contenido de un campo por su etiqueta."""
    tocar(campo); sh('input', 'keyevent', '123'); sh('input', 'keyevent', *['67'] * 45); escribe(t)


CLAVE = ''
def usar(h, **a):
    r = urllib.request.Request('http://127.0.0.1:8765/api/herramientas/' + h, json.dumps(a).encode(), {'Authorization': 'Bearer ' + CLAVE, 'Content-Type': 'application/json'})
    try: return json.load(urllib.request.urlopen(r, timeout=200))['resultado']
    except urllib.error.HTTPError as e: return {'error': json.load(e).get('error')}


def confirmando(boton, h, captura='', **a):
    """Pide algo delicado y toca Aceptar o Rechazar. Devuelve el resultado y lo que se leía en la pantalla."""
    r = {}; x = threading.Thread(target=lambda: r.update(usar(h, **a))); x.start()
    t = []
    for _ in range(20):
        t = textos()
        if boton in t or not x.is_alive(): break
        time.sleep(.5)
    if captura: foto(captura)
    if x.is_alive(): tocar(boton)
    x.join(); return r, ' '.join(t)


def ver(n, ok, d=''):
    print(time.strftime('%H:%M:%S '), ('BIEN  ' if ok else 'MAL   ') + n + (f'  {d}' if d or not ok else ''), flush=True)
    if not ok: fallos.append(f'{n}: {d}')


def caidas(tope=4):
    """Los cierres inesperados que hay en el registro de Android."""
    # Solo los de las aplicaciones: «uiautomator», con el que esta prueba lee la pantalla, a veces se cierra él solo.
    log = adb('logcat', '-d').decode(errors='replace'); ms = [m for m in re.finditer('FATAL EXCEPTION|Fatal signal', log) if m.group() == 'Fatal signal' or 'Process: app.suite' in log[m.start():m.start() + 400]]
    for m in ms[:tope]: print(log[max(0, m.start() - 200):m.start() + 3000], '\n-----', flush=True)
    return len(ms)


def cada_una():
    for a, n in APPS.items():
        ms = abrir(a, True); foto('app-' + a)
        t = textos(); ok = a in delante() and (n in t or a == 'asistente' and 'Pide algo a tu asistente' in t)
        ver(f'{n} abre sola', ok, f'{ms} ms  {t[:6] if not ok else ""}')
        pss = re.findall(r'TOTAL PSS:\s+(\d+)', sh('dumpsys', 'meminfo', 'app.suite.' + a)); print('          memoria', int(pss[0]) // 1024 if pss else '?', 'MB')


def agente():
    global CLAVE
    abrir('asistente', True); tocar('Ajustes'); foto('ajustes'); tocar('Agentes externos'); tocar('Servidor'); time.sleep(4); foto('agentes'); esperar('127.0.0.1')
    tocar('Añadir agente'); tocar('Nombre'); escribe('Atlas'); tocar('Su modelo funciona en mis equipos')
    for _ in range(16):
        for n in [n for n in arbol() if n.get('text') == 'Y lo delicado']: sh('input', 'tap', *map(str, centro(n)))
        if any(n.get('text') == 'Crear' for n in arbol()): break
        sh('input', 'swipe', '540', '1700', '540', '1150', '400'); time.sleep(.6)
    foto('agente'); tocar('Crear'); time.sleep(2); foto('clave')
    CLAVE = next((x for x in textos() if re.fullmatch(r'suite_[0-9a-f]{48}', x)), ''); ver('crea un agente', bool(CLAVE), str(textos()[:10])); tocar('Copiar configuración')
    adb('forward', 'tcp:8765', 'tcp:8765')
    s = usar('suite_secciones'); ver('ve las doce aplicaciones', sum(x['disponible'] for x in s if x['id'] != 'asistente') == 12, str([x['id'] for x in s if not x['disponible']]))


def una_a_una():
    c = usar('contactos_guardar', nombre='Ane', apellidos='Etxebarria', telefonos=['móvil: 600111222'], correos=['ane@a.es'], empresa='Mía', cumple='1980-12-19', nota='una nota', favorito=True); ver('crea contacto', 'id' in c, str(c))
    i = c.get('id', ''); f = usar('contactos_ver', id=i); ver('lo lee entero', f.get('apellidos') == 'Etxebarria' and f.get('empresa') == 'Mía' and f.get('cumple') == '1980-12-19' and f.get('favorito') is True and f.get('nota') == 'una nota', json.dumps(f, ensure_ascii=False))
    usar('contactos_guardar', id=i, telefonos=['trabajo: 600 111 222', 'casa: 944000111'], empresa='Otra', nota=''); f = usar('contactos_ver', id=i)
    ver('lo cambia', len(f.get('telefonos', [])) == 2 and f.get('empresa') == 'Otra' and 'nota' not in f and f.get('correos') == ['ane@a.es'] and f.get('nombre') == 'Ane', json.dumps(f, ensure_ascii=False))
    ver('Android lo tiene', 'Etxebarria' in sh('content', 'query', '--uri', 'content://com.android.contacts/contacts', '--projection', 'display_name'))
    r, _ = confirmando('Aceptar', 'contactos_borrar', id=i); ver('borra solo al aceptar', 'hecho' in r, str(r)); ver('ya no está', 'error' in usar('contactos_ver', id=i))
    ver('crea un documento', 'hecho' in usar('documentos_crear', nombre='Prueba.docx', texto='# Hola\nMundo')); ver('lo lee', len(usar('documentos_leer', nombre='Prueba.docx').get('parrafos', [])) == 2)
    ver('lo edita', 'hecho' in usar('documentos_editar', nombre='Prueba.docx', donde='1', texto='Cambiado')); ver('lo pasa a PDF', 'hecho' in usar('documentos_pdf', nombre='Prueba.docx'))
    usar('documentos_crear', nombre='Hoja.xlsx', texto='a;1,5\nb;2\nt;=SUMA(B1:B2)'); h = usar('documentos_leer', nombre='Hoja.xlsx'); ver('calcula una hoja', h.get('hojas', [{}])[0].get('celdas', {}).get('B3') == '3.5', str(h))
    r, _ = confirmando('Rechazar', 'documentos_borrar', nombre='Hoja.xlsx'); ver('si se rechaza no borra', 'no ha confirmado' in str(r) and 'Hoja' in str(usar('documentos_lista')), str(r))
    # A última hora y sin antelación: con los 15 minutos de costumbre, el aviso ya habría pasado si la prueba corre de noche.
    usar('contactos_citas_guardar', asunto='Dentista', fecha=sh('date', '+%Y-%m-%d').strip(), hora='23:59', aviso=0); ver('resumen del día', (usar('contactos_resumen_dia').get('citas') or [{}])[0].get('asunto') == 'Dentista')
    ver('programa el aviso', 'app.suite.contactos' in sh('dumpsys', 'alarm')); ver('registro de llamadas', isinstance(usar('telefono_registro'), list))
    w = usar('navegador_leer', url='https://example.com'); ver('lee una web', 'Example Domain' in str(w), str(w)[:200])
    abrir('asistente'); r, _ = confirmando('Aceptar', 'telefono_llamar', numero='600111222'); time.sleep(3); foto('llamada')
    ver('llama desde Teléfono', '600111222' in sh('dumpsys', 'telecom') or 'hecho' in r and 'DIALING' in sh('dumpsys', 'telecom'), str(r)); sh('input', 'keyevent', '6'); time.sleep(2)
    abrir('asistente'); r = usar('navegador_abrir', url='https://example.com'); time.sleep(14); foto('navegador'); ver('el agente abre una página en Navegador', 'navegador' in delante() and any('example.com' in x for x in textos()), f'{r} {delante()} {textos()[:8]}')
    multimedia(); abrir('asistente')


def multimedia():
    """Un vídeo y una foto hechos en el propio emulador, editados por el agente."""
    P = 'app.suite.multimedia'; d = f'/data/data/{P}/files/suite/multimedia'
    sh('input', 'keyevent', '3'); sh('screenrecord --time-limit 6 --bit-rate 2000000 /data/local/tmp/v.mp4 & for i in 1 2 3 4; do input swipe 500 1800 500 400 300; input swipe 500 400 500 1800 300; done; wait'); sh('screencap', '-p', '/data/local/tmp/f.png')
    sh(f'cp /data/local/tmp/v.mp4 /data/local/tmp/f.png {d}/ && chown $(stat -c %U:%G {d}) {d}/* && restorecon -R {d}')
    ver('ve los archivos', len(usar('multimedia_lista')) == 2, str(usar('multimedia_lista')))
    ver('retoca una foto', 'hecho' in usar('multimedia_imagen', nombre='f.png', girar=1, ancho=300, filtro='sepia', brillo=10))
    for a, x in (('recortar', {'desde': '1', 'hasta': '2.5'}), ('quitar_audio', {}), ('unir', {})):
        t = time.time(); r = usar('multimedia_video', nombre='v.mp4|v.mp4' if a == 'unir' else 'v.mp4', accion=a, **x); ver('vídeo: ' + a, 'hecho' in r, f'{r} {time.time() - t:.1f} s')


def seguridad():
    """Una aplicación sin la misma firma, aunque sea el administrador del sistema, no puede pedir nada."""
    for m in ('exportar', 'tabla', 'herramientas'):
        r = subprocess.run(['adb', 'shell', 'content', 'call', '--uri', 'content://app.suite.facturacion.puente', '--method', m], capture_output=True); t = (r.stdout + r.stderr).decode()
        ver(f'rechaza a un extraño que pide «{m}»', 'misma firma' in t, t[:300])
    p = sh('dumpsys', 'package', 'app.suite.facturacion').split('requested permissions:')[-1].split('install permissions')[0]; ver('Facturación no puede conectarse a internet', 'android.permission.INTERNET' not in p, p[:300])


def cuenta():
    """Añade el buzón de prueba como lo haría una persona."""
    abrir('correo', True); foto('correo-vacio'); tocar('Añadir cuenta', exacto=False); tocar('Dirección de correo'); escribe('yo@prueba.test'); tocar('Contraseña'); escribe('clave'); foto('correo-cuenta')
    tocar('Ver servidores'); print('campos', textos())
    for viejo, nuevo in (('imap.prueba.test', '10.0.2.2'), ('smtp.prueba.test', '10.0.2.2')): rellena(viejo, nuevo)
    foto('correo-servidores'); tocar('Comprobar y guardar'); time.sleep(8); foto('correo'); ver('añade la cuenta, con su certificado comprobado', 'yo@prueba.test' in textos(), str(textos()[:20]))


def oficina():
    """El encargo entero: buscar el contacto, hacer la factura, aceptarla y que llegue el correo con su PDF."""
    usar('contactos_guardar', nombre='Ana', apellidos='Ruiz', telefonos=['móvil: 600333444'], correos=['ana@cliente.test'], direccion='Calle Mayor 1')
    a = usar('inventario_articulos_guardar', nombre='Reja forjada', precio='250', iva='21'); usar('inventario_mover', articulo=a['id'], cantidad='5', motivo='Entrada')
    t = time.time(); p = usar('facturacion_preparar', cliente='ana ruiz', lineas=[{'concepto': 'reja', 'cantidad': '2'}, {'concepto': 'Montaje', 'cantidad': '1', 'precio': '80'}])
    ver('prepara la factura con el contacto y el precio del inventario', p.get('total') == '701.80' and p.get('cliente_nuevo') is True, f'{p} {time.time() - t:.1f} s')
    ver('Documentos ve el PDF de Facturación', 'facturacion/' in str(usar('documentos_lista')), str(usar('documentos_lista'))[:300])
    abrir('asistente'); antes = len(glob.glob('/tmp/correo/enviado/*'))
    r, t = confirmando('Rechazar', 'facturacion_enviar', id=p.get('id')); ver('rechazada, no sale nada', 'error' in r and len(glob.glob('/tmp/correo/enviado/*')) == antes, str(r))
    r, t = confirmando('Aceptar', 'facturacion_enviar', 'confirmar-factura', id=p.get('id'))
    ver('se ve todo antes de aceptar', all(x in t for x in ('Reja forjada', '701,80 €', 'ana@cliente.test')), t[:700]); ver('emite y envía', 'hecho' in r, str(r))
    l = sorted(glob.glob('/tmp/correo/enviado/*'))[antes:]
    if l:
        m = email.message_from_bytes(open(l[0], 'rb').read(), policy=email.policy.default); ad = list(m.iter_attachments())
        ver('llega el correo con la factura en PDF', m['To'] == 'ana@cliente.test' and r.get('numero', '?') in m['Subject'] and ad and ad[0].get_content()[:4] == b'%PDF', f"{m['To']} | {m['Subject']} | {[(x.get_filename(), len(x.get_content())) for x in ad]}")
        open(f'{SAL}/factura.pdf', 'wb').write(ad[0].get_content() if ad else b'')
    else: ver('llega el correo con la factura en PDF', False, 'no ha salido nada')
    e = {x['nombre']: x['existencias'] for x in usar('inventario_existencias').get('articulos', [])}; ver('descuenta las existencias', e.get('Reja forjada') == '3', str(e))
    ver('consta el cobro pendiente', '701.80' in str(usar('facturacion_pendiente'))); ver('está en la carpeta de enviados', r.get('numero', '?') in str(usar('correo_buscar', carpeta='Sent')), str(usar('correo_buscar', carpeta='Sent'))[:300])
    b = usar('fiscal_borrador', modelo='303', anio=int(sh('date', '+%Y')), trimestre=(int(sh('date', '+%m')) + 2) // 3); ver('Fiscal cuenta esa factura', b.get('resultado') == '121.80', str(b))
    abrir('facturacion'); foto('facturacion-lista'); tocar('Factura', exacto=False, veces=2, obligatorio=False); time.sleep(1); foto('facturacion-ficha')


def mucho():
    """Más de 1 MB de una aplicación a otra, que es lo que Android no deja pasar de una vez."""
    t = time.time()
    for k in range(600): usar('inventario_articulos_guardar', nombre=f'Pieza {k:04}', precio='1.5', iva='21', nota='x' * 2000)
    print(f'600 artículos en {time.time() - t:.0f} s'); p = usar('facturacion_preparar', cliente='Ana Ruiz', lineas=[{'concepto': 'Pieza 0599', 'cantidad': '10'}]); ver('cruza más de 1 MB entre aplicaciones', p.get('base') == '15.00', str(p))


def despertar():
    """Una aplicación parada del todo vuelve a contestar sin que nadie la abra, y despertarla no quita a Agente de delante."""
    abrir('asistente')
    for a in ('contactos', 'inventario'): sh('am', 'force-stop', 'app.suite.' + a)
    time.sleep(1); r = usar('contactos_buscar', texto='Ane'); ver('despierta a una aplicación parada y le pregunta', 'resultados' in r, str(r)[:300])
    sh('am', 'force-stop', 'app.suite.inventario'); time.sleep(1)
    sh('am', 'start', '-n', 'app.suite.inventario/app.suite.Despierta', '-f', '0x10010000'); time.sleep(3)
    vivo = bool(sh('pidof', 'app.suite.inventario').strip()); d = delante()
    ver('la abre un instante sin quitar a Agente de delante', vivo and 'asistente' in d, f'vivo={vivo} delante={d}')


def freellm():
    """El FreeLLMAPI que va dentro arranca, crea su cuenta, activa los proveedores que no piden clave y abre su panel con la sesión iniciada."""
    abrir('asistente', True); tocar('Ajustes'); tocar('Qué modelo usa', exacto=False); tocar('FreeLLMAPI incluido'); t = time.time()
    ok = esperar(' listo', 300); foto('freellm'); ver('el FreeLLMAPI incluido arranca y crea su cuenta', ok, f'{time.time() - t:.0f} s')
    if not ok: print(sh('run-as', 'app.suite.asistente', 'tail', '-c', '1500', 'files/freellmapi/registro.txt')); return
    ver('Node está en marcha dentro de Agente', bool(sh('pgrep', '-f', 'server/dist/index.js').strip()))
    ver('activa él solo los proveedores que no piden clave', esperar('proveedores listos', 90), str(textos()[5:8]))
    # Con un proveedor de verdad, por internet: depende de ellos, así que se enseña pero no cuenta como fallo.
    tocar('Pregunta de prueba'); escribe('Di solo hola'); tocar('Preguntar'); time.sleep(5)
    for _ in range(30):
        if 'Preguntando…' not in textos(): break
        time.sleep(3)
    foto('freellm-respuesta'); print('          respuesta de un proveedor sin clave:', textos()[-2:], flush=True)
    tocar('Abrir el panel'); time.sleep(12); foto('freellm-panel'); r = sh('dumpsys', 'activity', 'activities').split('ResumedActivity')[-1][:200]
    ver('abre el panel', 'freellm.Panel' in r, r)  # no se lee su contenido: es una página web y «uiautomator» se cierra al intentarlo
    atras(); time.sleep(2); ver('vuelve a Agente', esperar('proveedores listos', 60))
    # Los datos sensibles, solo con permiso expreso: apagado de entrada, se enciende tras el aviso y se puede apagar.
    ap = esperar('Apagado: con FreeLLMAPI', 5); tocar('Dejar que vea también los datos personales y fiscales'); av = esperar('¿Dejar que FreeLLMAPI vea tus datos?', 10); foto('freellm-permiso')
    tocar('Permitir'); ac = esperar('Activado: lo que el asistente consulte', 10); tocar('Dejar que vea también los datos personales y fiscales'); ver('los datos sensibles, solo con permiso expreso', ap and av and ac and esperar('Apagado: con FreeLLMAPI', 10), f'apagado={ap} aviso={av} activado={ac}')
    tocar('Parar FreeLLMAPI'); time.sleep(8); ver('se para', not sh('pgrep', '-f', 'server/dist/index.js').strip())
    tocar('Dentro del móvil'); time.sleep(2)


def faltan():
    """Se quitan piezas y lo demás sigue, diciendo qué falta."""
    for a in ('inventario', 'correo'): print(a, adb('uninstall', 'app.suite.' + a).decode().strip())
    time.sleep(4); s = {x['id']: x['disponible'] for x in usar('suite_secciones')}; ver('Agente se entera de lo que se quita', not s['inventario'] and not s['correo'] and s['facturacion'], str(s))
    p = usar('facturacion_preparar', cliente='Ana Ruiz', lineas=[{'concepto': 'Puerta', 'cantidad': '1', 'precio': '100'}]); ver('Facturación sigue sin Inventario', p.get('total') == '121.00', str(p))
    r = usar('facturacion_enviar', id=p.get('id')); ver('dice que falta Correo', 'Correo' in str(r.get('error')), str(r))
    r = usar('facturacion_preparar', cliente='Ana Ruiz', lineas=[{'concepto': 'Reja', 'cantidad': '1'}]); ver('pide el precio que no puede buscar', 'precio' in str(r.get('error')), str(r))
    abrir('asistente', True); foto('faltan')


def modelo(f):
    """Pone el modelo de verdad en su sitio, como si lo hubiera descargado la app, y le pregunta."""
    P = 'app.suite.asistente'; n = os.path.basename(f); d = f'/sdcard/Android/data/{P}/files/modelos'
    sh('am', 'force-stop', P); sh('mkdir', '-p', d); print(adb('push', f, f'{d}/{n}', t=900).decode()[-200:])
    u = sh('stat', '-c', '%U:%G', f'/data/data/{P}/files').strip(); x = f'/data/data/{P}/shared_prefs'
    open('m.xml', 'w').write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map><string name=\"archivo\">{n}</string><long name=\"bytes\" value=\"{os.path.getsize(f)}\" /></map>")
    adb('push', 'm.xml', '/data/local/tmp/m.xml'); sh(f'mkdir -p {x} && cp /data/local/tmp/m.xml {x}/motor.xml && chown -R {u} {x} && restorecon -R {x} && chown -R {u} {d}; chmod -R 777 {d}')
    def preguntar(t, s=420, acepta=''):
        abrir('asistente', True); tocar('Pide algo a tu asistente'); escribe(t); tocar('Enviar'); i = time.time(); time.sleep(4); visto = ''
        while time.time() - i < s:
            l = textos()
            if acepta and 'Aceptar' in l: visto = ' '.join(l); foto('ia-confirmar'); tocar('Aceptar'); time.sleep(2); continue
            if not any(x.endswith('…') for x in l): break
            time.sleep(3)
        r = textos(); print(f'{time.time() - i:.0f} s', r[-8:], flush=True); return ' '.join(r[6:]).lower(), visto
    abrir('asistente', True); tocar('Autochequeo', exacto=False); time.sleep(1); foto('chequeo'); ver('reconoce el modelo', any('Gemma 4 E2B' in x for x in textos()), str(textos()[-16:]))
    r, _ = preguntar('Que citas tengo hoy'); foto('ia-1'); ver('el modelo consulta la agenda en la otra aplicación', 'dentista' in r, r[:400])
    # Cinco maneras de pedir lo mismo. Vale si sale un correo y el total es el que toca.
    bien = 0; casos = [('Haz una factura a Ana Ruiz de 1 reja forjada y mandasela por correo', '302,50'), ('Hazle una factura a Ana de dos rejas y mandasela', '605,00'),
                       ('Factura a Ana Ruiz 3 rejas forjadas y enviasela por correo', '907,50'), ('Prepara y envia a Ana una factura de una reja forjada', '302,50'), ('Manda a Ana Ruiz una factura por 2 rejas y un montaje de 80 euros', '701,80')]
    for k, (t, total) in enumerate(casos):
        antes = len(glob.glob('/tmp/correo/enviado/*')); r, v = preguntar(t, 300, 'si'); foto(f'ia-factura-{k}'); n = len(glob.glob('/tmp/correo/enviado/*')) - antes
        ok = n == 1 and f'Total {total}' in v; bien += ok; print('   ', 'SÍ ' if ok else 'NO ', t, '| enviados', n, '| total', re.findall(r'Total ([\d.,]+)', v), '|', r[:300], flush=True)
    ver('hace las facturas pedidas hablando y las manda', bien >= 4, f'{bien} de {len(casos)}')


def main(d):
    adb('root'); time.sleep(3); adb('wait-for-device')
    # Los avisos de otras apps («Pixel Launcher no responde») taparían la prueba
    sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); sh('settings', 'put', 'secure', 'long_press_timeout', '1500'); sh('input', 'keyevent', '3'); time.sleep(20)
    for a in APPS:
        f = f'{d}/{a}/release/app-{a}-release.apk'; print(f'{a:12} {os.path.getsize(f) / 1e6:6.1f} MB ', adb('install', '-r', '-g', f, t=600).decode().strip().split('\n')[-1], flush=True)
    cada_una()
    if fallos: caidas(); sys.exit('Alguna no abre: no tiene sentido seguir')
    agente()
    if CLAVE:
        una_a_una(); despertar(); seguridad()
        if '--correo' in sys.argv: cuenta(); abrir('asistente'); oficina()
        mucho()
    freellm()
    if '--modelo' in sys.argv: modelo(sys.argv[sys.argv.index('--modelo') + 1])
    if CLAVE: abrir('asistente', True); time.sleep(3); faltan()
    n = caidas(); ver('sin cierres inesperados', n == 0, f'{n} cierres')
    subprocess.run([sys.executable, 'herramientas/volcar.py', SAL])
    print('\nFALLOS:' if fallos else '\nTODO BIEN', *fallos, sep='\n')
    sys.exit(1 if fallos else 0)


main(sys.argv[1])
