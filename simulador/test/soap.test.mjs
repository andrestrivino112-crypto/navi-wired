import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import {
  validarCampo,
  normalizarRegistro,
  generarRegistro,
  sobreRegistrar,
  sobreConsultar,
  cargaMasiva,
  Ocupado,
} from '../public/soap.js';

const CAMPOS = ['codigoExterno', 'nombre', 'apellido', 'correo', 'telefono'];
const fixture = JSON.parse(
  readFileSync(new URL('../../backend/src/test/resources/cliente/validacion.json', import.meta.url), 'utf8'),
);
const cedeElTurno = () => new Promise((r) => setImmediate(r));
const exitoso = (registros) => ({ insertados: registros.length, duplicados: 0, rechazados: 0 });

test('validarCampo coincide con el fixture que también lee el servicio Java', () => {
  assert.ok(fixture.length >= 30);
  for (const caso of fixture) {
    const mensaje = validarCampo(caso.campo, caso.valor);
    const etiqueta = `${caso.campo} ${JSON.stringify(caso.valor.slice(0, 30))} (${caso.valor.length})`;
    if (caso.valido) assert.equal(mensaje, '', `debía aceptar ${etiqueta}: ${mensaje}`);
    else assert.notEqual(mensaje, '', `debía rechazar ${etiqueta}`);
  }
});

test('normalizarRegistro recorta, pasa el correo a minúsculas y completa el teléfono', () => {
  assert.deepEqual(
    normalizarRegistro({ codigoExterno: ' EXT-1 ', nombre: ' María ', apellido: 'Pérez', correo: '  A@B.CO ' }),
    { codigoExterno: 'EXT-1', nombre: 'María', apellido: 'Pérez', correo: 'a@b.co', telefono: '' },
  );
});

test('generarRegistro es determinista y produce 200 000 registros únicos y válidos', () => {
  assert.equal(generarRegistro(1).codigoExterno, 'EXT-000001');
  assert.equal(generarRegistro(200000).codigoExterno, 'EXT-200000');
  assert.deepEqual(generarRegistro(777), generarRegistro(777));
  const codigos = new Set(), correos = new Set();
  for (let n = 1; n <= 200000; n++) {
    const r = generarRegistro(n);
    codigos.add(r.codigoExterno);
    correos.add(r.correo);
    if (n % 997 === 0 || n < 50)
      for (const campo of CAMPOS) assert.equal(validarCampo(campo, r[campo]), '', `${campo} de ${n}: ${r[campo]}`);
  }
  assert.equal(codigos.size, 200000);
  assert.equal(correos.size, 200000);
});

test('los sobres escapan XML y conservan acentos y emoji', () => {
  const registro = { codigoExterno: 'EXT-1', nombre: 'Zoë <&> "O\'Neil" 😀', apellido: 'Paz', correo: 'z@x.co', telefono: '' };
  const xml = sobreRegistrar('SIM-FACT', [registro]);
  for (const trozo of ['&amp;', '&lt;', '&gt;', '&quot;', '&apos;', 'Zoë', '😀', 'urn:naviwired:externo', '<sistema>SIM-FACT</sistema>'])
    assert.ok(xml.includes(trozo), trozo);
  assert.ok(!xml.includes('<&>'), 'el nombre no debe quedar sin escapar');
  assert.equal((xml.match(/<registro>/g) || []).length, 1);
  const consulta = sobreConsultar('SIM-FACT', { correo: 'a@x.co', codigoExterno: '' });
  assert.ok(consulta.includes('<correo>a@x.co</correo>'));
  assert.ok(!consulta.includes('<codigoExterno>'));
});

test('cargaMasiva envía 100 lotes de 2000 con como máximo 2 en vuelo y suma 200 000', async () => {
  let enVuelo = 0, maximo = 0, llamadas = 0;
  const numeros = [];
  let progresos = 0, ultimo;
  const resultado = await cargaMasiva({
    total: 200000, tamano: 2000, paralelo: 2,
    enviarLote: async (numero, registros) => {
      llamadas++; numeros.push(numero);
      assert.equal(registros.length, 2000);
      assert.equal(registros[0].codigoExterno, 'EXT-' + String((numero - 1) * 2000 + 1).padStart(6, '0'));
      enVuelo++; maximo = Math.max(maximo, enVuelo);
      await cedeElTurno();
      enVuelo--;
      return exitoso(registros);
    },
    esperar: async () => {},
    alProgresar: (p) => { progresos++; ultimo = p; },
  });
  assert.equal(llamadas, 100);
  assert.equal(new Set(numeros).size, 100);
  assert.ok(maximo <= 2 && maximo >= 1, 'máximo en vuelo ' + maximo);
  assert.equal(resultado.insertados, 200000);
  assert.equal(resultado.lotes, 100);
  assert.equal(progresos, 100);
  assert.equal(ultimo.lotesHechos, 100);
  assert.equal(ultimo.lotesTotal, 100);
});

test('cargaMasiva reintenta un lote ocupado sin duplicarlo ni perderlo', async () => {
  const esperas = [];
  let intentosLote2 = 0;
  const resultado = await cargaMasiva({
    total: 6000, tamano: 2000, paralelo: 1,
    enviarLote: async (numero, registros) => {
      if (numero === 2 && ++intentosLote2 === 1) throw new Ocupado('ocupado', 1000);
      return exitoso(registros);
    },
    esperar: async (ms) => { esperas.push(ms); },
  });
  assert.equal(intentosLote2, 2);
  assert.equal(resultado.reintentos, 1);
  assert.equal(resultado.insertados, 6000);
  assert.deepEqual(esperas, [1000], 'usa la espera que indica el servidor');
});

test('las esperas crecen con cada reintento hasta 4 segundos', async () => {
  const esperas = [];
  let intentos = 0;
  await cargaMasiva({
    total: 2000, tamano: 2000, paralelo: 1, intentosMax: 8,
    enviarLote: async (numero, registros) => {
      if (++intentos < 7) { const e = new Error('red'); e.reintentable = true; throw e; }
      return exitoso(registros);
    },
    esperar: async (ms) => { esperas.push(ms); },
  });
  assert.deepEqual(esperas, [250, 500, 1000, 2000, 4000, 4000]);
});

test('al agotar los reintentos lanza el último error', async () => {
  let llamadas = 0;
  await assert.rejects(
    cargaMasiva({
      total: 2000, tamano: 2000, paralelo: 1, intentosMax: 3,
      enviarLote: async () => { llamadas++; throw new Ocupado('sigue ocupado', 10); },
      esperar: async () => {},
    }),
    /sigue ocupado/,
  );
  assert.equal(llamadas, 3);
});

test('un error que no es reintentable se propaga de inmediato', async () => {
  let llamadas = 0;
  await assert.rejects(
    cargaMasiva({
      total: 4000, tamano: 2000, paralelo: 1,
      enviarLote: async () => { llamadas++; throw new Error('Fault del servidor'); },
      esperar: async () => {},
    }),
    /Fault del servidor/,
  );
  assert.equal(llamadas, 1);
});

test('cargaMasiva se detiene al abortar y devuelve lo enviado', async () => {
  const control = new AbortController();
  let llamadas = 0;
  const resultado = await cargaMasiva({
    total: 200000, tamano: 2000, paralelo: 1, senal: control.signal,
    enviarLote: async (n, registros) => { llamadas++; return exitoso(registros); },
    esperar: async () => {},
    alProgresar: (p) => { if (p.lotesHechos === 3) control.abort(); },
  });
  assert.equal(llamadas, 3);
  assert.equal(resultado.insertados, 6000);
});

test('cargaMasiva no inicia lotes mientras esté en pausa', async () => {
  let pausado = true, llamadas = 0, esperasEnPausa = 0;
  const resultado = await cargaMasiva({
    total: 4000, tamano: 2000, paralelo: 2,
    estaPausado: () => pausado,
    enviarLote: async (n, registros) => { llamadas++; return exitoso(registros); },
    esperar: async () => { esperasEnPausa++; assert.equal(llamadas, 0, 'sin lotes durante la pausa'); if (esperasEnPausa === 3) pausado = false; },
  });
  assert.ok(esperasEnPausa >= 3, 'esperó durante la pausa');
  assert.equal(llamadas, 2);
  assert.equal(resultado.insertados, 4000);
});
