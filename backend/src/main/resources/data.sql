-- NAVI WIRED · semilla de demostración (al menos 5 filas por tabla). Es idempotente: se puede ejecutar varias veces.
-- Las cuentas demo_* existen para que haya publicaciones, amistades y chats que mostrar, pero nadie puede entrar con
-- ellas: su hash corresponde a una contraseña aleatoria que se descartó. No hay credenciales en el repositorio.
-- Para arrancar sin esta semilla (las pruebas HTTP necesitan una base vacía): NAVI_SEMILLA=ninguna.
-- Los orígenes (catálogo) no están aquí sino en schema.sql: son datos de referencia, no de demostración.

-- origen: 5 filas (en schema.sql)

INSERT INTO cliente(nombre, apellido, correo, telefono, origen_id, codigo_externo)
SELECT v.nombre, v.apellido, v.correo, v.telefono, o.id, v.codigo
FROM (VALUES
    ('Ana',    'Mora',    'ana.mora@navi.local',        '0991112233',     'NAVI',     NULL::text),
    ('Luis',   'Paredes', 'luis.paredes@navi.local',    '(02) 555-0101',  'NAVI',     NULL),
    ('Marta',  'Ruiz',    'marta.ruiz@navi.local',      '',               'NAVI',     NULL),
    ('Pedro',  'Salas',   'pedro.salas@factura.test',   '+593 99 123 4567','SIM-FACT','FAC-0001'),
    ('Sofía',  'Vera',    'sofia.vera@factura.test',    '',               'SIM-FACT', 'FAC-0002'),
    ('Diego',  'Cruz',    'diego.cruz@sucursal.test',   '(04) 555-0199',  'SIM-SUCURSAL', 'SUC-0001')
) AS v(nombre, apellido, correo, telefono, origen, codigo)
JOIN origen o ON o.codigo = v.origen
ON CONFLICT DO NOTHING;

INSERT INTO usuario(alias, correo, password_hash, descripcion)
VALUES
    ('demo_ana',   'ana@demo.navi.local',   '73acf591882802d06658d6482337bec7504edb0872192980fc806b0dc782155825406a2118b7879f721599b4167eed6a', 'Cuenta de demostración'),
    ('demo_luis',  'luis@demo.navi.local',  '73acf591882802d06658d6482337bec7504edb0872192980fc806b0dc782155825406a2118b7879f721599b4167eed6a', 'Cuenta de demostración'),
    ('demo_marta', 'marta@demo.navi.local', '73acf591882802d06658d6482337bec7504edb0872192980fc806b0dc782155825406a2118b7879f721599b4167eed6a', 'Cuenta de demostración'),
    ('demo_pedro', 'pedro@demo.navi.local', '73acf591882802d06658d6482337bec7504edb0872192980fc806b0dc782155825406a2118b7879f721599b4167eed6a', 'Cuenta de demostración'),
    ('demo_sofia', 'sofia@demo.navi.local', '73acf591882802d06658d6482337bec7504edb0872192980fc806b0dc782155825406a2118b7879f721599b4167eed6a', 'Cuenta de demostración')
ON CONFLICT DO NOTHING;

INSERT INTO publicacion(usuario_id, contenido)
SELECT u.id, v.contenido
FROM (VALUES
    ('demo_ana',   'Primera publicación de la semilla: el feed ya tiene contenido.'),
    ('demo_luis',  'Probando NAVI WIRED con PostgreSQL y Spring Boot.'),
    ('demo_marta', 'Los clientes que llegan por SOAP aparecen en Contactos con su origen.'),
    ('demo_pedro', 'La base tiene PK, FK, UNIQUE y CHECK; las pruebas lo comprueban.'),
    ('demo_sofia', 'Validación en tres barreras: front, back y base de datos.')
) AS v(alias, contenido)
JOIN usuario u ON u.alias = v.alias
WHERE NOT EXISTS (SELECT 1 FROM publicacion p WHERE p.usuario_id = u.id AND p.contenido = v.contenido);

INSERT INTO publicacion_reaccion(publicacion_id, usuario_id, tipo)
SELECT p.id, r.id, v.tipo
FROM (VALUES
    ('Primera publicación de la semilla: el feed ya tiene contenido.', 'demo_luis',  'like'),
    ('Primera publicación de la semilla: el feed ya tiene contenido.', 'demo_marta', 'like'),
    ('Probando NAVI WIRED con PostgreSQL y Spring Boot.',              'demo_ana',   'like'),
    ('Los clientes que llegan por SOAP aparecen en Contactos con su origen.', 'demo_pedro', 'dislike'),
    ('La base tiene PK, FK, UNIQUE y CHECK; las pruebas lo comprueban.', 'demo_sofia', 'like')
) AS v(contenido, alias, tipo)
JOIN publicacion p ON p.contenido = v.contenido
JOIN usuario r ON r.alias = v.alias
ON CONFLICT DO NOTHING;

INSERT INTO chat_mensaje(usuario_id, rol, contenido, proveedor)
SELECT u.id, v.rol, v.contenido, v.proveedor
FROM (VALUES
    ('demo_ana',  'user',      'Hola NAVI, ¿qué puedes hacer?',                         'usuario'),
    ('demo_ana',  'assistant', 'Puedo conversar contigo y recordar datos básicos.',       'reglas'),
    ('demo_ana',  'user',      'Recuerda que estudio Desarrollo de Software.',            'usuario'),
    ('demo_luis', 'user',      '¿Cómo se registra un cliente por SOAP?',                  'usuario'),
    ('demo_luis', 'assistant', 'Con la operación Registrar del WSDL de NAVI.',            'reglas')
) AS v(alias, rol, contenido, proveedor)
JOIN usuario u ON u.alias = v.alias
WHERE NOT EXISTS (SELECT 1 FROM chat_mensaje c WHERE c.usuario_id = u.id AND c.rol = v.rol AND c.contenido = v.contenido);

INSERT INTO chat_memoria(usuario_id, clave, valor)
SELECT u.id, v.clave, v.valor
FROM (VALUES
    ('demo_ana',  'nombre',    'Ana'),
    ('demo_ana',  'estudios',  'Desarrollo de Software'),
    ('demo_ana',  'intereses', 'Java y PostgreSQL'),
    ('demo_luis', 'nombre',    'Luis'),
    ('demo_luis', 'objetivo',  'Aprobar Lenguaje de Programación 2')
) AS v(alias, clave, valor)
JOIN usuario u ON u.alias = v.alias
ON CONFLICT DO NOTHING;

-- Avatares: PNG de 16×16 píxeles de un solo color.
INSERT INTO perfil_imagen(usuario_id, tipo, contenido, version)
SELECT u.id, 'avatar', decode(v.png, 'hex'), gen_random_uuid()
FROM (VALUES
    ('demo_ana',   '89504e470d0a1a0a0000000d494844520000001000000010080200000090916836000000164944415478da63d04cfa4f126218d530aa61f86a0000a0568a1006e5e47c0000000049454e44ae426082'),
    ('demo_luis',  '89504e470d0a1a0a0000000d494844520000001000000010080200000090916836000000154944415478da6360d871853434aa6154c3f0d50000b2838c107be53f3c0000000049454e44ae426082'),
    ('demo_marta', '89504e470d0a1a0a0000000d494844520000001000000010080200000090916836000000164944415478da63a8f1fd4f126218d530aa61f86a0000e8e7c810214e20b40000000049454e44ae426082'),
    ('demo_pedro', '89504e470d0a1a0a0000000d494844520000001000000010080200000090916836000000164944415478da63f8bf9a8124c430aa6154c3f0d500007853aa106a1af2380000000049454e44ae426082'),
    ('demo_sofia', '89504e470d0a1a0a0000000d494844520000001000000010080200000090916836000000164944415478da63d05be04c126218d530aa61f86a00000e8e1110794619b90000000049454e44ae426082')
) AS v(alias, png)
JOIN usuario u ON u.alias = v.alias
ON CONFLICT DO NOTHING;

INSERT INTO amistad(solicitante_id, destinatario_id, estado)
SELECT s.id, d.id, v.estado
FROM (VALUES
    ('demo_ana',   'demo_luis',  'aceptada'),
    ('demo_ana',   'demo_marta', 'aceptada'),
    ('demo_pedro', 'demo_ana',   'aceptada'),
    ('demo_luis',  'demo_marta', 'pendiente'),
    ('demo_sofia', 'demo_pedro', 'rechazada')
) AS v(solicitante, destinatario, estado)
JOIN usuario s ON s.alias = v.solicitante
JOIN usuario d ON d.alias = v.destinatario
ON CONFLICT DO NOTHING;

INSERT INTO mensaje_directo(amistad_id, emisor_id, tipo, contenido)
SELECT a.id, e.id, 'texto', v.contenido
FROM (VALUES
    ('demo_ana',   'demo_luis',  'demo_ana',   '¡Hola Luis! ¿Ya viste el esquema de la base?'),
    ('demo_ana',   'demo_luis',  'demo_luis',  'Sí, el cliente tiene su origen con una clave foránea.'),
    ('demo_ana',   'demo_marta', 'demo_marta', 'Los contactos del sistema externo ya aparecen en NAVI.'),
    ('demo_pedro', 'demo_ana',   'demo_pedro', 'Te paso el código de la factura cuando termine.'),
    ('demo_pedro', 'demo_ana',   'demo_ana',   'Perfecto, quedo atenta.')
) AS v(persona_a, persona_b, emisor, contenido)
JOIN usuario ua ON ua.alias = v.persona_a
JOIN usuario ub ON ub.alias = v.persona_b
JOIN amistad a ON a.menor_id = LEAST(ua.id, ub.id) AND a.mayor_id = GREATEST(ua.id, ub.id)
JOIN usuario e ON e.alias = v.emisor
WHERE NOT EXISTS (SELECT 1 FROM mensaje_directo m WHERE m.amistad_id = a.id AND m.emisor_id = e.id AND m.contenido = v.contenido);
