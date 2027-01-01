const { chromium } = require('playwright');
const fs = require('fs');
const b64 = f => fs.readFileSync(f).toString('base64');
const F = '/home/user/Garud/app/src/main/res/font/';
const R = JSON.parse(fs.readFileSync('reach.json'));
const V = process.argv[2];
const LIGHT = V === 'paper';
const html = `<html><head><link rel="stylesheet" href="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.css">
<style>
@font-face{font-family:IT;font-weight:800;src:url(data:font/ttf;base64,${b64(F + 'inter_tight_bold.ttf')})}
@font-face{font-family:IT;font-weight:600;src:url(data:font/ttf;base64,${b64(F + 'inter_tight_medium.ttf')})}
html,body{margin:0;height:100%;width:100%;font-family:IT;background:#0e1115}
#m{position:absolute;inset:0}
.t{position:absolute;background:${LIGHT ? 'rgba(255,255,255,.92)' : 'rgba(14,17,21,.86)'};border:1px solid ${LIGHT ? 'rgba(0,0,0,.08)' : 'rgba(255,255,255,.08)'};border-radius:20px;color:${LIGHT ? '#14171b' : '#f4f5f2'};padding:12px 16px}
.k{font-size:11px;font-weight:600;color:#8d96a1;letter-spacing:.09em}
.v{font-size:30px;font-weight:800;line-height:1.1;font-variant-numeric:tabular-nums;letter-spacing:-.01em}
.u{font-size:13px;font-weight:600;color:#8d96a1;margin-left:4px}
#climb{top:56px;left:14px}#climb .v{font-size:46px}#climb .v b{color:${LIGHT ? '#2e7d32' : '#cfe98a'};font-weight:800}
#wind{top:56px;right:14px;text-align:right}
#bot{left:14px;right:14px;bottom:16px;display:flex;align-items:center;gap:18px;padding:14px 18px}
#bot .sep{width:1px;align-self:stretch;background:rgba(255,255,255,.1)}
#bot .say{margin-left:auto;text-align:right;font-size:14px;font-weight:600;color:${LIGHT ? '#4a5058' : '#cfd4da'};line-height:1.25}
#bot .say b{display:block;font-size:20px;color:${LIGHT ? '#2e7d32' : '#cfe98a'};font-weight:800}
.lz{position:absolute;transform:translate(-50%,-50%);width:16px;height:16px;border-radius:50%;background:${LIGHT ? '#2e7d32' : '#cfe98a'};border:3px solid ${LIGHT ? '#fff' : '#0e1115'};box-shadow:0 0 0 1.5px ${LIGHT ? '#2e7d32' : '#cfe98a'}}
#me{position:absolute;transform:translate(-50%,-50%)}
.lab{position:absolute;transform:translate(-50%,-50%);font-size:11px;font-weight:600;letter-spacing:.1em;color:${LIGHT ? '#14171b' : '#e6ecd6'};white-space:nowrap;text-shadow:${LIGHT ? 'none' : '0 1px 4px rgba(0,0,0,.9)'}}
</style></head><body><div id="m"></div>
<div class="lz" id="l1"></div><div class="lz" id="l2"></div>
<div class="lab" id="edge">EDGE OF YOUR GLIDE</div>
<div id="me"><svg width="54" height="54" viewBox="0 0 44 44"><path d="M22 5 L32 35 L22 28 L12 35 Z" fill="${LIGHT ? '#ff5f00' : '#ffffff'}" stroke="${LIGHT ? '#ffffff' : '#0e1115'}" stroke-width="2.5" stroke-linejoin="round" transform="rotate(150 22 22)"/></svg></div>
<div class="t" id="climb"><div class="k">CLIMB</div><span class="v"><b>+2.4</b></span><span class="u">m/s</span></div>
<div class="t" id="wind"><div class="k">WIND</div><span class="v" style="font-size:24px">14</span><span class="u">km/h WNW</span></div>
<div class="t" id="bot"><div><div class="k">ALTITUDE</div><span class="v">2 180</span><span class="u">m</span></div><div class="sep"></div><div><div class="k">OVER GROUND</div><span class="v">1 010</span><span class="u">m</span></div><div class="say"><b>2</b>landing fields<br>in your glide</div></div>
<script src="https://unpkg.com/maplibre-gl@4.7.1/dist/maplibre-gl.js"></script></body></html>`;
(async () => {
  const b = await chromium.launch({ args: ['--use-gl=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const p = await b.newPage({ viewport: { width: 412, height: 892 }, deviceScaleFactor: 3 });
  p.on('pageerror', e => console.log('ERR', e.message));
  await p.setContent(html, { waitUntil: 'networkidle' });
  await p.evaluate(async ({ R, img, V }) => {
    const P = V === 'night' ? { land: '#20252b', wood: '#26322b', water: '#1c4468', road: '#59616b', roadBig: '#8a8f76', text: '#eef0ea', halo: 'rgba(14,17,21,0.9)', sh: '#000000', hi: '#7f8a93' } : V === 'paper' ? { land: '#f3f1ec', wood: '#e3e9dc', water: '#c6dcec', road: '#ffffff', roadBig: '#e9e2cf', text: '#2a2f36', halo: 'rgba(255,255,255,0.9)', sh: '#6e7680', hi: '#ffffff' } : { land: '#ece7da', wood: '#c3d6b0', water: '#9cc7e6', road: '#ffffff', roadBig: '#f3e2ae', text: '#2a2f36', halo: 'rgba(255,255,255,0.85)', sh: '#38463f', hi: '#ffffff' };
    const st = await (await fetch('https://tiles.openfreemap.org/styles/liberty')).json();
    st.layers = st.layers.filter(l => !(l.type === 'symbol' && !/label_(city|town)/.test(l.id)) && !/building|aeroway|boundary|rail|casing|tunnel|natural_earth|path|track|service/.test(l.id));
    for (const l of st.layers) {
      if (l.type === 'background') l.paint = { 'background-color': P.land };
      if (l.type === 'fill') { const w = /wood|forest|park|landcover|grass/.test(l.id), wa = /water/.test(l.id); l.paint = { 'fill-color': wa ? P.water : w ? P.wood : P.land, 'fill-opacity': wa ? 1 : w ? 1 : 0 }; }
      if (l.type === 'line') { const wa = /water/.test(l.id), big = /motorway|trunk|primary|secondary/.test(l.id); l.paint = { 'line-color': wa ? P.water : big ? P.roadBig : P.road, 'line-width': wa ? 2.5 : big ? 3.5 : 1.6 }; }
      if (l.type === 'symbol') { l.paint = { 'text-color': P.text, 'text-halo-color': P.halo, 'text-halo-width': 1.4 }; l.layout = Object.assign({}, l.layout, { 'text-size': 13, 'text-font': ['Noto Sans Regular'], 'text-letter-spacing': 0.04 }); delete l.layout['icon-image']; }
    }
    const map = new maplibregl.Map({ container: 'm', style: st, center: [7.850, 46.690], zoom: 10.75, bearing: 0, attributionControl: false, pixelRatio: 3 });
    await new Promise(r => map.on('load', r));
    map.addSource('dem', { type: 'raster-dem', tiles: ['https://s3.amazonaws.com/elevation-tiles-prod/terrarium/{z}/{x}/{y}.png'], encoding: 'terrarium', tileSize: 256, maxzoom: 13 });
    const firstLine = map.getStyle().layers.find(l => l.type === 'line').id;
    const firstSym = map.getStyle().layers.find(l => l.type === 'symbol').id;
    map.addLayer({ id: 'hills', type: 'hillshade', source: 'dem', paint: { 'hillshade-exaggeration': 0.75, 'hillshade-shadow-color': P.sh, 'hillshade-highlight-color': P.hi, 'hillshade-accent-color': P.sh } }, firstSym);
    map.addSource('reach', { type: 'image', url: img, coordinates: R.coords });
    map.addLayer({ id: 'reach', type: 'raster', source: 'reach', paint: { 'raster-fade-duration': 0, 'raster-resampling': 'linear' } }, firstSym);
    await new Promise(r => { const t = () => (map.loaded() && map.areTilesLoaded()) ? r() : setTimeout(t, 300); t(); });
    await new Promise(r => setTimeout(r, 4000));
    const put = (id, ll) => { const q = map.project(ll); const e = document.getElementById(id); e.style.left = q.x + 'px'; e.style.top = q.y + 'px'; };
    put('me', R.pilot); put('l1', [7.842, 46.684]); put('l2', [7.872, 46.690]); put('edge', [7.853, 46.7675]);
  }, { R, img: 'data:image/png;base64,' + b64('o_' + V + '.png'), V });
  await p.screenshot({ path: 'v_' + V + '.png' });
  await b.close(); console.log('ok');
})();
