import { useCallback, useEffect, useReducer, useRef, useState } from 'react';

export default function usePagedCollection(fetchPage, filters, initialSize = 20, enabled = true) {
  const [size, setSize] = useState(initialSize);
  const filterQuery = new URLSearchParams(Object.entries(filters).filter(([, value]) => value != null && value !== '')).toString();
  const filterKey = filterQuery + '&tamano=' + size;
  const [pageState, setPageState] = useState({ key: filterKey, value: 1 });
  const page = pageState.key === filterKey ? pageState.value : 1;
  const query = filterQuery + '&pagina=' + page + '&tamano=' + size;
  const [revision, reload] = useReducer((value) => value + 1, 0);
  const requestId = useRef(0);
  const [result, setResult] = useState({ query: '', items: [], total: 0, pages: 0, error: '', fetching: false });
  const setPage = useCallback((value) => setPageState({ key: filterKey, value }), [filterKey]);
  useEffect(() => {
    if (!enabled) return;
    const controller = new AbortController(), id = ++requestId.current;
    let disposed = false;
    setResult((current) => ({ ...current, fetching: true, error: '' }));
    fetchPage(query, controller.signal).then(({ data, headers }) => {
      if (disposed || id !== requestId.current) return;
      const total = Number(headers.get('X-Total-Resultados'));
      if (!Array.isArray(data) || !headers.has('X-Total-Resultados') || !Number.isSafeInteger(total) || total < 0)
        throw new Error('No pudimos leer la página de resultados. Inténtalo de nuevo.');
      const pages = Math.ceil(total / size), last = Math.max(1, pages);
      if (page > last) {
        setPage(last);
        return;
      }
      setResult({ query, items: data, total, pages, error: '', fetching: false });
    }).catch((error) => {
      if (!disposed && id === requestId.current && error.name !== 'AbortError')
        setResult((current) => ({ ...current, error: error.message, fetching: false }));
    });
    return () => { disposed = true; controller.abort(); };
  }, [fetchPage, query, filterKey, page, size, revision, enabled, setPage]);
  const updateItem = useCallback((updated) => {
    requestId.current++;
    setResult((current) => ({ ...current, items: current.items.map((item) => item.id === updated.id ? updated : item) }));
    reload();
  }, []);
  const current = enabled && result.query === query;
  const loading = enabled && !current && !result.error;
  return {
    items: current ? result.items : [], total: current ? result.total : 0,
    pages: current ? result.pages : 0, page, size, setPage, setSize,
    loading, refreshing: enabled && (loading || result.fetching),
    error: enabled ? result.error : '', reload, updateItem,
  };
}
