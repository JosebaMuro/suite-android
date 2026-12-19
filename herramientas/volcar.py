"""Escribe en el registro de la compilación las imágenes de una carpeta, para poder revisarlas sin descargar nada."""
import base64, os, sys
for n in sorted(os.listdir(sys.argv[1])):
    b = base64.b64encode(open(os.path.join(sys.argv[1], n), 'rb').read()).decode()
    for i in range(0, len(b), 4000): print(f'@@IMG {n} {b[i:i + 4000]}')
