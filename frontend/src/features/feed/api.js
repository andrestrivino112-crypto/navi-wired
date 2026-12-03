import { get, post, put, remove, request } from '../../shared/api/client';
export const listPostsPage = (query, signal) => request('/publicaciones?' + query, { full: true, signal });
export const listPosts = (signal) => get('/publicaciones', { signal });
export const savePost = (id, contenido) =>
  id ? put('/publicaciones/' + id, { contenido }) : post('/publicaciones', { contenido });
export const deletePost = (id) => remove('/publicaciones/' + id);
export const reactToPost = (id, tipo) => put('/publicaciones/' + id + '/reaccion', { tipo });
