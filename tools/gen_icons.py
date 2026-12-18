"""يولّد أيقونات خطية (VectorDrawable) من مسارات SVG بسيطة ← res/drawable/ic_*.xml"""
import re, sys, os, json
ICONS = json.load(open(sys.argv[1], encoding='utf-8'))
OUT = sys.argv[2]
def circ(cx, cy, r): return f'M{cx-r},{cy}a{r},{r} 0 1,0 {2*r},0a{r},{r} 0 1,0 {-2*r},0z'
def rect(x, y, w, h, rx):
    if not rx: return f'M{x},{y}h{w}v{h}h{-w}z'
    return (f'M{x+rx},{y}h{w-2*rx}a{rx},{rx} 0 0,1 {rx},{rx}v{h-2*rx}a{rx},{rx} 0 0,1 {-rx},{rx}'
            f'h{-(w-2*rx)}a{rx},{rx} 0 0,1 {-rx},{-rx}v{-(h-2*rx)}a{rx},{rx} 0 0,1 {rx},{-rx}z')
def attrs(s): return dict(re.findall(r'([\w-]+)="([^"]*)"', s))
for name, svg in ICONS.items():
    paths = []
    for tag, a in re.findall(r'<(path|circle|rect)([^>]*)>', svg):
        a = attrs(a); f = lambda k, d=0: float(a.get(k, d))
        filled = a.get('fill') == 'currentColor'
        if tag == 'path': d = a['d']
        elif tag == 'circle': d = circ(f('cx'), f('cy'), f('r'))
        else: d = rect(f('x'), f('y'), f('width'), f('height'), f('rx'))
        if filled: paths.append(f'    <path android:fillColor="#FF000000" android:pathData="{d}"/>')
        else: paths.append(f'    <path android:strokeColor="#FF000000" android:strokeWidth="1.8" android:strokeLineCap="round" android:strokeLineJoin="round" android:fillColor="#00000000" android:pathData="{d}"/>')
    xml = ('<?xml version="1.0" encoding="utf-8"?>\n<vector xmlns:android="http://schemas.android.com/apk/res/android" '
           'android:width="24dp" android:height="24dp" android:viewportWidth="24" android:viewportHeight="24" android:autoMirrored="false">\n'
           + '\n'.join(paths) + '\n</vector>\n')
    open(os.path.join(OUT, f'ic_{name}.xml'), 'w', encoding='utf-8').write(xml)
print(len(ICONS))
