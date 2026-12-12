const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const { execFileSync } = require('node:child_process');
const fs = require('node:fs'), path = require('node:path'), assert = require('node:assert/strict');
const base = process.env.NAVI_URL, out = path.resolve(__dirname, '../docs/evidencias');
if (!base || !process.env.DB_URL?.endsWith('/navi_visual')) throw new Error('Usa scripts/visual.py --benchmark-only con una base desechable.');
const checks = [], errors = [];
const ok = message => { checks.push(message); console.log('OK ' + message); };
const databaseSnapshot = () => execFileSync('psql', ['-d', 'navi_visual', '-Atc',
  'SELECT row_to_json(u)::text FROM usuario u ORDER BY id'], { encoding: 'utf8' });

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium', args: ['--no-sandbox'] });
  const page = await browser.newPage({ viewport: { width: 1366, height: 900 }, reducedMotion: 'reduce' });
  page.on('pageerror', error => errors.push(error.message));
  try {
    await page.goto(base); await page.locator('#register-tab').click();
    await page.locator('#auth-alias').fill('benchmark_browser');
    await page.locator('#auth-form [name=correo]').fill('benchmark_browser@test.local');
    await page.locator('#auth-password').fill('Clave-benchmark-2026');
    await verificarCedulaDePrueba(page);
    await page.locator('#auth-submit').click(); await page.locator('#window-chats').waitFor();
    execFileSync('psql', ['-d', 'navi_visual', '-v', 'ON_ERROR_STOP=1', '-c', `
      INSERT INTO usuario(alias,correo,password_hash,descripcion)
      SELECT 'bench_'||lpad(n::text,3,'0'),'bench'||n||'@test.local','fixture-no-login','Usuario de prueba '||n
      FROM generate_series(1,35) n;
    `], { stdio: 'ignore' });
    const before = databaseSnapshot();
    await page.locator('#nav-amigos').click(); await page.locator('#open-benchmark').click();
    await page.locator('#window-benchmark').waitFor();
    assert.equal(await page.locator('#benchmark-results').count(), 0);
    await page.locator('#benchmark-search').fill('a');
    assert.equal(await page.locator('#run-benchmark').isDisabled(), true);
    await page.locator('#benchmark-search').fill('');
    let requests = [];
    page.on('request', req => { if (req.url().includes('/api/benchmark/usuarios/')) requests.push(req.url()); });
    await page.locator('#run-benchmark').click();
    await page.locator('#benchmark-results').waitFor({ timeout: 90000 });
    assert.equal(requests.length, 80); // 30 medidas + 10 de calentamiento, para cada ruta.
    assert.equal(requests.filter(url => url.includes('/rest?')).length, 40);
    for (let i = 2; i < requests.length; i += 2) {
      assert.notEqual(new URL(requests[i]).pathname, new URL(requests[i - 2]).pathname);
    }
    const downloading = page.waitForEvent('download');
    await page.getByRole('button', { name: 'Descargar JSON', exact: true }).click();
    const download = await downloading;
    const file = path.join(out, 'benchmark-browser-measurements.json'); await download.saveAs(file);
    const report = JSON.parse(fs.readFileSync(file, 'utf8'));
    assert.equal(report.usuariosDevueltos, 20); assert.equal(report.totalUsuarios, 35);
    assert.equal(report.datosIguales, true); assert.equal(report.concurrencia, 1);
    const summary = page.locator('#benchmark-summary');
    const summaryText = await summary.textContent();
    if (Math.round(report.rest.medianaMs * 100) === Math.round(report.servlet.medianaMs * 100)) {
      assert.match(summaryText, /Empate a la precisión mostrada/);
    } else {
      assert.ok(summaryText.includes('Más rápido en esta prueba: ' + (report.rest.medianaMs < report.servlet.medianaMs ? 'API REST' : 'Servlet')));
      assert.match(summaryText, /menos tiempo de respuesta/);
      assert.match(summaryText, /Por qué pudo ocurrir/);
    }
    assert.ok(await summary.evaluate(el => Boolean(el.compareDocumentPosition(document.querySelector('.benchmark-grid')) & Node.DOCUMENT_POSITION_FOLLOWING)));
    ok('Resumen superior identifica la menor mediana y explica posibles motivos de esta ejecución');
    for (const kind of ['rest', 'servlet']) {
      const sorted = [...report.muestrasMs[kind]].sort((a, b) => a - b);
      assert.equal(sorted.length, 30); assert.ok(sorted.every(n => Number.isFinite(n) && n >= 0));
      assert.equal(report[kind].medianaMs, (sorted[14] + sorted[15]) / 2);
      assert.equal(report[kind].p95Ms, sorted[28]);
      assert.equal(report[kind].minimoMs, sorted[0]); assert.equal(report[kind].maximoMs, sorted[29]);
      assert.ok(Math.abs(report[kind].promedioMs - sorted.reduce((a, b) => a + b, 0) / 30) < 1e-9);
    }
    await page.screenshot({ path: path.join(out, 'benchmark-1366.png') });
    await page.locator('#window-benchmark').evaluate(el => { el.scrollTop = 0; });
    await page.screenshot({ path: path.join(out, 'benchmark-config-1366.png') });
    ok('Benchmark real: 80 peticiones alternadas, 60 muestras medidas, estadísticas y exportación verificadas');

    await page.locator('.benchmark-details summary').click();
    for (const [width, height] of [[390, 844], [320, 568], [683, 384]]) {
      await page.setViewportSize({ width, height });
      const layout = await page.evaluate(() => {
        const panel = document.querySelector('#window-benchmark');
        return { root: document.documentElement.scrollWidth <= innerWidth,
          panel: panel.scrollWidth <= panel.clientWidth + 1, scrollable: panel.scrollHeight > panel.clientHeight,
          links: document.querySelectorAll('.app-bar nav > a').length };
      });
      assert.ok(layout.root && layout.panel && layout.scrollable, JSON.stringify({ width, height, layout }));
      assert.equal(layout.links, 6);
      await page.locator('#window-benchmark').evaluate(el => { el.scrollTop = 0; });
      await page.screenshot({ path: path.join(out, `benchmark-${width}.png`) });
    }
    ok('Estética Copland y scroll independiente: 390, 320 y 683 px sin desbordamiento ni otra barra de navegación');
    await page.setViewportSize({ width: 1366, height: 900 });

    // Cancelación mientras una respuesta sigue en vuelo: no publicar estadísticas parciales.
    await page.route('**/api/benchmark/usuarios/**', async route => {
      await new Promise(resolve => setTimeout(resolve, 450));
      try { await route.continue(); } catch { /* Petición abortada al cancelar. */ }
    });
    await page.locator('#run-benchmark').click();
    await page.getByRole('button', { name: 'Cancelar', exact: true }).click();
    await page.getByText('Medición cancelada. No se guardaron resultados parciales.').waitFor();
    assert.equal(await page.locator('#benchmark-results').count(), 0);
    await page.unroute('**/api/benchmark/usuarios/**');
    ok('Cancelar interrumpe la medición y descarta resultados parciales');

    await page.route('**/api/benchmark/usuarios/rest?**', route => route.fulfill({ status: 503,
      contentType: 'application/json', body: JSON.stringify({ mensaje: 'Servidor de prueba no disponible' }) }));
    await page.locator('#run-benchmark').click();
    await page.getByRole('alert').filter({ hasText: 'Servidor de prueba no disponible' }).waitFor();
    assert.equal(await page.locator('#benchmark-results').count(), 0);
    await page.unroute('**/api/benchmark/usuarios/rest?**');
    ok('Errores HTTP detienen la prueba sin inventar tiempos de éxito');

    await page.route('**/api/benchmark/usuarios/rest?**', async route => {
      const response = await route.fetch(), data = await response.json();
      data.total += 1; await route.fulfill({ response, json: data });
    });
    await page.locator('#run-benchmark').click();
    await page.getByRole('alert').filter({ hasText: 'Los usuarios cambiaron durante la prueba' }).waitFor();
    assert.equal(await page.locator('#benchmark-results').count(), 0);
    await page.unroute('**/api/benchmark/usuarios/rest?**');
    ok('Respuestas diferentes invalidan el benchmark');

    await page.locator('#benchmark-search').fill('sin_coincidencias');
    await page.locator('#benchmark-samples').selectOption('10');
    await page.locator('#run-benchmark').click();
    await page.locator('#benchmark-results').waitFor({ timeout: 90000 });
    await page.getByText('La consulta devolvió una lista vacía.', { exact: false }).waitFor();
    assert.match(await page.locator('.benchmark-context').textContent(), /0 usuarios por respuesta/);
    ok('Colección vacía: medición real con aviso, sin crear usuarios para rellenar resultados');

    // Cambiar de apartado durante una respuesta en vuelo aborta el trabajo pendiente.
    await page.route('**/api/benchmark/usuarios/**', async route => {
      await new Promise(resolve => setTimeout(resolve, 450));
      try { await route.continue(); } catch { /* Limpieza al desmontar el apartado. */ }
    });
    await page.locator('#run-benchmark').click();
    await page.locator('#nav-amigos').click();
    await page.locator('#open-benchmark').click();
    await page.locator('#window-benchmark').waitFor();
    assert.equal(await page.locator('#benchmark-results').count(), 0);
    assert.equal(await page.locator('#run-benchmark').isEnabled(), true);
    await page.unroute('**/api/benchmark/usuarios/**');
    ok('Navegar fuera del benchmark cancela peticiones pendientes y permite volver a medir');

    await page.locator('#benchmark-samples').selectOption('10');
    await page.locator('#benchmark-size').selectOption('5');
    await page.locator('#benchmark-search').fill('@bench_00');
    await page.locator('#run-benchmark').click();
    await page.locator('#benchmark-results').waitFor({ timeout: 90000 });
    assert.match(await page.locator('.benchmark-context').textContent(), /5 usuarios por respuesta.*9 coincidencias/);
    assert.equal(databaseSnapshot(), before);
    assert.deepEqual(errors, []);
    ok('Filtro y tamaño llegan a SQL; ninguna cuenta se modifica; sin errores JavaScript');
    fs.writeFileSync(path.join(out, 'benchmark-browser-results.json'), JSON.stringify({ checks, errors, metrics: {
      rest: report.rest, servlet: report.servlet }, entorno: 'Chromium + proxy frontend + Spring Boot + PostgreSQL desechable' }, null, 2));
  } finally { await browser.close(); }
})().catch(error => { console.error(error); process.exit(1); });
