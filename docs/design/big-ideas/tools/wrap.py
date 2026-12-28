#!/usr/bin/env python3
"""Turn a board fragment into a canvas artboard and a local preview page.

usage: wrap.py <Name> <width> <height> "<Title>"
reads  src/<Name>.html      : optional <helmet>...</helmet>, then ONE root <div ...>...</div>
writes project/<Name>.dc.html (for the canvas) and preview/<Name>.html (for Playwright)

Photos: write <img src="@@photo:legs@@"> (names are the keys of photos/photos.json).
The preview gets the local file, the artboard gets the uploaded url.
"""
import json, os, re, sys, html
root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
name, w, h, title = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4]
src = open(os.path.join(root, 'src', name + '.html'), encoding='utf-8').read().strip()
m = re.match(r'\s*<helmet>(.*?)</helmet>\s*(.*)\Z', src, re.S)
helmet, body = (m.group(1).strip(), m.group(2).strip()) if m else ('<style>body{margin:0}</style>', src)
problems = []
if '{{' in body or '}}' in body: problems.append('double braces found: they are template holes on the canvas, remove them')
if re.search(r'<(?!br|img|hr|input|meta|link)[a-zA-Z][^<>]*/>', body): problems.append('self-closing tag found (e.g. <path .../>): write explicit close tags, <path ...></path>')
if re.search(r'<script', body, re.I): problems.append('no <script> in a board')
if re.search(r'style="[^"]*url\(', body): problems.append('url() inside an inline style: move it to a class in <helmet><style>')
if 'data:image' in body or 'data:image' in helmet: problems.append('no data: URIs')
pj = os.path.join(root, 'photos', 'photos.json')
photos = json.load(open(pj)) if os.path.exists(pj) else {}
def sub(text, key):
    def rep(mo):
        p = photos.get(mo.group(1))
        if not p: problems.append('unknown photo ' + mo.group(1)); return ''
        return p[key]
    return re.sub(r'@@photo:([a-z0-9_-]+)@@', rep, text)
t = html.escape(title)
dc = f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>{t}</title>
<script src="./support.js"></script>
</head>
<body>
<x-dc>
<helmet>
{sub(helmet, 'blob')}
</helmet>
{sub(body, 'blob')}
</x-dc>
<script type="text/x-dc" data-dc-script data-props='{{"$preview":{{"width":{w},"height":{h}}}}}'>
class Component extends DCLogic {{
renderVals() {{
return {{}};
}}
}}
</script>
</body>
</html>
'''
pv = f'''<!doctype html>
<html lang="en"><head><meta charset="utf-8"><title>{t}</title>
{sub(helmet, 'local')}
</head><body style="margin:0">
{sub(body, 'local')}
</body></html>
'''
open(os.path.join(root, 'project', name + '.dc.html'), 'w', encoding='utf-8').write(dc)
open(os.path.join(root, 'preview', name + '.html'), 'w', encoding='utf-8').write(pv)
print(f'wrote project/{name}.dc.html ({len(dc)} chars) and preview/{name}.html')
for p in problems: print('PROBLEM:', p)
sys.exit(1 if problems else 0)
