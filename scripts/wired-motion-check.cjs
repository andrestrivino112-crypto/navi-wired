const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const base = process.env.NAVI_URL;
if (!base) throw new Error('Ejecuta scripts/visual.py --motion-only con PostgreSQL aislado.');
const out = path.resolve(__dirname, '../docs/evidencias');
const checks = [], errors = [], failures = [], expectedFailures = [];
const ok = text => { checks.push(text); console.log('OK ' + text); };
const wait = (page, fn) => page.waitForFunction(fn, null, { timeout: 15000 });
const frames = page => page.evaluate(() => ({
  title: getComputedStyle(document.querySelector('.window-titlebar'), '::before').backgroundPosition,
  orbit: getComputedStyle(document.querySelector('.wired-orbit-outer')).transform,
  tab: getComputedStyle(document.querySelector('nav a.active'), '::after').transform,
  running: document.getAnimations().filter(animation => animation.playState === 'running').length,
}));

(async () => {
  const browser = await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH || '/usr/bin/chromium',args:['--no-sandbox']});
  const context = await browser.newContext({viewport:{width:1366,height:768},reducedMotion:'no-preference',recordVideo:{dir:path.join(out,'.motion-video'),size:{width:1366,height:768}}});
  const page = await context.newPage(), video = page.video();
  page.on('pageerror', error => errors.push(error.message));
  page.on('response', response => {
    if (response.status() < 400) return;
    const item = {status:response.status(),url:response.url()};
    if (response.headers()['x-navi-test'] === 'logout-rejected') expectedFailures.push(item);
    else failures.push(item);
  });
  let passed = false;
  try {
    await page.goto(base);
    await page.locator('#register-tab').click();
    await page.locator('#auth-alias').fill('motion_lain');
    await page.locator('#auth-form [name=correo]').fill('motion_lain@prueba.local');
    await page.locator('#auth-password').fill('Clave-motion-2026');
    await verificarCedulaDePrueba(page);
    await page.locator('#auth-submit').click();
    await page.locator('.window-titlebar .logout-button').waitFor();
    await page.waitForTimeout(1000);
    const before = await frames(page);
    await page.waitForTimeout(350);
    const after = await frames(page);
    assert.ok(before.running >= 6, JSON.stringify(before));
    for (const key of ['title','orbit','tab']) assert.notEqual(before[key],after[key], 'Movimiento real: ' + key);
    const continuous = await page.evaluate(async () => {
      const orbit = document.querySelector('.wired-orbit-outer'), samples = [];
      for (let i=0;i<8;i++) {
        await new Promise(requestAnimationFrame);
        samples.push(getComputedStyle(orbit).transform);
      }
      return {distinctFrames:new Set(samples).size,easing:getComputedStyle(orbit).animationTimingFunction};
    });
    assert.equal(continuous.easing,'linear'); assert.ok(continuous.distinctFrames >= 4,JSON.stringify(continuous));
    await page.screenshot({path:path.join(out,'y2k-escritorio.png')});
    ok('Barrido, órbita y pestaña cambian de fotograma; interpolación continua entre frames de Chromium');

    for (const [section, selector] of [['amigos','#people-search'],['muro','#post-form'],['echo','#window-chat']]) {
      await page.locator('#nav-' + section).click();
      await page.locator(selector).waitFor();
      const entry = await page.locator('.view-container').evaluate(node => ({name:getComputedStyle(node).animationName,timing:getComputedStyle(node).animationTimingFunction}));
      assert.equal(entry.name,'wired-window-open');
      assert.match(entry.timing,/cubic-bezier/);
      await page.waitForTimeout(1100);
    }
    await page.locator('#nav-amigos').click(); await page.locator('#people-search').waitFor();
    const search = page.locator('.discover-panel button[type="submit"]');
    await search.hover();
    assert.equal(await search.evaluate(node => getComputedStyle(node,'::after').animationName),'wired-button-scan');
    ok('Aperturas con interpolación continua al cambiar de sección y reflejos activos en botones');

    await page.route('**/api/auth/logout', route => route.fulfill({status:503,contentType:'application/json',headers:{'X-Navi-Test':'logout-rejected'},body:JSON.stringify({mensaje:'Prueba controlada: no se pudo cerrar la sesión.'})}));
    await page.locator('.window-titlebar .logout-button').click();
    await page.locator('.logout-error').filter({hasText:'Prueba controlada'}).waitFor();
    assert.equal(await page.locator('.window-titlebar .logout-button').isEnabled(),true);
    assert.ok((await (await page.request.get(base + '/api/auth/sesion')).json()).usuario);
    await page.locator('.logout-error').getByRole('button',{name:'Entendido'}).click();
    await page.unroute('**/api/auth/logout');
    ok('Un error simulado de logout mantiene la sesión y permite reintentar');

    await page.locator('#nav-ajustes').click(); await page.locator('#pref-motion').uncheck();
    await page.locator('#preferences-form .primary').click();
    await page.locator('.notice').filter({hasText:'Preferencias guardadas'}).waitFor();
    await wait(page, () => document.body.dataset.motion === 'false' && document.getAnimations().length === 0);
    await page.reload(); await page.locator('#pref-motion').waitFor();
    assert.equal(await page.locator('#pref-motion').isChecked(),false);
    await wait(page, () => document.body.dataset.motion === 'false' && document.getAnimations().length === 0);
    const stopped = await frames(page); await page.waitForTimeout(250);
    assert.deepEqual(await frames(page),stopped);
    await page.locator('#pref-motion').check(); await page.locator('#preferences-form .primary').click();
    await wait(page, () => document.body.dataset.motion === 'true' && document.getAnimations().length > 0);
    await page.emulateMedia({reducedMotion:'reduce'});
    await wait(page, () => document.getAnimations().length === 0);
    await page.emulateMedia({reducedMotion:'no-preference'});
    await wait(page, () => document.getAnimations().filter(a => a.playState === 'running').length >= 6);
    ok('Preferencia persistente desactiva todos los efectos; movimiento reducido también los detiene');

    await page.setViewportSize({width:390,height:844});
    await page.locator('#nav-chats').click(); await page.locator('#window-chats').waitFor();
    await page.waitForTimeout(1000);
    const button = page.locator('.window-titlebar .logout-button');
    const box = await button.boundingBox();
    assert.ok(box.height >= 44 && box.x >= 0 && box.x + box.width <= 390 && box.y >= 0 && box.y + box.height < 844);
    await page.screenshot({path:path.join(out,'y2k-movil.png')});
    await button.click(); await page.locator('#login-screen').waitFor();
    assert.equal((await (await page.request.get(base + '/api/auth/sesion')).json()).usuario,null);
    await page.locator('#auth-form [name=correo]').fill('motion_lain@prueba.local');
    await page.locator('#auth-password').fill('Clave-motion-2026'); await page.locator('#auth-submit').click();
    await page.locator('.window-titlebar .logout-button').waitFor();
    ok('Cerrar sesión desde Chats en celular invalida la sesión real; se puede volver a entrar');
    assert.deepEqual(errors,[]); assert.deepEqual(failures,[]); assert.equal(expectedFailures.length,1);
    fs.writeFileSync(path.join(out,'y2k-results.json'),JSON.stringify({resultado:'APROBADO',comprobaciones:checks,fotogramas:{before,after},erroresJavaScript:errors,fallosInesperados:failures,errorSimuladoDeLogout:expectedFailures,video:'y2k-animaciones.webm',entorno:'Chromium real; PostgreSQL aislado y desechable; no usa cuentas personales'},null,2));
    passed = true;
  } catch (error) {
    await page.screenshot({path:path.join(out,'fallo-y2k.png')}).catch(()=>{});
    throw error;
  } finally {
    await context.close();
    if (passed) fs.renameSync(await video.path(),path.join(out,'y2k-animaciones.webm'));
    await browser.close();
  }
})().catch(error=>{console.error(error);process.exitCode=1;});
