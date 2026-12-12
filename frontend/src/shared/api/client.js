let csrf = '';
export const setCsrf = (value) => {
  csrf = value || '';
};

export async function request(
  path,
  { method = 'GET', data, body, headers = {}, signal, full = false, xml = false } = {},
) {
  const token = csrf;
  const options = {
    method,
    credentials: 'same-origin',
    signal,
    headers: { Accept: 'application/json', ...headers },
  };
  if (data !== undefined) {
    options.body = JSON.stringify(data);
    options.headers['Content-Type'] = 'application/json';
  } else if (body !== undefined) options.body = body;
  if (!['GET', 'HEAD'].includes(method)) options.headers['X-CSRF-Token'] = token;
  let response;
  try {
    response = await fetch('/api' + path, options);
  } catch (error) {
    if (error.name === 'AbortError') throw error;
    throw new Error(
      'No pudimos conectar con NAVI. Comprueba que el servidor esté encendido e inténtalo otra vez.',
    );
  }
  const value =
    response.ok && xml
      ? await response.text()
      : response.status === 204
        ? null
        : await response
            .json()
            .catch(() => ({ mensaje: 'El servidor devolvió una respuesta inesperada.' }));
  if (!response.ok) {
    if (response.status === 401 && token === csrf && !path.startsWith('/auth/'))
      window.dispatchEvent(new Event('session-expired'));
    const error = new Error(value?.mensaje || 'No se pudo completar la operación.');
    error.status = response.status;
    error.errores = value?.errores || {};
    throw error;
  }
  return full ? { data: value, headers: response.headers } : value;
}

export const get = (path, options) => request(path, options);
export const post = (path, data, options) => request(path, { ...options, method: 'POST', data });
export const put = (path, data, options) => request(path, { ...options, method: 'PUT', data });
export const remove = (path) => request(path, { method: 'DELETE' });
