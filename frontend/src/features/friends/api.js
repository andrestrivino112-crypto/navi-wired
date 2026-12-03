import { get, post, put, remove, request } from '../../shared/api/client';
export const searchPeoplePage = (query, signal) => request('/usuarios?' + query, { full: true, signal });
export const searchPeople = (query, signal) =>
  get('/usuarios?buscar=' + encodeURIComponent(query), { signal });
export const listFriends = (signal) => get('/amigos', { signal });
export const sendRequest = (alias) => post('/amigos', { alias });
export const answerRequest = (id, estado) => put('/amigos/' + id, { estado });
export const removeFriend = (id) => remove('/amigos/' + id);
