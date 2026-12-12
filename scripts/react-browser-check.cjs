const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const base = process.env.NAVI_URL;
const out = path.resolve(__dirname, '../docs/evidencias');
if (!base) throw new Error('Ejecuta scripts/visual.py para usar PostgreSQL aislado.');
const checks = [], consoleErrors = [], failedResponses = [], layouts = [];
function ok(message) { checks.push(message); console.log('OK ' + message); }
const wait = async (page, test, arg) => page.waitForFunction(test, arg, { timeout: 15000 });
async function register(page, alias) {
  await page.goto(base, { waitUntil: 'networkidle' });
  await page.locator('#register-tab').click();
  await page.locator('#auth-alias').fill(alias);
  await page.locator('#auth-form [name=correo]').fill(alias + '@react.local');
  await page.locator('#auth-password').fill('Clave-react-2026');
  await page.locator('#password-toggle').click();
  assert.equal(await page.locator('#auth-password').getAttribute('type'), 'text');
  await page.locator('#password-toggle').click();
  await verificarCedulaDePrueba(page);
  await page.locator('#auth-submit').click();
  await page.locator('#window-chats').waitFor();
}
async function fixture(page) {
  return Buffer.from(await page.evaluate(() => {
    const c = document.createElement('canvas'); c.width = 200; c.height = 120;
    const context = c.getContext('2d'); context.fillStyle = '#145b91'; context.fillRect(0, 0, 200, 120);
    context.fillStyle = '#90eeef'; context.beginPath(); context.arc(100, 60, 36, 0, Math.PI * 2); context.fill();
    return c.toDataURL('image/png').split(',')[1];
  }), 'base64');
}
async function seedEcho(page) {
  await page.evaluate(async () => {
    const session = await (await fetch('/api/auth/sesion')).json();
    for (let i = 0; i < 8; i++) {
      const response = await fetch('/api/chat', { method: 'POST', headers: { 'Content-Type': 'application/json', 'X-CSRF-Token': session.csrf }, body: JSON.stringify({ contenido: `Mensaje de lectura ${i}. ` + 'Una línea larga para comprobar el desplazamiento sin recortar el editor. '.repeat(15) }) });
      if (!response.ok) throw new Error('No se pudo preparar historial aislado');
    }
  });
}
async function formatting(page) {
  const code = 'class Demo {\n  public static void main(String[] args) {}\n}';
  const content = '## Ejemplo seguro\n\nUn texto con **énfasis** y `JDBC`.\n\n- Primer punto\n- Segundo punto\n\n1. Preparar\n2. Ejecutar\n\n```java\n' + code + '\n```\n\n<img src=x onerror="window.injected=true">';
  await page.route('**/api/chat', route => route.fulfill({status:200,contentType:'application/json',body:JSON.stringify({modo:'reglas',modelo:'',memoria:{},mensajes:[{id:99001,rol:'assistant',contenido:content,proveedor:'reglas',aviso:'',creadoEn:'2026-11-17T12:00:00Z'}]})}));
  await page.locator('#nav-echo').click();
  await page.locator('.message-text h3').filter({hasText:'Ejemplo seguro'}).waitFor();
  assert.equal(await page.locator('.message-text strong').textContent(),'énfasis');
  assert.equal(await page.locator('.message-text ul li').count(),2);
  assert.equal(await page.locator('.message-text ol li').count(),2);
  assert.equal(await page.locator('.message-text img').count(),0);
  assert.equal(await page.evaluate(()=>window.injected),undefined);
  await page.getByRole('button',{name:'Copiar código',exact:true}).click();
  assert.equal(await page.evaluate(()=>navigator.clipboard.readText()),code);
  await page.screenshot({path:path.join(out,'react-formato-seguro.png')});
  await page.unroute('**/api/chat');
  fs.writeFileSync(path.join(out,'react-format-results.json'),JSON.stringify({resultado:'APROBADO',interfaz:'React',origen:'Fixture controlado de formato; no es una respuesta atribuida a Ollama',comprobaciones:['Títulos, listas, negritas y código','HTML de usuario inerte','Copia real de código al portapapeles']},null,2));
  ok('Formato React: HTML inerte, listas y copia real de código con fixture controlado');
}
async function layout(page, hasFriend = true) {
  await seedEcho(page);
  const sizes = [[1366,613],[1280,720],[1920,1080],[1024,768],[768,1024],[390,844],[320,568],[844,390],[683,384],[390,420]];
  for (const [width, height] of sizes) {
    await page.setViewportSize({ width, height });
    if (hasFriend) {
      await page.locator('#nav-chats').click();
      await page.locator('.chat-row').filter({ hasText: '@react_bruno' }).click();
      await page.locator('#dm-text').waitFor();
      const bounds = await page.evaluate(() => {
        const h = document.querySelector('#dm-history').getBoundingClientRect(), f = document.querySelector('#dm-form').getBoundingClientRect(), nav = document.querySelector('.app-bar').getBoundingClientRect(), logout = document.querySelector('.window-titlebar .logout-button').getBoundingClientRect();
        return { history: h.height, composerBottom: f.bottom, navTop: nav.top, rootWidth: document.documentElement.scrollWidth, rootHeight: document.documentElement.scrollHeight, logout: {top:logout.top,bottom:logout.bottom,left:logout.left,right:logout.right,height:logout.height} };
      });
      assert.ok(bounds.history >= 60, 'Lectura de chat: ' + JSON.stringify({width,height,...bounds}));
      assert.ok(bounds.composerBottom <= (width <= 720 ? bounds.navTop : height) + 1);
      assert.ok(bounds.rootWidth <= width && bounds.rootHeight <= height);
      assert.ok(bounds.logout.height >= 44 && bounds.logout.left >= 0 && bounds.logout.right <= width && bounds.logout.top >= 0 && bounds.logout.bottom <= height, 'Cerrar sesión siempre visible: ' + JSON.stringify(bounds.logout));
    }
    await page.locator('#nav-echo').click();
    await page.locator('#chat-history .message').first().waitFor();
    const metrics = await page.evaluate(() => {
      const history = document.querySelector('#chat-history'), editor = document.querySelector('#chat-text'), nav = document.querySelector('.app-bar').getBoundingClientRect();
      return { historyHeight: history.clientHeight, historyScroll: history.scrollHeight, editorBottom: editor.getBoundingClientRect().bottom, font: parseFloat(getComputedStyle(editor).fontSize), navTop: nav.top, navBottom: nav.bottom, rootWidth: document.documentElement.scrollWidth, rootHeight: document.documentElement.scrollHeight, navCount: document.querySelectorAll('nav[aria-label="Navegación principal"]').length };
    });
    assert.ok(metrics.historyHeight >= 65, JSON.stringify({width,height,...metrics}));
    assert.ok(metrics.historyScroll > metrics.historyHeight);
    assert.ok(metrics.rootWidth <= width && metrics.rootHeight <= height);
    assert.equal(metrics.navCount, 1); assert.equal(metrics.font, 16);
    if (width <= 720) { assert.ok(metrics.navBottom <= height + 1); assert.ok(metrics.editorBottom <= metrics.navTop); } else assert.equal(metrics.navTop, 0);
    await page.locator('#chat-history').evaluate(node => { node.scrollTop = 0; node.focus(); });
    await page.keyboard.press('End');
    await wait(page, () => document.querySelector('#chat-history').scrollTop > 0);
    layouts.push({width,height,...metrics,resultado:'APROBADO'});
    if ((width === 390 && [844,420].includes(height)) || (width === 1366 && height === 613)) await page.screenshot({ path: path.join(out, `react-lectura-${width}x${height}.png`) });
    console.log(`OK React, navegación única y lectura ${width}×${height}`);
  }
  fs.writeFileSync(path.join(out,'layout-results.json'), JSON.stringify({resultado:'APROBADO',interfaz:'React',comprobaciones:layouts},null,2));
}

(async () => {
  const browser = await chromium.launch({ headless: true, executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium', args: ['--no-sandbox','--use-fake-device-for-media-stream','--use-fake-ui-for-media-stream','--autoplay-policy=no-user-gesture-required'] });
  const ca = await browser.newContext({viewport:{width:1366,height:768},reducedMotion:'reduce',permissions:['microphone','clipboard-read','clipboard-write']});
  const cb = await browser.newContext({viewport:{width:1366,height:768},reducedMotion:'reduce'});
  const a = await ca.newPage(), b = await cb.newPage();
  for (const page of [a,b]) {
    page.on('pageerror', e => consoleErrors.push(e.message));
    page.on('console', e => { if (e.type() === 'error') consoleErrors.push(e.text()); });
    page.on('response', response => { if (response.status() >= 400) failedResponses.push({status:response.status(),url:response.url()}); });
  }
  try {
    if (process.env.NAVI_BOT_ONLY === '1') {
      await a.goto(base);
      await a.locator('#auth-form [name=correo]').fill('react_alba@react.local');
      await a.locator('#auth-password').fill('Clave-react-2026');
      await a.locator('#auth-submit').click(); await a.locator('#nav-echo').click();
      await a.locator('#chat-text').fill('Hola de nuevo'); await a.locator('#chat-form').getByRole('button',{name:'Enviar'}).click();
      await a.locator('.message-warning').filter({hasText:'Ollama no está disponible'}).waitFor();
      assert.deepEqual(consoleErrors,[]); assert.deepEqual(failedResponses,[]);
      fs.writeFileSync(path.join(out,'browser-fallback-results.json'),JSON.stringify({resultado:'APROBADO',interfaz:'React',prueba:'Alternativa visible de Ollama',consola:consoleErrors,red:failedResponses},null,2));
      ok('React muestra el aviso cuando Ollama no está disponible'); return;
    }
    await register(a,'react_alba');
    assert.equal(await a.locator('nav[aria-label="Navegación principal"] a').count(),6);
    await a.locator('#nav-amigos').click();
    await a.getByRole('heading',{name:'La red empieza contigo.'}).waitFor();
    await a.getByRole('button',{name:'Copiar mi alias'}).click();
    assert.equal(await a.evaluate(() => navigator.clipboard.readText()),'@react_alba');
    ok('Cuenta única: explicación clara, alias copiable y ninguna persona inventada');
    if (process.env.NAVI_FORMAT_ONLY === '1') { await formatting(a); assert.deepEqual(consoleErrors,[]); assert.deepEqual(failedResponses,[]); return; }
    if (process.env.NAVI_LAYOUT_ONLY === '1') { await layout(a,false); return; }
    await register(b,'react_bruno');
    await a.locator('#nav-chats').click(); await a.locator('#nav-amigos').click();
    const person = a.locator('.person-card').filter({hasText:'@react_bruno'});
    await person.getByRole('button',{name:'Enviar solicitud'}).click();
    await person.locator('.request-state').filter({hasText:'Solicitud enviada'}).waitFor();
    assert.equal(await person.getByRole('button',{name:'Enviar solicitud'}).count(),0);
    await a.screenshot({path:path.join(out,'react-amigos-1366.png')});
    await b.locator('#nav-amigos').click();
    await b.locator('.request-card').filter({hasText:'@react_alba'}).getByRole('button',{name:'Aceptar',exact:true}).click();
    await person.getByRole('button',{name:'Abrir chat'}).waitFor();
    ok('Descubrimiento sin escribir alias: enviar solicitud, estado visible y aceptar desde otra cuenta');
    await a.locator('#people-search').fill('runo'); await person.getByRole('button',{name:'Abrir chat'}).waitFor();
    await a.locator('#people-search').fill('inexistente'); await a.getByRole('heading',{name:'No encontramos ese alias.'}).waitFor();
    await a.locator('#people-search').fill(''); await person.getByRole('button',{name:'Abrir chat'}).click();
    await b.locator('#nav-chats').click(); await b.locator('.chat-row').filter({hasText:'@react_alba'}).click();
    await a.locator('#dm-text').fill('Hola desde el chat de React.'); await a.locator('#dm-send').click();
    await b.locator('.dm-message > p').filter({hasText:'Hola desde el chat de React.'}).waitFor();
    await a.locator('.dm-message').filter({hasText:'Hola desde el chat de React.'}).getByRole('button',{name:'Editar'}).click();
    await a.locator('#dm-text').fill('Mensaje privado editado con React.'); await a.locator('#dm-send').click();
    await b.locator('.dm-message > p').filter({hasText:'Mensaje privado editado con React.'}).waitFor();
    await a.locator('#nav-amigos').click(); await b.locator('#dm-text').fill('Te espero en Chats.'); await b.locator('#dm-send').click();
    await a.locator('#nav-chats .nav-count').waitFor(); await a.locator('#nav-chats').click();
    await a.locator('.chat-row').filter({hasText:'@react_bruno'}).click();
    await a.locator('.dm-message > p').filter({hasText:'Te espero en Chats.'}).waitFor();
    await a.locator('#nav-chats .nav-count').waitFor({state:'detached'});
    ok('Sección Chats: abrir conversación aceptada, enviar/editar, recibir y confirmar lectura');
    const png = await fixture(a);
    await a.locator('#dm-photo').setInputFiles({name:'foto.png',mimeType:'image/png',buffer:png});
    await a.getByRole('button',{name:'Descartar',exact:true}).click();
    assert.equal(await a.locator('#dm-attachment').count(),0);
    await a.locator('#dm-photo').setInputFiles({name:'foto.png',mimeType:'image/png',buffer:png});
    await a.locator('#send-attachment').click(); await b.locator('.message-photo img').waitFor();
    await wait(b,()=>document.querySelector('.message-photo img').naturalWidth > 0);
    await b.getByRole('button',{name:'Ampliar foto'}).click(); await b.locator('dialog').waitFor();
    await b.keyboard.press('Escape'); await b.locator('dialog').waitFor({state:'detached'});
    await a.locator('#record-voice').click(); await a.locator('#dm-recording strong').filter({hasText:'Grabando tu voz'}).waitFor();
    await a.waitForTimeout(1500); await a.locator('#stop-recording').click();
    await a.locator('#dm-preview audio').waitFor(); await a.screenshot({path:path.join(out,'react-voz-previa.png')});
    await a.locator('#send-attachment').click(); await b.locator('.voice-message audio').waitFor();
    await wait(b,()=>document.querySelector('.voice-message audio').readyState >= 1);
    await b.locator('.voice-message audio').evaluate(node=>{node.dataset.identity='preserved';return node.play();});
    await wait(b,()=>document.querySelector('.voice-message audio').currentTime > .1);
    await b.waitForTimeout(3500); assert.equal(await b.locator('.voice-message audio').getAttribute('data-identity'),'preserved');
    await a.screenshot({path:path.join(out,'react-chats-1366.png')});
    await a.setViewportSize({width:390,height:844}); await a.screenshot({path:path.join(out,'react-chats-movil.png')});
    await a.getByRole('button',{name:'Volver a mis chats'}).click(); await a.locator('.chat-list-pane').waitFor({state:'visible'});
    await a.screenshot({path:path.join(out,'react-lista-chats-movil.png')});
    await a.locator('#nav-amigos').click(); await a.locator('#people-search').waitFor(); await a.locator('.person-card').filter({hasText:'@react_bruno'}).waitFor(); await a.screenshot({path:path.join(out,'react-amigos-movil.png')});
    ok('Foto con vista previa y ampliación; MediaRecorder real, AAC y reproductor estable entre actualizaciones');
    await a.setViewportSize({width:1366,height:768}); await a.locator('#nav-contactos').click(); await a.locator('#new-contact').click();
    for(const [key,value] of Object.entries({nombre:'María',apellido:'Pérez',correo:'maria@react.local',telefono:'3001234567'})) await a.locator(`#contact-form [name=${key}]`).fill(value);
    await a.locator('#contact-save').click(); await a.locator('dialog').waitFor({state:'detached'});
    await a.getByRole('button',{name:'Ver María',exact:true}).click(); await a.locator('#contact-edit').click(); await a.locator('#contact-form [name=nombre]').fill('María José'); await a.locator('#contact-save').click();
    await a.locator('#contact-rows').filter({hasText:'María José'}).waitFor();
    await a.locator('#nav-muro').click(); await a.locator('#post-text').fill('Una señal desde React.'); await a.locator('#post-form .primary').click();
    await a.locator('.post').filter({hasText:'Una señal desde React.'}).getByRole('button',{name:'Editar',exact:true}).click(); await a.locator('#post-text').fill('Señal actualizada.'); await a.locator('#post-form .primary').click(); await a.locator('.post > p').filter({hasText:'Señal actualizada.'}).waitFor();
    const postA = a.locator('.post').filter({hasText:'Señal actualizada.'});
    await postA.getByRole('button',{name:'Me gusta: 0',exact:true}).click();
    await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    await a.reload(); await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    assert.equal(await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).getAttribute('aria-pressed'),'true');
    await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).click();
    await postA.getByRole('button',{name:'Me gusta: 0',exact:true}).waitFor();
    await postA.getByRole('button',{name:'No me gusta: 0',exact:true}).click();
    await postA.getByRole('button',{name:'No me gusta: 1',exact:true}).waitFor();
    await b.locator('#nav-muro').click();
    const postB = b.locator('.post').filter({hasText:'Señal actualizada.'});
    await postB.getByRole('button',{name:'Me gusta: 0',exact:true}).click();
    await postB.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    await a.getByRole('button',{name:'Actualizar',exact:true}).click();
    await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    assert.equal(await postA.getByRole('button',{name:'No me gusta: 1',exact:true}).getAttribute('aria-pressed'),'true');
    await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).click();
    await postA.getByRole('button',{name:'Me gusta: 2',exact:true}).waitFor();
    await postA.getByRole('button',{name:'No me gusta: 0',exact:true}).waitFor();
    await b.getByRole('button',{name:'Actualizar',exact:true}).click();
    await postB.getByRole('button',{name:'Me gusta: 2',exact:true}).click();
    await postB.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    await a.getByRole('button',{name:'Actualizar',exact:true}).click();
    await postA.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
    await a.screenshot({path:path.join(out,'muro-reacciones-1366.png')});
    await a.setViewportSize({width:320,height:568});
    await postA.scrollIntoViewIfNeeded();
    assert.equal(await a.evaluate(()=>document.documentElement.scrollWidth),320);
    await a.screenshot({path:path.join(out,'muro-reacciones-movil.png')});
    await a.setViewportSize({width:1366,height:768});
    ok('Muro: like/dislike entre dos cuentas, cambio, retirada, contadores personales y persistencia al recargar; móvil de 320 px');
    await a.locator('#nav-ajustes').click(); await a.locator('#profile-description').fill('Mi perfil en la Wired con React.'); await a.locator('#profile-form .primary').click();
    await a.locator('#avatar-file').setInputFiles({name:'avatar.png',mimeType:'image/png',buffer:png}); await a.locator('.notice').filter({hasText:'Imagen guardada'}).waitFor();
    await a.locator('#banner-file').setInputFiles({name:'banner.png',mimeType:'image/png',buffer:png}); await a.locator('.profile-banner img').waitFor();
    await a.locator('#pref-motion').uncheck(); await a.locator('#pref-accent').selectOption('cian'); await a.locator('#preferences-form .primary').click(); await a.locator('.notice').filter({hasText:'Preferencias guardadas'}).waitFor();
    await a.reload(); await a.locator('.profile-banner img').waitFor(); assert.equal(await a.locator('#pref-motion').isChecked(),false); assert.equal(await a.locator('#pref-accent').inputValue(),'cian');
    assert.equal(await a.evaluate(()=>localStorage.length),0);
    ok('React conserva el CRUD, publicaciones, avatar/banner y preferencias después de recargar');
    await a.locator('#nav-echo').click();
    for(const text of ['Me llamo Alba.','¿Cómo me llamo?']) { await a.locator('#chat-text').fill(text); await a.locator('#chat-form .primary').click(); await wait(a,()=>!document.querySelector('#chat-text').readOnly); }
    assert.equal(await a.locator('.echo-history .message').count(),4);
    await a.locator('.memory-panel summary').click(); await a.locator('.memory-panel dd').filter({hasText:'Alba'}).waitFor();
    ok('Echo permanece separado del chat entre personas y conserva su memoria');
    await a.locator('#nav-chats').click(); await a.locator('.chat-row').filter({hasText:'@react_bruno'}).click();
    await a.evaluate(async()=>{ const session=await(await fetch('/api/auth/sesion')).json(), id=location.hash.split('/').at(-1); for(let i=0;i<52;i++){const r=await fetch(`/api/conversaciones/${id}/mensajes`,{method:'POST',headers:{'Content-Type':'application/json','X-CSRF-Token':session.csrf},body:JSON.stringify({contenido:`Historial de prueba ${i}.`})});if(!r.ok)throw new Error('Fixture de historial');} });
    await a.reload(); await a.getByRole('button',{name:'Cargar mensajes anteriores'}).click();
    await a.locator('.dm-message > p').filter({hasText:'Mensaje privado editado con React.'}).waitFor();
    assert.ok(await a.locator('#dm-messages .dm-message').count()>50);
    ok('La conversación y sus adjuntos persisten; se pueden cargar más de 50 mensajes');
    await b.close(); await layout(a);
    await a.setViewportSize({width:390,height:844}); await a.locator('.window-titlebar').getByRole('button',{name:'Cerrar sesión',exact:true}).click(); await a.locator('#login-screen').waitFor();
    await a.locator('#auth-form [name=correo]').fill('react_alba@react.local'); await a.locator('#auth-password').fill('Clave-react-2026'); await a.locator('#auth-submit').click(); await a.locator('#window-chats').waitFor(); await a.locator('.chat-row').filter({hasText:'@react_bruno'}).click();
    await a.getByRole('button',{name:'Cargar mensajes anteriores'}).click(); await a.locator('.voice-message audio').waitFor();
    ok('Cerrar sesión y volver a entrar conserva amigos, historial, fotos y notas de voz');
    assert.deepEqual(consoleErrors,[]); assert.deepEqual(failedResponses,[]);
    fs.writeFileSync(path.join(out,'browser-results.json'),JSON.stringify({resultado:'APROBADO',interfaz:'React 19.3.1 + Vite 8.3.8',comprobaciones:checks,consola:consoleErrors,red:failedResponses,grabacion:'MediaRecorder real con micrófono sintético de Chromium; conversión AAC y reproducción reales'},null,2));
  } catch(error) { await a.screenshot({path:path.join(out,'fallo-react.png')}).catch(()=>{}); console.error(JSON.stringify({consoleErrors,failedResponses})); throw error; }
  finally { await browser.close(); }
})().catch(error=>{ console.error(error); process.exitCode=1; });
