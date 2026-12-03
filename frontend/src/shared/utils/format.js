export const date = (value) =>
  new Date(value).toLocaleString('es-CO', {
    month: 'short',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
export const time = (value) =>
  new Date(value).toLocaleTimeString('es-CO', { hour: '2-digit', minute: '2-digit' });
export const initials = (alias) => (alias || 'NV').slice(0, 2).toUpperCase();
export const isAborted = (error) => error.name === 'AbortError';
