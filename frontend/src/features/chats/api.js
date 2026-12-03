import { get, post, put, request } from '../../shared/api/client';
export const listMessages = (id, before, signal) =>
  get(`/conversaciones/${id}/mensajes` + (before ? '?antes=' + before : ''), { signal });
export const sendText = (id, contenido) => post(`/conversaciones/${id}/mensajes`, { contenido });
export const editText = (id, contenido) => put('/mensajes/' + id, { contenido });
export const markRead = (id, hastaId, signal) =>
  put(`/conversaciones/${id}/lectura`, { hastaId }, { signal });
export const sendFile = (id, file, kind) =>
  request(`/conversaciones/${id}/${kind === 'foto' ? 'fotos' : 'voz'}`, {
    method: 'POST',
    body: file,
    headers: { 'Content-Type': file.type },
  });
