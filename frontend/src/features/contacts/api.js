import { get, post, put, remove, request } from '../../shared/api/client';
export const listContacts = (signal) => request('/clientes', { full: true, signal });
export const listContactsPage = (query, signal) => request('/clientes?' + query, { full: true, signal });
export const listOrigins = (signal) => get('/clientes/origenes', { signal });
export const getContact = (id) => get('/clientes/' + id);
export const saveContact = (id, data) =>
  id ? put('/clientes/' + id, data) : post('/clientes', data);
export const deleteContact = (id) => remove('/clientes/' + id);
