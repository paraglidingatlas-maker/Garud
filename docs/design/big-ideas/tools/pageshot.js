const { chromium } = require('playwright');
(async () => {
  const b = await chromium.launch();
  for (const [w, name] of [[1200, 'page-desktop'], [390, 'page-phone']]) {
    const p = await b.newPage({ viewport: { width: w, height: 900 }, deviceScaleFactor: 1 });
    await p.goto('file://' + __dirname + '/../page/index.html');
    await p.waitForLoadState('networkidle').catch(() => {});
    await p.waitForTimeout(600);
    await p.screenshot({ path: __dirname + '/../shots/' + name + '.png', fullPage: true });
    const d = await p.evaluate(() => ({ sw: document.documentElement.scrollWidth, sh: document.documentElement.scrollHeight }));
    console.log(name, d);
    await p.close();
  }
  await b.close();
})();
