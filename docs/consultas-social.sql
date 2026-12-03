-- Solo lectura. Metadatos y texto; nunca imprime contraseñas ni bytes de adjuntos.
SELECT id,alias,creado_en FROM usuario ORDER BY id;
SELECT id,nombre,apellido,correo,telefono FROM cliente ORDER BY id;
SELECT p.id,u.alias,p.contenido,p.editado_en FROM publicacion p JOIN usuario u ON u.id=p.usuario_id ORDER BY p.id DESC LIMIT 20;
SELECT p.id,p.contenido,
       count(*) FILTER (WHERE r.tipo='like') AS likes,
       count(*) FILTER (WHERE r.tipo='dislike') AS dislikes
FROM publicacion p LEFT JOIN publicacion_reaccion r ON r.publicacion_id=p.id
GROUP BY p.id ORDER BY p.id DESC LIMIT 20;
SELECT r.publicacion_id,u.alias,r.tipo,r.actualizado_en
FROM publicacion_reaccion r JOIN usuario u ON u.id=r.usuario_id
ORDER BY r.publicacion_id DESC,u.alias;
SELECT a.id,u.alias AS solicitante,v.alias AS destinatario,a.estado,a.actualizado_en
FROM amistad a JOIN usuario u ON u.id=a.solicitante_id JOIN usuario v ON v.id=a.destinatario_id ORDER BY a.id;
SELECT m.id,m.amistad_id,u.alias AS emisor,m.tipo,m.contenido,m.mime,
       octet_length(m.adjunto) AS bytes_adjunto,m.duracion_ms,m.editado_en,m.leido_en
FROM mensaje_directo m JOIN usuario u ON u.id=m.emisor_id ORDER BY m.id DESC LIMIT 50;
