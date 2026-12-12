// Comprobación en Chromium del sistema externo simulado como aplicación aparte (su propio puerto):
// lee el WSDL, consulta, registra por SOAP y el registro aparece en el front de NAVI; muestra un SOAP Fault.
const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const navi = process.env.NAVI_URL;
const simulador = process.env.SIMULADOR_URL;
const clave = process.env.NAVI_SOAP_KEY;
const out = path.resolve(__dirname, '../docs/evidencias');
if (!navi || !simulador || !clave) throw new Error('Ejecuta scripts/visual.py --simulador-only (define NAVI_URL, SIMULADOR_URL y NAVI_SOAP_KEY).');
const ok = (text) => console.log('OK ' + text);
const errores = [];

(async () => {
  fs.mkdirSync(out, { recursive: true });
  assert.notEqual(new URL(navi).port, new URL(simulador).port, 'NAVI y el simulador deben tener puertos distintos');
  const browser = await chromium.launch({ headless: true, executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium', args: ['--no-sandbox'] });
  const context = await browser.newContext({ viewport: { width: 1366, height: 1000 }, reducedMotion: 'reduce' });
  const sim = await context.newPage();
  sim.on('pageerror', (e) => errores.push(e.message));
  try {
    await sim.goto(simulador);
    assert.match(await sim.title(), /Sistema externo simulado/);
    await sim.locator('#wsdl-estado').filter({ hasText: 'leído correctamente' }).waitFor();
    assert.match(await sim.locator('#wsdl-operaciones').innerText(), /Consultar.*Registrar|Registrar.*Consultar/);
    ok(`El simulador (puerto ${new URL(simulador).port}) lee el WSDL de NAVI y muestra sus operaciones`);

    // El simulador no comparte la sesión ni las rutas de NAVI.
    const noEsNavi = await sim.evaluate(async () => (await fetch('/api/clientes')).status);
    assert.equal(noEsNavi, 404);
    ok('El simulador no expone la API REST de NAVI (solo el contrato SOAP)');

    await sim.locator('#clave').fill(clave);
    await sim.locator('#sistema').selectOption('SIM-FACT');
    assert.equal(await sim.locator('#r-enviar').isDisabled(), true);
    await sim.locator('#r-codigoExterno').fill('FAC-7001');
    await sim.locator('#r-correo').fill('valeria.mora@factura.test');
    await sim.locator('#r-nombre').fill('Valeria');
    await sim.locator('#r-apellido').fill('Mora');
    await sim.waitForFunction(() => !document.querySelector('#r-enviar').disabled);
    await sim.locator('#r-enviar').click();
    await sim.locator('#r-resultado').filter({ hasText: 'FAC-7001 guardado en NAVI' }).waitFor();
    ok('Registrar: el registro del sistema externo se guardó en NAVI');

    await sim.locator('#c-codigoExterno').fill('FAC-7001');
    await sim.locator('#c-enviar').click();
    await sim.locator('#c-resultado').filter({ hasText: 'Valeria Mora' }).waitFor();
    ok('Consultar por código devuelve los datos reales guardados');

    // Dato inválido saltándose la validación de la pantalla: NAVI responde con un SOAP Fault.
    await sim.locator('#sin-validar').check();
    await sim.locator('#r-codigoExterno').fill('FAC-7002');
    await sim.locator('#r-correo').fill('esto-no-es-un-correo');
    await sim.locator('#r-nombre').fill('Pedro');
    await sim.locator('#r-apellido').fill('Salas');
    await sim.waitForFunction(() => !document.querySelector('#r-enviar').disabled);
    await sim.locator('#r-enviar').click();
    await sim.locator('#r-resultado').filter({ hasText: 'SOAP Fault (Client)' }).waitFor();
    assert.match(await sim.locator('#r-resultado').innerText(), /FAC-7002.*correo/s);
    await sim.screenshot({ path: path.join(out, 'simulador-fault.png'), fullPage: true });
    ok('Dato inválido: NAVI responde con un SOAP Fault (Client) que indica el registro y el campo');

    // El registro válido aparece en el front principal, en otro puerto, con su origen.
    const front = await context.newPage();
    front.on('pageerror', (e) => errores.push(e.message));
    await front.goto(navi);
    await front.locator('#register-tab').click();
    await front.locator('#auth-alias').fill('simulador_lain');
    await front.locator('#auth-form [name=correo]').fill('simulador_lain@prueba.local');
    await front.locator('#auth-password').fill('Clave-simulador-2026');
    await verificarCedulaDePrueba(front);
    await front.locator('#auth-submit').click();
    await front.locator('#window-chats').waitFor();
    await front.locator('#nav-contactos').click();
    const fila = front.locator('#contact-rows tr').filter({ hasText: 'valeria.mora@factura.test' });
    await fila.waitFor();
    assert.match(await fila.locator('.contact-origin').innerText(), /Facturación simulada.*FAC-7001/s);
    assert.equal(await front.locator('#contact-rows tr').filter({ hasText: 'esto-no-es-un-correo' }).count(), 0);
    await front.screenshot({ path: path.join(out, 'simulador-en-navi.png') });
    ok('El registro SOAP aparece en el front de NAVI con origen «Facturación simulada»; el inválido no se guardó');
    assert.deepEqual(errores, [], 'Errores de JavaScript: ' + errores);
  } catch (error) {
    await sim.screenshot({ path: path.join(out, 'simulador-error.png'), fullPage: true }).catch(() => {});
    console.error(error);
    process.exitCode = 1;
  } finally {
    await browser.close();
  }
})();
