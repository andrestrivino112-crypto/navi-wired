import { get, post, remove } from '../../shared/api/client';
export const getEcho = (signal) => get('/chat', { signal });
export const sendEcho = (contenido) => post('/chat', { contenido });
export const clearEcho = () => remove('/chat');
