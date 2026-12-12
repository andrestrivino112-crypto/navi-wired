// Comprobación en Chromium de lo que pide la rúbrica sobre el CRUD de Contactos:
// columna y filtro de origen (tabla relacionada), registros que llegan por SOAP,
// Guardar deshabilitado con errores y mensaje del back dentro de su campo.
const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const { chromium } = require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const fs = require('node:fs');
const path = require('node:path');
const assert = require('node:assert/strict');
const base = process.env.NAVI_URL;
const clave = process.env.NAVI_SOAP_KEY;
const out = path.resolve(__dirname, '../docs/evidencias');
if (!base || !clave) throw new Error('Ejecuta scripts/visual.py --contactos-only (define NAVI_URL y NAVI_SOAP_KEY).');
const ok = (text) => console.log('OK ' + text);
const errors = [];
const failures = [];

const sobre = (cuerpo) =>
  `<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:e="urn:naviwired:externo"><soapenv:Body>${cuerpo}</soapenv:Body></soapenv:Envelope>`;
const registro = (codigo, nombre, apellido, correo) =>
  `<e:registro><e:codigoExterno>${codigo}</e:codigoExterno><e:nombre>${nombre}</e:nombre><e:apellido>${apellido}</e:apellido><e:correo>${correo}</e:correo></e:registro>`;

(async () => {
  fs.mkdirSync(out, { recursive: true });
  const browser = await chromium.launch({
    headless: true,
    executablePath: process.env.CHROMIUM_PATH || '/usr/bin/chromium',
    args: ['--no-sandbox'],
  });
  const page = await browser.newPage({ viewport: { width: 1366, height: 900 }, reducedMotion: 'reduce' });
  page.on('pageerror', (e) => errors.push(e.message));
  page.on('response', (r) => {
    if (r.status() >= 400) failures.push({ status: r.status(), url: r.url() });
  });
  try {
    await page.goto(base);
    await page.locator('#register-tab').click();
    await page.locator('#auth-alias').fill('contactos_lain');
    await page.locator('#auth-form [name=correo]').fill('contactos_lain@prueba.local');
    await page.locator('#auth-password').fill('Clave-contactos-2026');
    assert.equal(await page.locator('#auth-submit').isDisabled(), true, 'Con la cédula sin comprobar, Crear cuenta debe estar deshabilitado');
    ok('Formulario de registro: el botón está deshabilitado mientras haya campos con error');
    await verificarCedulaDePrueba(page);
    await page.locator('#auth-submit').click();
    await page.locator('#window-chats').waitFor();

    // 1. Registro por SOAP: debe aparecer en el front principal con su origen.
    const respuesta = await page.evaluate(
      async ({ cuerpo, clave }) => {
        const r = await fetch('/api/soap/externo', {
          method: 'POST',
          headers: { 'Content-Type': 'text/xml; charset=utf-8', 'X-Api-Key': clave },
          body: cuerpo,
        });
        return { status: r.status, texto: await r.text() };
      },
      {
        clave,
        cuerpo: sobre(
          '<e:Registrar><e:sistema>SIM-TIENDA</e:sistema>' +
            registro('TIE-9001', 'Camila', 'Rojas', 'camila.rojas@tienda.test') +
            registro('TIE-9002', 'Diego', 'Mena', 'diego.mena@tienda.test') +
            '</e:Registrar>',
        ),
      },
    );
    assert.equal(respuesta.status, 200, respuesta.texto);
    assert.match(respuesta.texto, /<insertados>2<\/insertados>/);
    ok('SOAP Registrar insertó 2 clientes del sistema SIM-TIENDA');

    await page.locator('#nav-contactos').click();
    await page.locator('#contact-rows tr').first().waitFor();
    const cabecera = await page.locator('thead th').allTextContents();
    assert.ok(cabecera.includes('Origen'), 'La tabla debe tener la columna Origen: ' + cabecera);
    const filaSoap = page.locator('#contact-rows tr').filter({ hasText: 'camila.rojas@tienda.test' });
    await filaSoap.waitFor();
    assert.match(await filaSoap.locator('.contact-origin').innerText(), /Tienda en línea simulada.*TIE-9001/s);
    ok('El cliente registrado por SOAP aparece en Contactos con su origen y su código externo');

    // 2. Filtro por la tabla relacionada.
    const opciones = await page.locator('#contact-origin option').allTextContents();
    assert.ok(opciones.length >= 5, 'El filtro se alimenta del catálogo origen: ' + opciones);
    await page.locator('#contact-origin').selectOption('SIM-TIENDA');
    await page.waitForFunction(() => {
      const filas = [...document.querySelectorAll('#contact-rows tr')];
      return filas.length >= 2 && filas.every((f) => f.querySelector('.contact-origin')?.dataset.origen === 'SIM-TIENDA');
    });
    ok('El filtro Origen muestra solo clientes de SIM-TIENDA (JOIN con la tabla origen)');
    await page.screenshot({ path: path.join(out, 'contactos-origen.png') });
    await page.locator('#contact-origin').selectOption('');
    await page.locator('#contact-rows tr').first().waitFor();

    // 3. Guardar deshabilitado mientras haya errores.
    await page.locator('#new-contact').click();
    const guardar = page.locator('#contact-save');
    assert.equal(await guardar.isDisabled(), true, 'El formulario vacío no se puede guardar');
    ok('Nuevo contacto: Guardar está deshabilitado con el formulario vacío');
    const campo = (nombre) => page.locator(`#contact-form [name=${nombre}]`);
    await campo('nombre').fill('Rosa');
    await campo('apellido').fill('Lima');
    await campo('correo').fill('esto-no-es-un-correo');
    await campo('correo').blur();
    await page.getByText('Escribe un correo como nombre@ejemplo.com.').waitFor();
    assert.equal(await guardar.isDisabled(), true);
    ok('Correo inválido: aparece un solo mensaje bajo el campo y Guardar sigue deshabilitado');
    await campo('telefono').fill('abc');
    await campo('telefono').blur();
    await page.getByText(/Usa números, espacios, paréntesis o guiones/).waitFor();
    await campo('telefono').fill('');
    await campo('correo').fill('rosa.lima@prueba.local');
    await page.waitForFunction(() => !document.querySelector('#contact-save').disabled);
    ok('Al corregir todos los campos, Guardar se habilita');
    await page.screenshot({ path: path.join(out, 'contactos-validacion.png') });

    // 4. Errores que llegan del back dentro de su campo (400 por campo).
    await page.route('**/api/clientes', async (route) => {
      if (route.request().method() !== 'POST') return route.fallback();
      await route.fulfill({
        status: 400,
        contentType: 'application/json',
        body: JSON.stringify({
          mensaje: 'El nombre admite hasta 80 caracteres',
          errores: { nombre: 'El nombre admite hasta 80 caracteres', telefono: 'Revisa el teléfono desde el servidor' },
        }),
      });
    });
    await guardar.click();
    await page.getByText('Revisa el teléfono desde el servidor').waitFor();
    assert.ok(await campo('nombre').getAttribute('aria-invalid'), 'El campo nombre queda marcado');
    assert.equal(await guardar.isDisabled(), true, 'Con errores del servidor, Guardar queda deshabilitado');
    ok('Respuesta 400 con errores por campo: cada mensaje del back se muestra en su campo');
    await page.unroute('**/api/clientes');
    await campo('nombre').fill('Rosa M');
    await campo('telefono').fill('0991234567');
    await page.waitForFunction(() => !document.querySelector('#contact-save').disabled);

    // 5. Guardado real y UNIQUE traducido a 409 dentro del campo correo.
    await guardar.click();
    await page.locator('dialog').waitFor({ state: 'detached' });
    await page.locator('#contact-rows tr').filter({ hasText: 'rosa.lima@prueba.local' }).locator('.contact-origin').filter({ hasText: 'NAVI WIRED' }).waitFor();
    ok('Un contacto creado desde el front queda con origen NAVI');
    await page.locator('#new-contact').click();
    await campo('nombre').fill('Otra');
    await campo('apellido').fill('Persona');
    await campo('correo').fill('rosa.lima@prueba.local');
    await page.waitForFunction(() => !document.querySelector('#contact-save').disabled);
    await guardar.click();
    await page.getByText('Ya existe un cliente con ese correo').waitFor();
    assert.equal(await guardar.isDisabled(), true);
    await page.screenshot({ path: path.join(out, 'contactos-conflicto.png') });
    ok('Correo repetido (UNIQUE → 409): el mensaje queda en el campo correo');

    const graves = failures.filter((f) => !(f.status === 409 || f.status === 400) || !f.url.includes('/api/clientes'));
    assert.deepEqual(errors, [], 'Errores de JavaScript: ' + errors);
    assert.deepEqual(graves, [], 'Respuestas inesperadas: ' + JSON.stringify(graves));
    ok('Sin errores de consola ni respuestas inesperadas');
  } catch (error) {
    await page.screenshot({ path: path.join(out, 'contactos-error.png') }).catch(() => {});
    console.error(error);
    process.exitCode = 1;
  } finally {
    await browser.close();
  }
})();
