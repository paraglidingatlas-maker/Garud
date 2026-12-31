#!/usr/bin/env python3
"""Wave 8, 8.6: builds a language file from numbered translations.

  merge.py <frozen catalog> <code> <file with "N|translation" lines>...

The number is the line of the English text in the frozen catalog. Leading and trailing spaces are made to match
the English, since texts are joined in the app. Writes app/src/main/assets/lang/<code>.txt (English, tab, translation).
"""
import os, re, sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))


def unesc(s): return s.replace('\\\\', '\0').replace('\\n', '\n').replace('\\t', '\t').replace('\0', '\\')
def esc(s): return s.replace('\\', '\\\\').replace('\n', '\\n').replace('\t', '\\t')


def holes(s):
    return sorted(set(re.findall(r'\{\w+\}', s))), re.findall(r'%[-+,0#]*\d*(?:\.\d+)?[a-zA-Z]', s)


def main():
    cat = [unesc(l) for l in open(sys.argv[1], encoding='utf-8').read().split('\n')]
    code = sys.argv[2]
    out = {}; bad = 0
    for f in sys.argv[3:]:
        for line in open(f, encoding='utf-8').read().split('\n'):
            if not line.strip(): continue
            n, t = line.split('|', 1)
            en = cat[int(n) - 1]; t = unesc(t)
            lead = en[:len(en) - len(en.lstrip(' \n'))]; trail = en[len(en.rstrip(' \n')):]
            t = lead + t.strip(' \n') + trail
            he, hf = holes(en); ht, htf = holes(t)
            if not set(ht) <= set(he) or hf != htf:
                print('placeholders differ at', n, repr(en), '->', repr(t)); bad += 1; continue
            if t != en: out[en] = t
    path = os.path.join(ROOT, 'app/src/main/assets/lang', code + '.txt')
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w', encoding='utf-8') as o:
        o.write('# Garud, language "%s". English text, a tab, the translation. \\n is a line break.\n' % code)
        o.write('# A text left out stays English. Keep {0}, {1} and %d-style marks; they may move.\n')
        for en, t in out.items(): o.write(esc(en) + '\t' + esc(t) + '\n')
    print(code, len(out), 'texts,', bad, 'refused')


if __name__ == '__main__':
    main()
