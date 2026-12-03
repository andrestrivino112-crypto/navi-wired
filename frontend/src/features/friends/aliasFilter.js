export function aliasFilterError(value) {
  const text = value.trim();
  const alias = text.replace(/^@/, '');
  if (text && alias.length < 2) return 'Escribe al menos 2 caracteres del alias o deja el filtro vacío.';
  if (alias.length > 32) return 'El alias admite hasta 32 caracteres, además de la @ inicial.';
  return '';
}
