"""Dibuja los avatares de las secciones: imagen fija, cuadros para la app y clips para Infinito (9000-tokens).

    pip install pillow      (y ffmpeg en el PATH para los clips)
    python herramientas/avatares.py              (todos)
    python herramientas/avatares.py proyectos    (solo los que se nombren; a los nuevos les pone tambien su icono de Android)
"""
import json, math, os, shutil, subprocess, sys, tempfile
from PIL import Image, ImageDraw

S = 1024
COL = dict(contactos='#2F7D6B', telefono='#3A8F4D', proveedores='#B0622B', inventario='#8A6D2F', facturacion='#2E6DA4', correo='#B8433F',
           documentos='#4A5FB0', fiscal='#6B4C93', nominas='#A13D74', navegador='#1F8A9E', multimedia='#C2742A', asistente='#1F4E5F', proyectos='#3E5C76')
TIT = dict(contactos='Contactos', telefono='Teléfono', proveedores='Proveedores', inventario='Inventario', facturacion='Facturación', correo='Correo',
           documentos='Documentos', fiscal='Fiscal', nominas='Nóminas', navegador='Navegador', multimedia='Multimedia', asistente='Asistente', proyectos='Proyectos')
W, N = '#FFFFFF', '#1B2430'
ESTADOS = dict(idle=2, working=2, making=2, done=2)
CLIPS = {'idle': 'idle', 'working': 'working', 'making-something': 'making', 'milestone-level-up': 'done'}


def claro(h, f):
    return tuple(int(v + (255 - v) * f) for v in (int(h[i:i + 2], 16) for i in (1, 3, 5)))


def objeto(d, k, c):
    L = lambda p, w=18: d.line(p, fill=c, width=w, joint='curve')
    if k == 'contactos': d.ellipse((467, 705, 557, 795), fill=c); d.pieslice((422, 815, 602, 1010), 180, 360, fill=c)
    if k == 'telefono': [d.ellipse((x - 22, y - 22, x + 22, y + 22), fill=c) for y in (720, 790, 860) for x in (432, 512, 592)]
    if k == 'proveedores':
        d.rectangle((400, 745, 530, 850), fill=c); d.polygon([(545, 775), (600, 775), (632, 815), (632, 850), (545, 850)], fill=c)
        [d.ellipse((x - 27, 830, x + 27, 884), fill=c, outline=W, width=9) for x in (448, 585)]
    if k == 'inventario': d.rectangle((455, 705, 570, 785), fill=c); d.rectangle((392, 800, 505, 885), fill=c); d.rectangle((520, 800, 633, 885), fill=c)
    if k == 'facturacion':
        d.polygon([(432, 700), (592, 700), (592, 890), (560, 868), (528, 890), (496, 868), (464, 890), (432, 868)], fill=c); [d.line((462, y, 562, y), fill=W, width=12) for y in (742, 778, 814)]
    if k == 'correo': d.rounded_rectangle((402, 722, 622, 872), 16, fill=c); d.line([(414, 738), (512, 812), (610, 738)], fill=W, width=15, joint='curve')
    if k == 'documentos': d.polygon([(437, 700), (545, 700), (592, 748), (592, 890), (437, 890)], fill=c); [d.line((465, y, 563, y), fill=W, width=12) for y in (775, 812, 849)]
    if k == 'fiscal': d.polygon([(512, 695), (630, 755), (394, 755)], fill=c); [d.rectangle((x - 14, 770, x + 14, 845), fill=c) for x in (432, 485, 539, 592)]; d.rectangle((398, 858, 626, 884), fill=c)
    if k == 'nominas':
        d.ellipse((422, 705, 602, 885), fill=c); d.arc((472, 752, 562, 842), 50, 310, fill=W, width=16); d.line((452, 785, 530, 785), fill=W, width=12); d.line((452, 812, 530, 812), fill=W, width=12)
    if k == 'navegador': d.ellipse((422, 705, 602, 885), outline=c, width=17); d.ellipse((472, 705, 552, 885), outline=c, width=13); L([(430, 795), (594, 795)], 13)
    if k == 'multimedia': d.ellipse((422, 705, 602, 885), fill=c); d.polygon([(486, 750), (486, 840), (562, 795)], fill=W)
    if k == 'proyectos': [d.rounded_rectangle((x, y, x + 78, y + 78), 16, fill=c) for y in (712, 806) for x in (428, 518)]
    if k == 'asistente': d.rounded_rectangle((405, 715, 619, 845), 34, fill=c); d.polygon([(450, 835), (510, 835), (440, 890)], fill=c); [d.ellipse((x - 14, 766, x + 14, 794), fill=W) for x in (462, 512, 562)]


def antena(d, k, c, dx, luz):
    i = list(COL).index(k) % 4
    b = '#F2B84B' if luz else c
    if i == 0: d.line((512, 190, 512 + dx, 110), fill=c, width=22); d.ellipse((477 + dx, 60, 547 + dx, 130), fill=b)
    if i == 1: [(d.line((512 + s * 110, 200, 512 + s * 165 + dx, 115), fill=c, width=22), d.ellipse((512 + s * 165 - 30 + dx, 80, 512 + s * 165 + 30 + dx, 140), fill=b)) for s in (-1, 1)]
    if i == 2: d.pieslice((392, 90, 632, 330), 180, 360, fill=c); d.ellipse((492, 70, 532, 110), fill=b)
    if i == 3: d.polygon([(392, 200), (432 + dx, 95), (492, 180), (512 + dx, 75), (532, 180), (592 + dx, 95), (632, 200)], fill=b if luz else c)


def dibujar(k, estado='idle', n=0, tam=512):
    c = COL[k]
    im = Image.new('RGB', (S, S), claro(c, .80)); d = ImageDraw.Draw(im)
    # La cabeza sube o baja un poco; el cuerpo no se mueve.
    y = {'idle': 0, 'working': -8 * n, 'making': 10 * n, 'done': -26 * (1 - n)}[estado]
    capa = Image.new('RGBA', (S, S), (0, 0, 0, 0)); h = ImageDraw.Draw(capa)
    antena(h, k, c, {'making': 14 * (2 * n - 1), 'done': 10 * (2 * n - 1)}.get(estado, 0), estado in ('making', 'done') or estado == 'working' and n)
    d.rounded_rectangle((252, 640, 772, 1100), 130, fill=c); d.rounded_rectangle((342, 675, 682, 920), 50, fill=W); objeto(d, k, c)
    [h.rounded_rectangle((512 + s * 330 - 40, 340, 512 + s * 330 + 40, 480), 30, fill=c) for s in (-1, 1)]
    h.rounded_rectangle((212, 180, 812, 620), 170, fill=claro(c, .12)); h.rounded_rectangle((272, 250, 752, 560), 120, fill=N)
    for x in (402, 622):
        if estado == 'idle' and n: h.line((x - 40, 398, x + 40, 398), fill=W, width=16)
        elif estado == 'done': h.arc((x - 48, 355, x + 48, 455), 200, 340, fill=W, width=22)
        else:
            h.ellipse((x - 44, 345, x + 44, 445), fill=W)
            px, py = {'working': (-12 if n else 24, 355), 'making': (6, 398)}.get(estado, (12, 376))
            h.ellipse((x + px - 16, py - 8, x + px + 16, py + 24), fill=N)
    if estado == 'done': h.pieslice((442, 420, 582, 530), 0, 180, fill=W)
    elif estado == 'making': h.ellipse((490, 470, 534, 510 - 12 * n), fill=W)
    elif estado == 'working': h.line((478, 490, 546, 490), fill=W, width=15)
    else: h.arc((457, 410, 567, 500), 20, 160, fill=W, width=15)
    im.paste(capa, (0, y), capa)
    return im.resize((tam, tam), Image.LANCZOS)


def icono(k):
    """El avatar, mas pequeno y centrado, como lo pide el icono adaptable de Android."""
    a = dibujar(k, tam=307); im = Image.new('RGB', (432, 432), claro(COL[k], .80)); im.paste(a, (62, 76))
    im.paste(a.crop((0, 306, 307, 307)).resize((307, 49)), (62, 383))
    return im


def main():
    aqui = os.path.dirname(os.path.abspath(__file__))
    raiz = os.path.join(aqui, '..', 'avatares')
    for k in sys.argv[1:] or COL:
        f = os.path.join(aqui, '..', 'app', 'src', k, 'res', 'drawable-nodpi', 'ic_frente.webp')
        if not os.path.exists(f): os.makedirs(os.path.dirname(f)); icono(k).save(f, quality=90)
        b = os.path.join(raiz, k)
        os.makedirs(b + '/cuadros', exist_ok=True); os.makedirs(b + '/animations', exist_ok=True)
        dibujar(k).save(b + '/avatar.webp', quality=90)
        for e, m in ESTADOS.items():
            for n in range(m): dibujar(k, e, n, 288).save(f'{b}/cuadros/{e}{n}.webp', quality=82)
        estados = {}
        if shutil.which('ffmpeg'):
            for clip, e in CLIPS.items():
                with tempfile.TemporaryDirectory() as t:
                    sec = [0] * 34 + [1] * 2 if e == 'idle' else ([0] * 8 + [1] * 8) * 2
                    for i, n in enumerate(sec): dibujar(k, e, n, 360).save(f'{t}/{i:03}.png') if i in (0, sec.index(1)) else os.link(f'{t}/{0 if n == 0 else sec.index(1):03}.png', f'{t}/{i:03}.png')
                    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-framerate', '12', '-i', t + '/%03d.png', '-c:v', 'libx264', '-crf', '28', '-pix_fmt', 'yuv420p', '-movflags', '+faststart', f'{b}/animations/{clip}.mp4'], check=True)
                estados[clip.replace('-', '_')] = f'animations/{clip}.mp4'
        json.dump({'format': 'muse-avatar', 'version': 1, 'name': TIT[k], 'still': 'avatar.webp', 'states': estados}, open(b + '/avatar.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=2)


if __name__ == '__main__':
    main()
