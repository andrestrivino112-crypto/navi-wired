// Cliente SOAP del sistema externo simulado. Sin dependencias; solo leerRespuesta necesita DOMParser.
// Las reglas de validación son las mismas que aplican el servicio Java y los CHECK de PostgreSQL:
// backend/src/test/resources/cliente/validacion.json las fija para las tres capas.

export const NS = 'urn:naviwired:externo';
const SOAP_ENV = 'http://schemas.xmlsoap.org/soap/envelope/';
const CODIGO = /^[A-Za-z0-9._-]+$/;
const CORREO = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const TELEFONO = /^\+?[ ().-]*[0-9][0-9 ().-]*(?:(?:ext\.?|x) *[0-9]+)?$/i;

/** Devuelve '' si el valor es válido o el mensaje que debe ver la persona. */
export function validarCampo(campo, valor) {
  const v = (valor ?? '').trim();
  const obligatorio = (nombre, max) =>
    !v ? `${nombre} es obligatorio.` : v.length > max ? `${nombre} admite hasta ${max} caracteres.` : '';
  switch (campo) {
    case 'codigoExterno':
      return (
        obligatorio('El código externo', 40) ||
        (CODIGO.test(v) ? '' : 'El código externo solo admite letras, números, punto, guion y guion bajo.')
      );
    case 'nombre':
      return obligatorio('El nombre', 80);
    case 'apellido':
      return obligatorio('El apellido', 80);
    case 'correo':
      return obligatorio('El correo', 120) || (CORREO.test(v) ? '' : 'Escribe un correo como nombre@ejemplo.com.');
    case 'telefono':
      if (v.length > 20) return 'El teléfono admite hasta 20 caracteres.';
      return !v || TELEFONO.test(v) ? '' : 'Usa números y, si corresponde, una extensión con ext.';
    default:
      throw new Error('Campo desconocido: ' + campo);
  }
}

export function normalizarRegistro(r) {
  return {
    codigoExterno: (r.codigoExterno ?? '').trim(),
    nombre: (r.nombre ?? '').trim(),
    apellido: (r.apellido ?? '').trim(),
    correo: (r.correo ?? '').trim().toLowerCase(),
    telefono: (r.telefono ?? '').trim(),
  };
}

const NOMBRES = ['Ana', 'Luis', 'María', 'José', 'Carla', 'Pedro', 'Lucía', 'Mateo', 'Elena', 'Diego'];
const APELLIDOS = ['Paz', 'Mora', 'Vega', 'Ríos', 'Soto', 'León', 'Cruz', 'Nieto', 'Lara', 'Pino'];

/** Registro sintético número n (n >= 1). Siempre el mismo para el mismo n: reenviar es idempotente. */
export function generarRegistro(n) {
  const seis = String(n).padStart(6, '0');
  return {
    codigoExterno: 'EXT-' + seis,
    nombre: NOMBRES[n % 10],
    apellido: APELLIDOS[Math.floor(n / 10) % 10],
    correo: `usuario${seis}@externo.test`,
    telefono: '09' + String(n % 100000000).padStart(8, '0'),
  };
}

const escapar = (texto) =>
  String(texto)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&apos;');
const campo = (nombre, valor) => `<${nombre}>${escapar(valor)}</${nombre}>`;
const sobre = (cuerpo) =>
  `<?xml version="1.0" encoding="UTF-8"?><s:Envelope xmlns:s="${SOAP_ENV}"><s:Body>${cuerpo}</s:Body></s:Envelope>`;

export function sobreRegistrar(sistema, registros) {
  const filas = registros
    .map(
      (r) =>
        '<registro>' +
        campo('codigoExterno', r.codigoExterno) +
        campo('nombre', r.nombre) +
        campo('apellido', r.apellido) +
        campo('correo', r.correo) +
        (r.telefono ? campo('telefono', r.telefono) : '') +
        '</registro>',
    )
    .join('');
  return sobre(`<Registrar xmlns="${NS}">${campo('sistema', sistema)}${filas}</Registrar>`);
}

export function sobreConsultar(sistema, { codigoExterno, correo } = {}) {
  return sobre(
    `<Consultar xmlns="${NS}">${campo('sistema', sistema)}` +
      (codigoExterno?.trim() ? campo('codigoExterno', codigoExterno.trim()) : '') +
      (correo?.trim() ? campo('correo', correo.trim()) : '') +
      '</Consultar>',
  );
}

const hijos = (padre, nombre) =>
  [...padre.children].filter((e) => e.namespaceURI === NS && e.localName === nombre);
const texto = (padre, nombre) => hijos(padre, nombre)[0]?.textContent ?? '';
const entero = (padre, nombre) => Number(texto(padre, nombre));

/** Interpreta la respuesta SOAP: un Fault, un RegistrarResponse o un ConsultarResponse. */
export function leerRespuesta(xml, parser = new DOMParser()) {
  const doc = parser.parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length) throw new Error('La respuesta del servidor no es XML válido.');
  const fault = doc.getElementsByTagNameNS(SOAP_ENV, 'Fault')[0];
  if (fault) {
    const dato = (nombre) => fault.getElementsByTagName(nombre)[0]?.textContent ?? '';
    return {
      fault: {
        codigo: dato('faultcode').split(':').pop(),
        texto: dato('faultstring'),
        codigoDetalle: fault.getElementsByTagName('detail')[0]?.getElementsByTagName('codigo')[0]?.textContent ?? '',
      },
    };
  }
  const registrar = doc.getElementsByTagNameNS(NS, 'RegistrarResponse')[0];
  if (registrar)
    return {
      operacion: 'Registrar',
      recibidos: entero(registrar, 'recibidos'),
      insertados: entero(registrar, 'insertados'),
      duplicados: entero(registrar, 'duplicados'),
      rechazados: entero(registrar, 'rechazados'),
      rechazos: hijos(registrar, 'rechazo').map((r) => ({
        posicion: entero(r, 'posicion'),
        codigoExterno: texto(r, 'codigoExterno'),
        motivo: texto(r, 'motivo'),
      })),
    };
  const consultar = doc.getElementsByTagNameNS(NS, 'ConsultarResponse')[0];
  if (consultar)
    return {
      operacion: 'Consultar',
      total: entero(consultar, 'total'),
      registros: hijos(consultar, 'registro').map((r) => ({
        codigoExterno: texto(r, 'codigoExterno'),
        nombre: texto(r, 'nombre'),
        apellido: texto(r, 'apellido'),
        correo: texto(r, 'correo'),
        telefono: texto(r, 'telefono'),
      })),
    };
  throw new Error('La respuesta no corresponde a Consultar ni a Registrar.');
}

/** El servidor pidió esperar (503 con detalle OCUPADO). esperaMs viene de Retry-After. */
export class Ocupado extends Error {
  constructor(mensaje, esperaMs = 1000) {
    super(mensaje);
    this.name = 'Ocupado';
    this.esperaMs = esperaMs;
  }
}

async function conReintentos(accion, { intentosMax, esperar, senal, alReintentar }) {
  for (let intento = 1; ; intento++) {
    try {
      return await accion();
    } catch (error) {
      const reintentable = error instanceof Ocupado || error?.reintentable === true;
      if (!reintentable || intento >= intentosMax || senal?.aborted) throw error;
      alReintentar();
      await esperar(error instanceof Ocupado && error.esperaMs ? error.esperaMs : Math.min(250 * 2 ** (intento - 1), 4000));
    }
  }
}

/**
 * Envía los registros 1..total en lotes numerados de `tamano`, con como máximo `paralelo` lotes en vuelo.
 * enviarLote(numero, registros) debe devolver {insertados, duplicados, rechazados}.
 */
export async function cargaMasiva({
  total,
  tamano,
  paralelo,
  enviarLote,
  esperar,
  alProgresar = () => {},
  estaPausado = () => false,
  senal,
  intentosMax = 6,
}) {
  const lotesTotal = Math.ceil(total / tamano);
  const acumulado = { insertados: 0, duplicados: 0, rechazados: 0, lotes: 0, reintentos: 0 };
  let siguiente = 0;
  let detenido = false;
  const trabajador = async () => {
    for (;;) {
      while (estaPausado() && !senal?.aborted) await esperar(100);
      if (detenido || senal?.aborted || siguiente >= lotesTotal) return;
      const indice = siguiente++;
      const desde = indice * tamano + 1;
      const hasta = Math.min(total, desde + tamano - 1);
      const registros = [];
      for (let n = desde; n <= hasta; n++) registros.push(generarRegistro(n));
      let resultado;
      try {
        resultado = await conReintentos(() => enviarLote(indice + 1, registros), {
          intentosMax,
          esperar,
          senal,
          alReintentar: () => acumulado.reintentos++,
        });
      } catch (error) {
        detenido = true;
        throw error;
      }
      acumulado.insertados += resultado.insertados;
      acumulado.duplicados += resultado.duplicados;
      acumulado.rechazados += resultado.rechazados;
      acumulado.lotes++;
      alProgresar({ lotesHechos: acumulado.lotes, lotesTotal, ...acumulado });
    }
  };
  await Promise.all(Array.from({ length: Math.min(paralelo, lotesTotal) }, trabajador));
  return acumulado;
}
