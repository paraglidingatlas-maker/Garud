"""Builds the owner's page from docs/STRATEGY.md: python3 tools/strategy_page.py <out.html> (needs: pip install markdown).
Then republish it to the same artifact (slug in CLAUDE.md) so his link stays the same."""
import markdown, re, sys, pathlib
src = (pathlib.Path(__file__).parent.parent / "docs" / "STRATEGY.md").read_text()
src = re.sub(r"^Last updated: ([^.]*\.).*?\n\n", r"Last updated: \1\n\n", src, count=1, flags=re.S | re.M)
src = re.sub(r"`docs/[A-Z_]+\.md`", "the full list", src)
body = markdown.markdown(src, extensions=["tables"])
body = body.replace("<h1>", '<p class="eyebrow">Garud</p><h1>', 1)
def chips(m):
    t = m.group(1); c = "part"
    if t.startswith("Done"): c = "ok"
    elif t.startswith("Next") or t.startswith("In work"): c = "next"
    elif t.startswith("Needs"): c = "wait"
    first, _, rest = t.partition(";")
    return '<td><span class="chip %s">%s</span>%s</td>' % (c, first, (" " + rest.strip()) if rest else "")
body = re.sub(r"<td>((?:Done|Next|In work|To do|Open|Needs)[^<]*)</td>", chips, body)
body = body.replace("<table>", '<div class="tw"><table>').replace("</table>", "</table></div>")
css = """
:root{ /* layout: one reading column; step tables stack into cards on a phone */
--bg:#f3f5f8;--card:#fff;--ink:#16202c;--muted:#5a6878;--line:#d5dce5;--accent:#d9541a;
--ok:#1f7a4d;--okbg:#dff3e7;--part:#51606f;--partbg:#e4e9ef;--next:#fff;--nextbg:#d9541a;--wait:#8a5a00;--waitbg:#fbeccb;
--display:"Archivo","Arial Narrow",Arial,sans-serif;--body:"Source Sans 3","Segoe UI",Helvetica,Arial,sans-serif}
@media (prefers-color-scheme:dark){:root:not([data-theme="light"]){color-scheme:dark;
--bg:#0f1620;--card:#18222f;--ink:#e8edf3;--muted:#9aa8b8;--line:#2c3a4b;--accent:#ff8246;
--ok:#7fd9a8;--okbg:#173a29;--part:#b8c4d1;--partbg:#2a3645;--next:#1a0d05;--nextbg:#ff8246;--wait:#f1c66a;--waitbg:#3d2f0e}}
:root[data-theme="dark"]{color-scheme:dark;
--bg:#0f1620;--card:#18222f;--ink:#e8edf3;--muted:#9aa8b8;--line:#2c3a4b;--accent:#ff8246;
--ok:#7fd9a8;--okbg:#173a29;--part:#b8c4d1;--partbg:#2a3645;--next:#1a0d05;--nextbg:#ff8246;--wait:#f1c66a;--waitbg:#3d2f0e}
*{box-sizing:border-box}html{-webkit-text-size-adjust:100%}
body{margin:0;background:var(--bg);color:var(--ink);font:17px/1.55 var(--body)}
main{max-width:46rem;margin:0 auto;padding:2rem 1.1rem 4rem}
.eyebrow{font:700 .8rem/1 var(--display);letter-spacing:.08em;text-transform:uppercase;color:var(--accent);margin:0 0 .6rem}
h1{font:800 2.4rem/1.05 var(--display);margin:0 0 .6rem;text-wrap:balance}
h1+p{color:var(--muted)}
h2{font:800 1.4rem/1.15 var(--display);margin:2.4rem 0 .7rem;padding-top:1rem;border-top:3px solid var(--ink);text-wrap:balance}
p{margin:.7rem 0}ul,ol{padding-left:1.25rem;margin:.6rem 0}li{margin:.4rem 0}a{color:var(--accent)}
.tw{overflow-x:auto;margin:1rem 0;background:var(--card);border:1px solid var(--line);border-radius:12px}
table{border-collapse:collapse;width:100%;font-size:.95rem}
th{font:700 .78rem/1.2 var(--display);letter-spacing:.05em;text-transform:uppercase;color:var(--muted);text-align:left}
th,td{padding:.6rem .8rem;border-bottom:1px solid var(--line);vertical-align:top}tr:last-child td{border-bottom:0}
.chip{display:inline-block;font:700 .72rem/1 var(--display);letter-spacing:.04em;text-transform:uppercase;padding:.3rem .5rem;border-radius:999px;white-space:nowrap}
.ok{color:var(--ok);background:var(--okbg)}.part{color:var(--part);background:var(--partbg)}.next{color:var(--next);background:var(--nextbg)}.wait{color:var(--wait);background:var(--waitbg)}
@media (max-width:640px){h1{font-size:2rem}body{font-size:16px}thead{display:none}tr{display:block;padding:.7rem .8rem;border-bottom:1px solid var(--line)}tr:last-child{border-bottom:0}td{display:block;padding:.12rem 0;border:0}
td:first-child{display:inline-block;font:800 .9rem/1 var(--display);color:var(--accent);margin-right:.4rem}td:nth-child(2){display:inline}}
"""
html = """<!DOCTYPE html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>Garud strategy overview</title>
<meta name="claude:search" content="The standing strategy overview for Garud, a flight companion app for paraglider pilots. It states the aim, where the app stands, the numbered steps for closing the feature gaps with their state, the owner's own steps, standing decisions and a change log. A plain reading page with status tables, updated as work goes on.">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Archivo:wght@700;800&family=Source+Sans+3:wght@400;600;700&display=swap">
<style>%s</style></head><body><main>
%s
</main></body></html>""" % (css, body)
pathlib.Path(sys.argv[1]).write_text(html)
