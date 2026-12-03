import { get } from '../../shared/api/client';

export const WARMUP = 10;
export const endpoints = { rest: '/benchmark/usuarios/rest', servlet: '/benchmark/usuarios/servlet' };

export function statistics(samples) {
  if (!samples.length || samples.some(n => !Number.isFinite(n) || n < 0)) throw new Error('Muestras de tiempo inválidas.');
  const sorted = [...samples].sort((a, b) => a - b), n = sorted.length;
  return { muestras: n, minimoMs: sorted[0], maximoMs: sorted[n - 1],
    promedioMs: sorted.reduce((sum, v) => sum + v, 0) / n,
    medianaMs: n % 2 ? sorted[(n - 1) / 2] : (sorted[n / 2 - 1] + sorted[n / 2]) / 2,
    p95Ms: sorted[Math.ceil(n * .95) - 1] };
}

export async function runBenchmark({ samples, size, search, signal, onProgress }) {
  if (![10, 30, 50, 100].includes(samples) || ![5, 10, 20, 50, 100].includes(size))
    throw new Error('Selecciona una cantidad válida de muestras y usuarios.');
  const params = new URLSearchParams({ pagina: '1', tamano: String(size), buscar: search, orden: 'id', direccion: 'asc' });
  const times = { rest: [], servlet: [] }, paths = Object.fromEntries(
    Object.entries(endpoints).map(([key, path]) => [key, path + '?' + params]));
  const started = new Date().toISOString();
  let expected, first;
  // Una petición a la vez; alternar quién empieza equilibra el calentamiento y las variaciones de carga.
  const firstKind = Math.random() < .5 ? 'rest' : 'servlet';
  for (let pair = 0; pair < WARMUP + samples; pair++) {
    const order = (pair % 2 === 0) === (firstKind === 'rest') ? ['rest', 'servlet'] : ['servlet', 'rest'];
    for (const kind of order) {
      const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(15000)]);
      const begin = performance.now();
      const result = await get(paths[kind], { signal: requestSignal, full: true });
      const elapsed = performance.now() - begin;
      if (signal.aborted) throw new DOMException('Cancelado', 'AbortError');
      if (!Array.isArray(result.data?.elementos) || !Number.isInteger(result.data.total) ||
          result.data.pagina !== 1 || result.data.tamano !== size || !result.headers.get('Content-Type')?.includes('application/json'))
        throw new Error('La respuesta no cumple el contrato de usuarios. No se publicaron resultados.');
      // Comparación semántica: el orden de las claves JSON no afecta la igualdad de los datos.
      const canonical = JSON.stringify({ total: result.data.total, pagina: result.data.pagina, tamano: result.data.tamano,
        elementos: result.data.elementos.map(u => [u.id, u.alias, u.descripcion, u.avatarUrl]) });
      if (expected !== undefined && canonical !== expected)
        throw new Error('Los usuarios cambiaron durante la prueba o las rutas devolvieron datos diferentes. Repite la medición.');
      expected = canonical; first ??= result.data;
      if (pair >= WARMUP) times[kind].push(elapsed);
    }
    onProgress({ phase: pair < WARMUP ? 'warmup' : 'measurement',
      current: pair < WARMUP ? pair + 1 : pair - WARMUP + 1,
      total: pair < WARMUP ? WARMUP : samples,
      completed: pair + 1, pairs: WARMUP + samples });
  }
  return { version: 1, inicio: started, fin: new Date().toISOString(), metodo: 'GET',
    origen: location.origin, agente: navigator.userAgent,
    alcance: 'Navegador → proxy frontend → backend → PostgreSQL → JSON recibido y convertido',
    concurrencia: 1, calentamientoPorRuta: WARMUP, primeraRuta: firstKind,
    parametros: Object.fromEntries(params), usuariosDevueltos: first.elementos.length, totalUsuarios: first.total,
    datosIguales: true, rutas: Object.fromEntries(Object.entries(paths).map(([k, path]) => [k, '/api' + path])),
    rest: statistics(times.rest), servlet: statistics(times.servlet), muestrasMs: times,
    usuarios: first.elementos };
}
