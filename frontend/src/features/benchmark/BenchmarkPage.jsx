import { useEffect, useRef, useState } from 'react';
import PageHeader from '../../shared/components/PageHeader';
import Icon from '../../shared/components/Icon';
import { runBenchmark, WARMUP } from './api';
import BenchmarkSummary from './BenchmarkSummary';
import './benchmark.css';
import { aliasFilterError } from '../friends/aliasFilter';

const formatMs = value => new Intl.NumberFormat('es', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value) + ' ms';
const names = { rest: 'API REST · Spring MVC', servlet: 'Servlet · HTTP manual' };

function Results({ report }) {
  const max = Math.max(report.rest.medianaMs, report.servlet.medianaMs, .001);
  const download = () => {
    const url = URL.createObjectURL(new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' }));
    const anchor = document.createElement('a');
    anchor.href = url; anchor.download = 'benchmark-usuarios-' + report.inicio.replace(/[:.]/g, '-') + '.json'; anchor.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };
  return <section className="surface benchmark-results" id="benchmark-results" aria-label="Resultados del benchmark">
    <div className="benchmark-heading"><div><span className="eyebrow">RESULTADOS / CONSULTAS VERIFICADAS</span>
      <h2>Tiempos de esta ejecución</h2></div><button className="secondary" onClick={download}>
        <Icon name="download" size={17} /> Descargar JSON</button></div>
    <p className="benchmark-context">{report.rest.muestras} muestras por ruta · {report.usuariosDevueltos} usuarios por respuesta
      · {report.totalUsuarios} coincidencias en la base · {new Date(report.fin).toLocaleString('es')}</p>
    {report.usuariosDevueltos === 0 && <p className="benchmark-note">La consulta devolvió una lista vacía. Quita el filtro o crea otra cuenta para medir también la transferencia de usuarios.</p>}
    <div className="benchmark-metrics">{['rest', 'servlet'].map(kind => <article key={kind} className={'benchmark-metric ' + kind}>
      <span className="eyebrow">{kind === 'rest' ? '@RESTCONTROLLER' : 'HTTPSERVLET'}</span>
      <h3>{names[kind]}</h3><strong className="benchmark-number">{formatMs(report[kind].medianaMs)}</strong>
      <span className="benchmark-caption">Mediana · tiempo típico de respuesta</span>
      <div className="benchmark-bar" role="img" aria-label={`Mediana ${names[kind]}: ${formatMs(report[kind].medianaMs)}`}>
        <span style={{ width: `${report[kind].medianaMs / max * 100}%` }} /></div>
      <dl><div><dt>Promedio</dt><dd>{formatMs(report[kind].promedioMs)}</dd></div>
        <div><dt>Percentil 95</dt><dd>{formatMs(report[kind].p95Ms)}</dd></div>
        <div><dt>Mínimo</dt><dd>{formatMs(report[kind].minimoMs)}</dd></div>
        <div><dt>Máximo</dt><dd>{formatMs(report[kind].maximoMs)}</dd></div></dl>
    </article>)}</div>
    <p className="benchmark-note">Menor tiempo significa una respuesta más rápida en esta ejecución. El percentil 95 indica el tiempo
      que no superó el 95 % de las consultas. Repite la prueba: la conexión y la carga pueden cambiar los resultados.</p>
    <details className="benchmark-details"><summary>Ver rutas, condiciones y usuarios consultados</summary>
      <p>GET · Página {report.parametros.pagina} · Orden por ID ascendente · Filtro: {report.parametros.buscar || 'sin filtro'}.
        Una petición a la vez; {report.calentamientoPorRuta} consultas de calentamiento por ruta excluidas.</p>
      <code>{report.rutas.rest}</code><code>{report.rutas.servlet}</code>
      <p>Origen: {report.origen}. {report.alcance}. Incluye consultas SQL COUNT y SELECT, serialización y conversión del JSON.
        Las respuestas de ambas rutas coincidieron durante toda la prueba.</p>
      <ul>{report.usuarios.map(user => <li key={user.id}>#{user.id} · @{user.alias}</li>)}</ul>
    </details>
  </section>;
}

export default function BenchmarkPage() {
  const [samples, setSamples] = useState(30), [size, setSize] = useState(20), [search, setSearch] = useState('');
  const [busy, setBusy] = useState(false), [progress, setProgress] = useState(null),
    [report, setReport] = useState(null), [error, setError] = useState(''), [notice, setNotice] = useState('');
  const active = useRef(null), mounted = useRef(false);
  useEffect(() => {
    if (report) document.getElementById('window-benchmark')?.scrollTo({ top: 0, behavior: 'instant' });
  }, [report]);
  useEffect(() => {
    mounted.current = true;
    const visibility = () => { if (document.hidden) active.current?.abort('hidden'); };
    document.addEventListener('visibilitychange', visibility);
    return () => { mounted.current = false; active.current?.abort(); document.removeEventListener('visibilitychange', visibility); };
  }, []);
  const normalized = search.trim().replace(/^@/, '').toLowerCase();
  const filterError = aliasFilterError(search);
  const valid = !filterError;
  const change = (setter, value) => { setter(value); setReport(null); setNotice(''); setError(''); };
  const run = async event => {
    event.preventDefault();
    if (active.current || !valid) return;
    const controller = new AbortController(); active.current = controller;
    const timeout = setTimeout(() => controller.abort('timeout'), 180000);
    setBusy(true); setReport(null); setError(''); setNotice(''); setProgress(null);
    try {
      const result = await runBenchmark({ samples, size, search: normalized, signal: controller.signal,
        onProgress: value => { if (mounted.current) setProgress(value); } });
      if (mounted.current) { setReport(result); setNotice('Medición completada. Ambas rutas devolvieron los mismos usuarios.'); }
    } catch (e) {
      if (mounted.current) {
        if (controller.signal.aborted) setNotice(controller.signal.reason === 'hidden'
          ? 'Medición cancelada al cambiar de pestaña para evitar tiempos distorsionados. Puedes repetirla aquí.'
          : controller.signal.reason === 'timeout' ? 'La medición superó los 3 minutos. Prueba con menos muestras.'
            : 'Medición cancelada. No se guardaron resultados parciales.');
        else setError(e.message);
      }
    } finally { clearTimeout(timeout); active.current = null; if (mounted.current) { setBusy(false); setProgress(null); } }
  };
  const progressText = !busy ? '' : !progress ? 'Preparando la primera consulta…' : progress.phase === 'warmup'
    ? `Calentando conexiones · ${progress.current} de ${progress.total} parejas`
    : `Midiendo respuestas · ${progress.current} de ${progress.total} parejas`;
  return <section className="page scroll-page benchmark-page" id="window-benchmark">
    <PageHeader eyebrow="WIRED / LABORATORIO HTTP" title="Benchmark de usuarios"
      action={<a className="secondary" href="#/amigos"><Icon name="friends" size={18} /> Volver a Amigos</a>}>
      La misma consulta, dos implementaciones. Compara sus tiempos reales con los usuarios de tu base de datos.
    </PageHeader>
    {report && <BenchmarkSummary report={report} />}
    <div className="benchmark-grid">
      <section className={'surface benchmark-panel' + (busy ? ' is-running' : '')}>
        <div className="benchmark-heading"><span className="eyebrow">01 / CONFIGURAR LA PRUEBA</span>
          <span className="small-tag">{busy ? 'MIDIENDO' : report ? 'COMPLETADO' : 'LISTO'}</span></div>
        <h2>Comparar REST y Servlet</h2>
        <form onSubmit={run} id="benchmark-form">
          <div className="benchmark-fields"><label>Muestras por implementación
            <select id="benchmark-samples" value={samples} disabled={busy} onChange={e => change(setSamples, Number(e.target.value))}>
              {[10, 30, 50, 100].map(n => <option value={n} key={n}>{n} consultas</option>)}
            </select></label><label>Usuarios por respuesta · máximo
            <select id="benchmark-size" value={size} disabled={busy} onChange={e => change(setSize, Number(e.target.value))}>
              {[5, 10, 20, 50, 100].map(n => <option value={n} key={n}>{n} usuarios</option>)}
            </select></label></div>
          <label>Filtrar por alias · opcional<input id="benchmark-search" value={search} maxLength={33} disabled={busy}
            placeholder="Todos los usuarios, o parte de su alias" onChange={e => change(setSearch, e.target.value)}
            aria-describedby="benchmark-search-help" aria-invalid={!valid} /></label>
          <p id="benchmark-search-help" aria-live="polite" className={valid ? 'hint' : 'form-error'}>
            {filterError || 'Consulta la primera página de personas de Amigos. Tu propia cuenta queda excluida.'}</p>
          <div className="benchmark-actions"><button id="run-benchmark" className="primary" disabled={busy || !valid}>
            <Icon name="refresh" size={18} /> {busy ? 'Prueba en curso…' : 'Iniciar benchmark'}</button>
            {busy && <button type="button" className="secondary" onClick={() => active.current?.abort('user')}>Cancelar</button>}</div>
          <p className="benchmark-budget">{samples * 2} peticiones medidas + {WARMUP * 2} de calentamiento. Solo lectura de usuarios.</p>
          {busy && <div className="benchmark-progress"><p role="status" aria-live="polite">{progressText}</p>
            <progress aria-label="Progreso del benchmark" max={progress?.pairs || WARMUP + samples} value={progress?.completed || 0} /></div>}
        </form>
      </section>
      <aside className="surface benchmark-panel benchmark-explanation">
        <span className="eyebrow">02 / QUÉ ESTÁS MIDIENDO</span><h2>Una comparación equivalente</h2>
        <div className="benchmark-route"><span>API REST</span><code>@RestController → Spring MVC</code></div>
        <div className="benchmark-route"><span>Servlet</span><code>HttpServlet → JSON manual</code></div>
        <p>Ambas rutas usan la misma sesión, servicio, mapper MyBatis, consulta SQL y PostgreSQL. Solo cambia cómo atienden HTTP.</p>
        <p>Se mide desde que el navegador envía la petición hasta que recibe y convierte el JSON. También incluye el proxy del frontend y la red.</p>
        <p className="benchmark-note">Spring MVC también funciona sobre Servlet. Aquí comparamos el manejo manual de HTTP con el controlador de Spring.</p>
        <p className="hint">Mantén esta pestaña visible. El orden se alterna y los primeros {WARMUP} pares se descartan para calentar las conexiones.</p>
      </aside>
    </div>
    {error && <p role="alert" className="form-error benchmark-feedback">{error}</p>}
    {notice && <p role="status" className="notice benchmark-feedback">{notice}</p>}
    {report ? <Results report={report} /> : !busy && <div className="benchmark-idle surface">
      <Icon name="contacts" size={28} /><div><h2>Todo listo para medir</h2>
        <p>Elige la cantidad de consultas y pulsa Iniciar benchmark. Aquí aparecerán las métricas y podrás descargar las muestras.</p></div></div>}
  </section>;
}
