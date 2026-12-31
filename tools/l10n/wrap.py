#!/usr/bin/env python3
"""Wave 8, 8.6: wraps the English texts in the Kotlin sources in tr(...), and lists them.

  wrap.py wrap     rewrite the sources (safe to run again: wrapped texts are left alone)
  wrap.py catalog  write tools/l10n/catalog.txt, every text inside tr(...), one per line

A text is a string with real words in it. Keys, file names, formats and the like are left alone, and so is
anything compared (==, when) or declared const. A template ("Arrive $h above") becomes
tr("Arrive {0} above", h) so a translation can move the value.
"""
import glob, os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SOURCES = ['app/src/main/java', 'shared/src/commonMain/kotlin']
SKIP_FILES = {'L10n.kt', 'Lang.kt', 'Igc.kt', 'IgcRead.kt', 'IgcCheck.kt', 'LiveJson.kt', 'ZoneCountry.kt', 'Pure.kt', 'NmeaVario.kt',
              'HeartRateParser.kt', 'SupabaseLiveApi.kt', 'VersionedAsset.kt'}
IMPORT = 'import com.paraglidingatlas.garud.l10n.tr'

SKIP_CALL = re.compile(r'''(?:\b(?:Log\.\w+|require|check|error|TODO|assert|println|print|
    \w*Exception|\w*Error|Regex|SimpleDateFormat|ofPattern|
    get(?:String|Int|Long|Boolean|Float|Double|StringSet|JSONObject|JSONArray|SharedPreferences|SystemService|Extra\w*)|
    put(?:String|Int|Long|Boolean|Float|Double|StringSet|Extra)?|opt(?:String|Int|Long|Boolean|Double|JSONObject|JSONArray)|
    has|remove|contains|containsKey|startsWith|endsWith|split|indexOf|lastIndexOf|substringAfter\w*|substringBefore\w*|
    removePrefix|removeSuffix|removeSurrounding|trim\w*|toRegex|matches|equals|
    File|Intent|parse|URL|URI|valueOf|set\w*Property|add\w*Property|setRequestMethod|header|getHeaderField|
    testTag|Color|parseColor|getInstance|forName|TimeZone|ZoneId\.of|Charset|charset|resolve|child|
    createTempFile|openFileOutput|openFileInput|getIdentifier|action|addAction|setAction|setType|setPackage|
    checkSelfPermission|arrayOf|rpc|call|post|get|query|encode|decode|digest|getBytes|toByteArray|
    name|id|key|route|tag|Screen\.\w+|NotificationChannel|NotificationCompat\.Builder|Notification\.Builder)
    \s*\(\s*)$''', re.X)
ANNOTATION = re.compile(r'@[\w:.]+\s*\((?:[^()]|\([^()]*\))*$')
AFTER_SKIP = re.compile(r'\s*(?:,\s*"(?:[^"\\\n]|\\.)*"\s*)*(?:->|==|!=|\bin\b|\bto\b\s*\{)')
BEFORE_SKIP = re.compile(r'(?:==|!=|\bin|\bis|\bconst val \w+(?:\s*:\s*String)?\s*=|\bcase)\s*$')
FORMAT_SPEC = re.compile(r'%[-+, 0#]*\d*(?:\.\d+)?[a-zA-Z%]')
DATE_ONLY = re.compile(r"^[dMyYHhmsSEaZzX :,./'\-]+$")


def is_text(text):
    """[text]: the literal as written, with each template replaced by \\0."""
    if '{' in text or '}' in text:
        return False
    w = FORMAT_SPEC.sub(' ', text.replace('\0', ' '))
    w = re.sub(r'\\[ntr"\'$\\]|\\u[0-9a-fA-F]{4}', ' ', w)
    if '://' in w or '\\' in w or DATE_ONLY.match(w.strip() or 'x') and len(w.strip()) < 24 and ' ' not in w.strip('. '):
        return False
    words = re.findall(r"[A-Za-z][A-Za-z']+", w)
    if not words or max(len(x) for x in words) < 3:
        return False
    s = w.strip()
    if ' ' not in s:
        # one word: only a capitalised plain word ("Altitude", "Back", "Altitude:")
        return bool(re.fullmatch(r"[A-Z][a-z]{2,}[.:!?…]*", s)) or bool(re.fullmatch(r"[A-Z][a-z]+-[a-z]+[.:!?]*", s))
    # several words: must not look like code, a path, a header or SQL
    if re.search(r"[_=<>;|]|\w\.\w{2,}\b(?<!e\.g)|/\w+/|^\s*(select|insert|update|delete|create|alter)\b", s, re.I) and not re.search(r"[a-z]{3,} [a-z]{2,} [a-z]{2,}", s):
        return False
    if len(words) < 2 and not re.search(r"\b[A-Z][a-z]{2,}", s):
        return False
    return True


class Lexer:
    def __init__(self, src, path):
        self.s = src; self.path = path; self.out = []; self.count = 0; self.keys = []

    def run(self):
        return self.code(0, len(self.s), top=True)

    def code(self, i, end, top=False):
        """Rewrites s[i:end], a piece of code. Returns the new text."""
        s = self.s; out = []; start = i
        while i < end:
            c = s[i]
            if s.startswith('//', i):
                j = s.find('\n', i); j = end if j < 0 or j > end else j
                out.append(s[i:j]); i = j
            elif s.startswith('/*', i):
                j = s.find('*/', i + 2); j = end if j < 0 else j + 2
                out.append(s[i:j]); i = j
            elif s.startswith('"""', i):
                j = s.find('"""', i + 3)
                while s.startswith('""""', j): j += 1
                j += 3
                out.append(s[i:j]); i = j
            elif c == "'":
                j = i + 1
                while s[j] != "'": j += 2 if s[j] == '\\' else 1
                out.append(s[i:j + 1]); i = j + 1
            elif c == '"':
                before = ''.join(out)
                lit, j = self.string(i)
                out.append(self.maybe_wrap(lit, before, s[j:j + 80]))
                i = j
            else:
                out.append(c); i += 1
        return ''.join(out)

    def string(self, i):
        """Parses the string starting at the quote s[i]. Returns (parts, index after the closing quote).
        parts: ('t', raw text) or ('e', rewritten expression, was_braced)."""
        s = self.s; i += 1; parts = []; buf = []
        while s[i] != '"':
            c = s[i]
            if c == '\\':
                buf.append(s[i:i + 2]); i += 2
            elif c == '$' and s[i + 1] == '{':
                depth = 0; j = i + 1
                while True:
                    ch = s[j]
                    if ch == '"':
                        _, j = self.skip_string(j); continue
                    if ch == "'":
                        j += 1
                        while s[j] != "'": j += 2 if s[j] == '\\' else 1
                    elif ch == '{': depth += 1
                    elif ch == '}':
                        depth -= 1
                        if depth == 0: break
                    j += 1
                if buf: parts.append(('t', ''.join(buf))); buf = []
                parts.append(('e', self.code(i + 2, j).strip(), True))
                i = j + 1
            elif c == '$' and (s[i + 1].isalpha() or s[i + 1] == '_'):
                j = i + 1
                while s[j].isalnum() or s[j] == '_': j += 1
                if buf: parts.append(('t', ''.join(buf))); buf = []
                parts.append(('e', s[i + 1:j], False))
                i = j
            else:
                buf.append(c); i += 1
        if buf: parts.append(('t', ''.join(buf)))
        return parts, i + 1

    def skip_string(self, i):
        if self.s.startswith('"""', i):
            j = self.s.find('"""', i + 3) + 3
            return None, j
        saved = (self.count, list(self.keys))
        r = self.string(i)
        self.count, self.keys = saved
        return r

    def maybe_wrap(self, parts, before, after):
        plain = ''.join(p[1] if p[0] == 't' else '\0' for p in parts)
        line = before[before.rfind('\n') + 1:]
        original = '"' + ''.join(p[1] if p[0] == 't' else self.template(p) for p in parts) + '"'
        tail = before.rstrip()
        already = tail.endswith('tr(') or bool(re.search(r'\btrn\([^"\n]*$', line)) or bool(re.search(r'\btrn\([^"\n]*"(?:[^"\\\\]|\\\\.)*",\s*$', line))
        if already:
            self.keys.append(''.join(p[1] for p in parts if p[0] == 't') if all(p[0] == 't' for p in parts) else None)
            return original
        if not is_text(plain): return original
        stripped = line.lstrip()
        if stripped.startswith(('import ', 'package ', '@')) or ANNOTATION.search(before[-400:]): return original
        prev = before[:before.rfind('\n') + 1].rstrip().split('\n')[-1] if not stripped else ''
        if 'const val' in prev and prev.rstrip().endswith('='): return original
        if BEFORE_SKIP.search(line) or SKIP_CALL.search(line) or AFTER_SKIP.match(after): return original
        self.count += 1
        if all(p[0] == 't' for p in parts):
            return 'tr(' + original + ')'
        args = []; text = []
        for p in parts:
            if p[0] == 't': text.append(p[1])
            else:
                if p[1] not in args: args.append(p[1])
                text.append('{%d}' % args.index(p[1]))
        return 'tr("' + ''.join(text) + '", ' + ', '.join(args) + ')'

    @staticmethod
    def template(p):
        return '${' + p[1] + '}' if p[2] else '$' + p[1]


def files():
    for base in SOURCES:
        for f in sorted(glob.glob(os.path.join(ROOT, base, '**', '*.kt'), recursive=True)):
            if os.path.basename(f) not in SKIP_FILES: yield f


def wrap():
    total = 0
    for f in files():
        src = open(f, encoding='utf-8').read()
        lx = Lexer(src, f); new = lx.run()
        if lx.count and new != src:
            if IMPORT not in new:
                m = list(re.finditer(r'^import .*$', new, re.M))
                if m: new = new[:m[-1].end()] + '\n' + IMPORT + new[m[-1].end():]
                else:
                    p = re.search(r'^package .*$', new, re.M)
                    new = new[:p.end()] + '\n\n' + IMPORT + new[p.end():]
                new = sort_imports(new)
            open(f, 'w', encoding='utf-8').write(new)
            total += lx.count
            print('%4d  %s' % (lx.count, os.path.relpath(f, ROOT)))
    print(total, 'texts wrapped')


def sort_imports(src):
    return src


KEY = re.compile(r'\btr\(\s*"((?:[^"\\]|\\.)*)"')
KEYN = re.compile(r'\btrn\([^"\n]*?,\s*"((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"')


def unkotlin(s):
    out = []; i = 0
    while i < len(s):
        if s[i] == '\\':
            n = s[i + 1]
            if n == 'u': out.append(chr(int(s[i + 2:i + 6], 16))); i += 6; continue
            out.append({'n': '\n', 't': '\t', 'r': '\r'}.get(n, n)); i += 2
        else: out.append(s[i]); i += 1
    return ''.join(out)


def esc(s):
    return s.replace('\\', '\\\\').replace('\n', '\\n').replace('\t', '\\t')


def catalog():
    seen = {}
    for f in files():
        src = open(f, encoding='utf-8').read()
        for m in KEY.finditer(src):
            k = unkotlin(m.group(1))
            seen.setdefault(k, os.path.relpath(f, ROOT).split('/')[-1])
        for m in KEYN.finditer(src):
            for g in (1, 2): seen.setdefault(unkotlin(m.group(g)), '')
    # the trophy rules and "new for you" cards keep their English under "en" (assets/game/rules.json)
    import json
    def walk(o):
        if isinstance(o, dict):
            if isinstance(o.get('en'), str): seen.setdefault(o['en'], 'rules.json')
            for v in o.values(): walk(v)
        elif isinstance(o, list):
            for v in o: walk(v)
    walk(json.load(open(os.path.join(ROOT, 'app/src/main/assets/game/rules.json'), encoding='utf-8')))
    path = os.path.join(ROOT, 'tools/l10n/catalog.txt')
    with open(path, 'w', encoding='utf-8') as o:
        for k in seen: o.write(esc(k) + '\n')
    print(len(seen), 'texts in', os.path.relpath(path, ROOT))
    return seen


def check():
    """Says how complete each language file is, and what in it no longer matches a text in the app."""
    keys = set(catalog().keys())
    for f in sorted(glob.glob(os.path.join(ROOT, 'app/src/main/assets/lang/*.txt'))):
        have = set()
        for line in open(f, encoding='utf-8').read().split('\n'):
            if not line or line[0] == '#' or '\t' not in line: continue
            have.add(line.split('\t', 1)[0].replace('\\n', '\n').replace('\\t', '\t').replace('\\\\', '\\'))
        print('%s: %d of %d texts, %d no longer used' % (os.path.basename(f), len(have & keys), len(keys), len(have - keys)))


if __name__ == '__main__':
    {'wrap': wrap, 'catalog': catalog, 'check': check}[sys.argv[1]]()
