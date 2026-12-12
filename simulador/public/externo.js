import {
  NS,
  validarCampo,
  normalizarRegistro,
  sobreRegistrar,
  sobreConsultar,
  leerRespuesta,
  cargaMasiva,
  Ocupado,
} from './soap.js';

const $ = (id) => document.getElementById(id);
const SERVICIO = '/api/soap/externo';
const esperar = (ms) => new Promise((resolver) => setTimeout(resolver, ms));
const formato = new Intl.NumberFormat('es-EC');
const registros = (n) => `${formato.format(n)} ${n === 1 ? 'registro' : 'registros'}`;

/* ---------- Llamadas SOAP y bitácora ---------- */

const bitacora = $('bitacora');
function anotar(operacion, enviado, estado, recibido, ms) {
  const item = document.createElement('li');
  const detalle = document.createElement('details');
  const resumen = document.createElement('summary');
  const hora = new Date().toLocaleTimeString('es-EC', { hour12: false });
  resumen.textContent = `${hora} · ${operacion} · HTTP ${estado} · ${ms} ms`;
  if (estado >= 400) resumen.className = 'fallo';
  detalle.append(resumen);
  for (const [titulo, contenido] of [['Enviado', enviado], ['Recibido', recibido]]) {
    const caja = document.createElement('pre');
    caja.textContent = `${titulo} (${formato.format(contenido.length)} caracteres)\n` +
      (contenido.length > 1500 ? contenido.slice(0, 1500) + '\n… recortado' : contenido);
    detalle.append(caja);
  }
  item.append(detalle);
  bitacora.prepend(item);
  while (bitacora.children.length > 50) bitacora.lastElementChild.remove();
}

async function llamar(operacion, cuerpo) {
  const clave = $('clave').value;
  if (!clave) throw new Error('Escribe la clave del sistema externo.');
  if (/[^\x20-\x7e]/.test(clave)) throw new Error('La clave solo admite caracteres ASCII.');
  const inicio = performance.now();
  let respuesta, texto;
  try {
    respuesta = await fetch(SERVICIO, {
      method: 'POST',
      headers: {
        'Content-Type': 'text/xml; charset=utf-8',
        SOAPAction: `"${NS}:${operacion}"`,
        'X-Api-Key': clave,
      },
      body: cuerpo,
    });
    texto = await respuesta.text();
  } catch {
    const error = new Error('No hay conexión con NAVI. Comprueba que el servidor esté encendido.');
    error.reintentable = true;
    throw error;
  }
  anotar(operacion, cuerpo, respuesta.status, texto, Math.round(performance.now() - inicio));
  let datos;
  try {
    datos = leerRespuesta(texto);
  } catch {
    throw new Error(`Respuesta inesperada de NAVI (HTTP ${respuesta.status}).`);
  }
  if (datos.fault) {
    if (respuesta.status === 503 || datos.fault.codigoDetalle === 'OCUPADO')
      throw new Ocupado(datos.fault.texto, (Number(respuesta.headers.get('Retry-After')) || 1) * 1000);
    const error = new Error(datos.fault.texto || `NAVI rechazó la llamada (HTTP ${respuesta.status}).`);
    error.fault = datos.fault;
    throw error;
  }
  return datos;
}

const sistema = () => $('sistema').value;
const mostrar = (zona, mensaje, esError = false) => {
  zona.textContent = mensaje;
  zona.classList.toggle('error', esError);
};

/* ---------- Contrato WSDL ---------- */

async function leerContrato() {
  mostrar($('wsdl-estado'), 'cargando…');
  $('wsdl-detalle').hidden = true;
  try {
    const respuesta = await fetch(SERVICIO + '.wsdl', { headers: { Accept: 'text/xml' } });
    if (!respuesta.ok) throw new Error('HTTP ' + respuesta.status);
    const doc = new DOMParser().parseFromString(await respuesta.text(), 'application/xml');
    const wsdl = 'http://schemas.xmlsoap.org/wsdl/', soap = 'http://schemas.xmlsoap.org/wsdl/soap/';
    const operaciones = [...doc.getElementsByTagNameNS(wsdl, 'portType')[0].getElementsByTagNameNS(wsdl, 'operation')]
      .map((o) => o.getAttribute('name'));
    const direccion = doc.getElementsByTagNameNS(soap, 'address')[0]?.getAttribute('location');
    if (!operaciones.length || !direccion) throw new Error('el contrato no declara operaciones');
    mostrar($('wsdl-estado'), 'leído correctamente');
    $('wsdl-direccion').textContent = direccion;
    $('wsdl-operaciones').textContent = operaciones.join(', ');
    $('wsdl-detalle').hidden = false;
  } catch (error) {
    mostrar($('wsdl-estado'), `no se pudo leer (${error.message}). Comprueba que NAVI esté encendido.`, true);
  }
}
$('wsdl-recargar').addEventListener('click', leerContrato);

/* ---------- Validación reactiva de formularios ---------- */

function reactivo(formulario, boton, omitir = () => false) {
  const campos = [...formulario.querySelectorAll('input[data-campo]')];
  const tocados = new Set();
  const evaluar = () => {
    let valido = true;
    for (const campo of campos) {
      const vacio = !campo.value.trim();
      const opcional = 'opcional' in campo.dataset;
      const mensaje = vacio && opcional ? '' : validarCampo(campo.dataset.campo, campo.value);
      if (mensaje) valido = false;
      const nota = $(campo.id + '-nota');
      const mostrarAviso = tocados.has(campo.id) || !vacio;
      const error = mostrarAviso && mensaje;
      campo.setAttribute('aria-invalid', error ? 'true' : 'false');
      nota.className = 'nota-campo' + (error ? ' error' : '');
      nota.textContent = error ? mensaje : !vacio && !mensaje ? 'Formato válido.' : '';
    }
    if (boton) boton.disabled = !valido && !omitir();
    return valido;
  };
  for (const campo of campos) {
    campo.addEventListener('input', evaluar);
    campo.addEventListener('blur', () => { tocados.add(campo.id); evaluar(); });
  }
  evaluar();
  return {
    evaluar,
    marcarTodo: () => { campos.forEach((c) => tocados.add(c.id)); return evaluar(); },
    reiniciar: () => { tocados.clear(); evaluar(); },
  };
}

/* ---------- Consultar ---------- */

const consultar = reactivo($('form-consultar'));
$('form-consultar').addEventListener('submit', async (evento) => {
  evento.preventDefault();
  if (!consultar.marcarTodo()) return;
  const boton = $('c-enviar');
  boton.disabled = true;
  try {
    const datos = await llamar('Consultar', sobreConsultar(sistema(), {
      codigoExterno: $('c-codigoExterno').value,
      correo: $('c-correo').value,
    }));
    const hay = datos.registros.length;
    const criterio = $('c-codigoExterno').value.trim() || $('c-correo').value.trim();
    mostrar($('c-resultado'), criterio
      ? `${sistema()} tiene ${registros(datos.total)} en NAVI; ${hay ? 'coincidencias: ' + datos.registros.map((r) => `${r.codigoExterno} (${r.nombre} ${r.apellido}, ${r.correo})`).join(' · ') : 'ninguno coincide con ese criterio.'}`
      : `${sistema()} tiene ${registros(datos.total)} en NAVI.`);
  } catch (error) {
    mostrar($('c-resultado'), error.message, true);
  } finally {
    boton.disabled = false;
  }
});

/* ---------- Registrar uno ---------- */

const sinValidar = () => $('sin-validar').checked;
const registrar = reactivo($('form-registrar'), $('r-enviar'), sinValidar);
$('sin-validar').addEventListener('change', () => registrar.evaluar());
$('form-registrar').addEventListener('submit', async (evento) => {
  evento.preventDefault();
  // «Enviar sin validar» salta solo las reglas de esta pantalla: NAVI las vuelve a aplicar y responde con un Fault.
  if (!registrar.marcarTodo() && !sinValidar()) return;
  const boton = $('r-enviar');
  boton.disabled = true;
  const registro = normalizarRegistro({
    codigoExterno: $('r-codigoExterno').value, nombre: $('r-nombre').value, apellido: $('r-apellido').value,
    correo: $('r-correo').value, telefono: $('r-telefono').value,
  });
  try {
    const datos = await llamar('Registrar', sobreRegistrar(sistema(), [registro]));
    if (datos.insertados) {
      mostrar($('r-resultado'), `Registro ${registro.codigoExterno} guardado en NAVI.`);
      $('form-registrar').reset();
      registrar.reiniciar();
    } else if (datos.duplicados) {
      mostrar($('r-resultado'), `NAVI ya tenía el registro ${registro.codigoExterno}; no se duplicó.`);
    } else {
      mostrar($('r-resultado'), `NAVI rechazó el registro: ${datos.rechazos[0]?.motivo || 'motivo no indicado'}`, true);
    }
  } catch (error) {
    mostrar($('r-resultado'), error.fault ? `NAVI respondió con un SOAP Fault (${error.fault.codigo}): ${error.message}` : error.message, true);
  } finally {
    registrar.evaluar();
  }
});

/* ---------- Carga masiva ---------- */

let controlador = null;
let pausado = false;
const entero = (id, minimo, maximo, nombre) => {
  const valor = Number($(id).value);
  if (!Number.isInteger(valor) || valor < minimo || valor > maximo)
    throw new Error(`${nombre} debe ser un número entero entre ${formato.format(minimo)} y ${formato.format(maximo)}.`);
  return valor;
};
const enCarga = (activa) => {
  $('iniciar').disabled = activa;
  $('pausar').disabled = !activa;
  $('cancelar').disabled = !activa;
  for (const id of ['total', 'tamano', 'paralelo', 'sistema', 'clave']) $(id).disabled = activa;
};

function pintar(progreso, inicio) {
  const hecho = progreso.insertados + progreso.duplicados + progreso.rechazados;
  const porcentaje = Math.round((progreso.lotesHechos / progreso.lotesTotal) * 100);
  $('barra').setAttribute('aria-valuenow', String(porcentaje));
  $('barra-relleno').style.width = porcentaje + '%';
  $('cifra-lotes').textContent = `${progreso.lotesHechos} / ${progreso.lotesTotal}`;
  $('cifra-insertados').textContent = formato.format(progreso.insertados);
  $('cifra-duplicados').textContent = formato.format(progreso.duplicados);
  $('cifra-rechazados').textContent = formato.format(progreso.rechazados);
  $('cifra-reintentos').textContent = formato.format(progreso.reintentos);
  const segundos = (performance.now() - inicio) / 1000;
  $('cifra-velocidad').textContent = segundos > 0 ? `${formato.format(Math.round(hecho / segundos))} reg/s` : '—';
}

$('iniciar').addEventListener('click', async () => {
  let total, tamano, paralelo;
  try {
    total = entero('total', 1, 1000000, 'Registros');
    tamano = entero('tamano', 1, 2000, 'El tamaño del lote');
    paralelo = entero('paralelo', 1, 4, 'Los lotes en paralelo');
    if (!$('clave').value) throw new Error('Escribe la clave del sistema externo.');
  } catch (error) {
    mostrar($('carga-estado'), error.message, true);
    return;
  }
  controlador = new AbortController();
  pausado = false;
  $('pausar').textContent = 'Pausar';
  enCarga(true);
  mostrar($('carga-estado'), `Enviando ${formato.format(total)} registros a NAVI…`);
  const inicio = performance.now();
  pintar({ lotesHechos: 0, lotesTotal: Math.ceil(total / tamano), insertados: 0, duplicados: 0, rechazados: 0, reintentos: 0 }, inicio);
  const destino = sistema();
  try {
    const resultado = await cargaMasiva({
      total, tamano, paralelo, senal: controlador.signal, esperar,
      estaPausado: () => pausado,
      enviarLote: (_numero, registros) => llamar('Registrar', sobreRegistrar(destino, registros)),
      alProgresar: (progreso) => pintar(progreso, inicio),
    });
    const segundos = ((performance.now() - inicio) / 1000).toFixed(1);
    if (controlador.signal.aborted) {
      mostrar($('carga-estado'), `Carga cancelada tras ${formato.format(resultado.insertados + resultado.duplicados + resultado.rechazados)} registros procesados.`);
    } else {
      const confirmacion = await llamar('Consultar', sobreConsultar(destino));
      mostrar($('carga-estado'), `Carga terminada en ${segundos} s: ${formato.format(resultado.insertados)} insertados, ${formato.format(resultado.duplicados)} duplicados, ${formato.format(resultado.rechazados)} rechazados. NAVI confirma ${formato.format(confirmacion.total)} registros de ${destino}.`);
    }
  } catch (error) {
    mostrar($('carga-estado'), `La carga se detuvo: ${error.message}`, true);
  } finally {
    enCarga(false);
    controlador = null;
  }
});

$('pausar').addEventListener('click', () => {
  pausado = !pausado;
  $('pausar').textContent = pausado ? 'Reanudar' : 'Pausar';
  mostrar($('carga-estado'), pausado ? 'En pausa: terminan los lotes en curso y no se inicia ninguno nuevo.' : 'Reanudada.');
});
$('cancelar').addEventListener('click', () => { pausado = false; controlador?.abort(); });

leerContrato();
