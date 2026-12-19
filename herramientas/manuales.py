"""Pasa los manuales a PDF. Necesita Chrome o Chromium y `pip install markdown`."""
import pathlib, re, shutil, subprocess, sys, tempfile, unicodedata
import markdown

D = pathlib.Path(__file__).resolve().parent.parent / 'docs'
CHROME = next((c for c in map(shutil.which, ['google-chrome', 'chromium', 'chromium-browser', 'chrome']) if c), None)
CSS = '''
@page { size: A4; margin: 18mm 17mm }
body { font: 10.5pt/1.5 "Noto Sans", "DejaVu Sans", Arial, sans-serif; color: #1b2327 }
h1 { font-size: 24pt; color: #1f4e5f; margin: 0 0 4mm } h2 { font-size: 16pt; color: #1f4e5f; margin: 9mm 0 3mm; border-bottom: 1px solid #c9d6da; padding-bottom: 1mm }
h3 { font-size: 12pt; margin: 6mm 0 2mm } h1, h2, h3 { break-after: avoid }
a { color: #1f4e5f; text-decoration: none } p, li { orphans: 3; widows: 3 }
table { border-collapse: collapse; width: 100%; margin: 3mm 0; font-size: 9.5pt } tr { break-inside: avoid }
th, td { border: 1px solid #c9d6da; padding: 1.5mm 2mm; text-align: left; vertical-align: top; overflow-wrap: break-word } th { background: #e8eff1 }
code { font: 9pt "DejaVu Sans Mono", monospace; background: #f0f4f5; overflow-wrap: break-word }
pre { background: #f0f4f5; padding: 3mm; white-space: pre-wrap; break-inside: avoid; line-height: 1.35 } pre code { font-size: 8.3pt }
img { max-width: 100%; max-height: 82mm; border: 1px solid #c9d6da; margin: 2mm 3mm 2mm 0 } blockquote { border-left: 3px solid #1f4e5f; margin: 3mm 0; padding-left: 4mm }
'''


def ancla(t, _=None):
    """Igual que GitHub, para que funcionen los enlaces del índice."""
    t = unicodedata.normalize('NFC', re.sub('<[^>]+>', '', t)).lower()
    return re.sub(r'[^\w\- ]', '', t).replace(' ', '-')


def main():
    if not CHROME: sys.exit('No encuentro Chrome ni Chromium')
    (D / 'pdf').mkdir(exist_ok=True)
    for md, pdf in [('MANUAL_USUARIO.md', 'Manual_de_usuario.pdf'), ('MANUAL_TECNICO.md', 'Manual_tecnico.pdf'), ('HERRAMIENTAS.md', 'Herramientas_para_agentes.pdf')]:
        cuerpo = markdown.markdown((D / md).read_text('utf-8'), extensions=['tables', 'fenced_code', 'sane_lists', 'toc'], extension_configs={'toc': {'slugify': ancla}})
        faltan = {h for h in re.findall(r'href="#([^"]+)"', cuerpo)} - set(re.findall(r'id="([^"]+)"', cuerpo))
        if faltan: sys.exit(f'{md}: enlaces rotos {faltan}')
        for otro, p in [('MANUAL_USUARIO.md', 'Manual_de_usuario.pdf'), ('MANUAL_TECNICO.md', 'Manual_tecnico.pdf'), ('HERRAMIENTAS.md', 'Herramientas_para_agentes.pdf')]:
            cuerpo = re.sub(rf'href="{otro}(#[^"]*)?"', f'href="https://github.com/JosebaMuro/suite-android/blob/main/docs/{otro}"', cuerpo)
        titulo = re.search('<h1[^>]*>(.*?)</h1>', cuerpo).group(1)
        with tempfile.TemporaryDirectory() as t:
            h = D / f'.{md}.html'
            h.write_text(f'<!doctype html><html lang="es"><meta charset="utf-8"><title>{titulo}</title><style>{CSS}</style>{cuerpo}</html>', 'utf-8')
            try:
                subprocess.run([CHROME, '--headless=new', '--no-sandbox', '--disable-gpu', f'--user-data-dir={t}', '--no-pdf-header-footer',
                                '--generate-pdf-document-outline', f'--print-to-pdf={D / "pdf" / pdf}', h.as_uri()], check=True, capture_output=True, timeout=120)
            finally:
                h.unlink()
        print(pdf, (D / 'pdf' / pdf).stat().st_size // 1024, 'KB')


if __name__ == '__main__': main()
