import Icon from '../../shared/components/Icon';

const ms = value => new Intl.NumberFormat('es', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value) + ' ms';
const number = value => new Intl.NumberFormat('es', { maximumFractionDigits: 2 }).format(value);

export default function BenchmarkSummary({ report }) {
  const rest = report.rest.medianaMs, servlet = report.servlet.medianaMs;
  const tied = Math.round(rest * 100) === Math.round(servlet * 100);
  const winner = rest < servlet ? 'API REST' : 'Servlet';
  const faster = Math.min(rest, servlet), slower = Math.max(rest, servlet);
  const difference = slower - faster;
  const explanation = tied
    ? 'Con dos decimales, las dos medianas son iguales. No hay una ventaja visible a esta precisión; repite la prueba para comparar nuevas muestras.'
    : winner === 'Servlet'
      ? 'El Servlet maneja HTTP y escribe el JSON directamente, evitando parte del procesamiento de Spring MVC. Eso puede reducir trabajo por petición, pero esta medición no separa ese efecto de la red, las cachés o la carga del equipo.'
      : 'La ruta REST completó el recorrido con menor latencia en estas muestras. Las cachés, la JVM y las variaciones de red o carga pueden favorecerla; como no se midieron por separado, no se puede confirmar una causa única.';
  return <section className="surface benchmark-summary" id="benchmark-summary" aria-label="Comparación de rapidez">
    <div className="benchmark-summary-marker" aria-hidden="true"><Icon name="check" size={28} /></div>
    <div className="benchmark-summary-copy">
      <span className="eyebrow">CONCLUSIÓN / MEDIANA DE ESTA EJECUCIÓN</span>
      <h2>{tied ? 'Empate a la precisión mostrada' : `Más rápido en esta prueba: ${winner}`}</h2>
      <p className="benchmark-summary-difference">{tied
        ? `API REST: ${ms(rest)} · Servlet: ${ms(servlet)}.`
        : `${ms(faster)} frente a ${ms(slower)}: ${ms(difference)} menos (${number(difference / slower * 100)} % menos tiempo de respuesta).`}</p>
      <p><strong>{tied ? 'Cómo interpretarlo: ' : 'Por qué pudo ocurrir: '}</strong>{explanation}</p>
      {!tied && <span className="benchmark-summary-scope">Compara la mediana de {report.rest.muestras} muestras por ruta. El resultado puede cambiar al repetir la prueba.</span>}
    </div>
  </section>;
}
