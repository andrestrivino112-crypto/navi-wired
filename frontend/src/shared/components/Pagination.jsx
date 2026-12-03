import Icon from './Icon';
export default function Pagination({ collection, label, sizes = [10, 20, 50] }) {
  const { total, page, size, pages, refreshing, setPage, setSize } = collection;
  const move = (event, next) => {
    setPage(next);
    const reduced = matchMedia('(prefers-reduced-motion: reduce)').matches || document.body.dataset.motion === 'false';
    event.currentTarget.closest('.scroll-page')?.scrollTo({ top: 0, behavior: reduced ? 'auto' : 'smooth' });
  };
  return (
    <div className="pagination" role="group" aria-label={'Paginación de ' + label}>
      <span className="pagination-total" role="status">
        {total ? `${(page - 1) * size + 1}–${Math.min(page * size, total)} de ${total}` : 'Sin resultados'}
      </span>
      <label className="page-size">Por página
        <select aria-label={'Resultados por página de ' + label} value={size} disabled={refreshing} onChange={(event) => setSize(Number(event.target.value))}>
          {sizes.map((value) => <option key={value} value={value}>{value}</option>)}
        </select>
      </label>
      <div className="pagination-buttons">
        <button type="button" className="secondary" disabled={refreshing || page <= 1} onClick={(event) => move(event, page - 1)}>
          <Icon name="back" size={16} />Anterior
        </button>
        <span>Página {page} de {Math.max(1, pages)}</span>
        <button type="button" className="secondary" disabled={refreshing || page >= pages} onClick={(event) => move(event, page + 1)}>
          Siguiente<Icon name="arrow" size={16} />
        </button>
      </div>
    </div>
  );
}
