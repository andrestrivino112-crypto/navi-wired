import { put, request, remove } from '../../shared/api/client';
export const saveProfile = (descripcion) => put('/auth/perfil', { descripcion });
export const savePreferences = (data) => put('/auth/preferencias', data);
export const uploadImage = (type, file) =>
  request('/perfil/imagenes/' + type, {
    method: 'PUT',
    body: file,
    headers: { 'Content-Type': file.type },
  });
export const deleteImage = (type) => remove('/perfil/imagenes/' + type);
