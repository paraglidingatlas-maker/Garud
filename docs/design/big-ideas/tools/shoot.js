// usage: node shoot.js <Name> <width> <height> [scale] [clip] [outName]
//   clip: "-" for the whole board, "x,y,w,h" for a rectangle, or "#id" for one element
// screenshots preview/<Name>.html into shots/<outName or Name>.png
const { chromium } = require('playwright');
const path = require('path');
(async () => {
  const [name, w, h, scale, clip, out] = process.argv.slice(2);
  const root = path.dirname(__dirname);
  const b = await chromium.launch();
  const p = await b.newPage({ viewport: { width: +w, height: +h }, deviceScaleFactor: +(scale || 1) });
  await p.goto('file://' + path.join(root, 'preview', name + '.html'));
  await p.waitForLoadState('networkidle').catch(() => {});
  await p.evaluate(() => document.fonts && document.fonts.ready);
  await p.waitForTimeout(500);
  const file = path.join(root, 'shots', (out || name) + '.png');
  if (clip && clip.startsWith('#')) {
    await p.locator(clip).screenshot({ path: file });
  } else {
    const o = { path: file };
    if (clip && clip !== '-') { const [x, y, cw, ch] = clip.split(',').map(Number); o.clip = { x, y, width: cw, height: ch }; }
    await p.screenshot(o);
  }
  const over = await p.evaluate(() => ({ sw: document.documentElement.scrollWidth, sh: document.documentElement.scrollHeight }));
  console.log('saved', file, '| page content', over.sw + 'x' + over.sh, '(must not exceed the board size)');
  await b.close();
})();
