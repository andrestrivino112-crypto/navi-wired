import { request } from '../../shared/api/client';

const ns = 'urn:naviwired:cedula';
async function consultar(operacion, numero, signal) {
  if (!/^[0-9]{10}$/.test(numero)) throw new Error('Escribe los 10 dígitos de la cédula.');
  const xml = await request('/soap/cedula', {
    method: 'POST',
    signal,
    headers: {
      Accept: 'text/xml',
      'Content-Type': 'text/xml; charset=utf-8',
      SOAPAction: `"${ns}:${operacion}"`,
    },
    body: `<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/"><s:Body>
      <${operacion} xmlns="${ns}"><numero>${numero}</numero></${operacion}>
    </s:Body></s:Envelope>`,
    xml: true,
  });
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  const resultado = doc.getElementsByTagNameNS(ns, operacion + 'Response')[0];
  const campo = (nombre) => resultado?.getElementsByTagNameNS(ns, nombre)[0]?.textContent;
  if (!['true', 'false'].includes(campo('valida')))
    throw new Error('No se pudo verificar la cédula. Vuelve a intentarlo.');
  return { valida: campo('valida') === 'true', id: campo('retoId'), pregunta: campo('pregunta') };
}

export async function comprobarFormato(numero, signal) {
  return (await consultar('ComprobarFormato', numero, signal)).valida;
}

export async function verificarCedula(numero) {
  const { valida, id, pregunta } = await consultar('ValidarCedula', numero);
  if (!valida)
    throw new Error(
      'Revisa la cédula. El código de provincia o el dígito verificador es incorrecto.',
    );
  if (!id || !pregunta) throw new Error('No se pudo verificar la cédula. Vuelve a intentarlo.');
  return { id, pregunta };
}
