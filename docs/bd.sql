-- bd.sql · NAVI WIRED · PostgreSQL 14 o superior
-- Corre desde cero y sin errores:   createdb navi_wired && psql -d navi_wired -v ON_ERROR_STOP=1 -f docs/bd.sql
-- Es idempotente. No lo edites a mano: es schema.sql + data.sql (python3 scripts/generar-bd-sql.py lo regenera
-- y BdSqlTest falla si está desactualizado).
--
-- NAVI WIRED · esquema de PostgreSQL. Spring Boot lo ejecuta al arrancar y es idempotente: se puede correr
-- cuantas veces se quiera, sobre una base vacía o sobre una creada por una versión anterior.
-- docs/bd.sql es este archivo más data.sql (la semilla).

-- ── Catálogo de orígenes ────────────────────────────────────────────────────────────────────────────
-- De dónde llegó un cliente: NAVI (lo escribió una persona en el front) o un sistema externo simulado (SOAP).
CREATE TABLE IF NOT EXISTS origen (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    codigo VARCHAR(30) NOT NULL UNIQUE CHECK (codigo ~ '^[A-Z0-9_-]{3,30}$'),
    nombre VARCHAR(80) NOT NULL CHECK (length(trim(nombre)) > 0),
    tipo VARCHAR(7) NOT NULL CHECK (tipo IN ('interno','externo')),
    activo BOOLEAN NOT NULL DEFAULT TRUE
);
-- Datos de referencia (no son de demostración): NAVI siempre debe existir porque el CRUD lo usa.
INSERT INTO origen(codigo, nombre, tipo) VALUES
    ('NAVI',         'NAVI WIRED (ingreso manual)',   'interno'),
    ('SIM-FACT',     'Facturación simulada',          'externo'),
    ('SIM-SUCURSAL', 'Sucursal remota simulada',      'externo'),
    ('SIM-TIENDA',   'Tienda en línea simulada',      'externo'),
    ('SIM-BANCO',    'Banco aliado simulado',         'externo')
ON CONFLICT (codigo) DO NOTHING;

-- ── Cliente: la entidad principal del CRUD (REST/Servlet) y el destino de lo que registra el SOAP ───
-- Un cliente externo se identifica por (origen, código externo): reenviarlo no lo duplica.
CREATE TABLE IF NOT EXISTS cliente (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL CONSTRAINT cliente_nombre_check CHECK (length(trim(nombre)) > 0),
    apellido VARCHAR(80) NOT NULL CONSTRAINT cliente_apellido_check CHECK (length(trim(apellido)) > 0),
    correo VARCHAR(120) NOT NULL UNIQUE
        CONSTRAINT cliente_correo_check CHECK (correo = lower(correo) AND correo ~ '^[^\s@]+@[^\s@]+\.[^\s@]+$'),
    telefono VARCHAR(20) NOT NULL DEFAULT ''
        CONSTRAINT cliente_telefono_check CHECK (telefono = '' OR telefono ~* '^\+?[ ().-]*[0-9][0-9 ().-]*((ext\.?|x) *[0-9]+)?$'),
    origen_id BIGINT NOT NULL REFERENCES origen(id),
    codigo_externo VARCHAR(40) CONSTRAINT cliente_codigo_externo_check CHECK (codigo_externo ~ '^[A-Za-z0-9._-]+$'),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT cliente_origen_codigo_uk UNIQUE (origen_id, codigo_externo)
);

-- ── Red social ──────────────────────────────────────────────────────────────────────────────────────
CREATE TABLE IF NOT EXISTS usuario (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    alias VARCHAR(32) NOT NULL UNIQUE,
    correo VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(256) NOT NULL,
    descripcion VARCHAR(240) NOT NULL DEFAULT '',
    preferencias JSONB NOT NULL DEFAULT '{"crt":0,"sonido":false,"acento":"azul","animaciones":true}',
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS publicacion (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id),
    contenido VARCHAR(1200) NOT NULL CHECK (length(trim(contenido)) > 0),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    editado_en TIMESTAMPTZ
);
-- Una sola reacción por persona; cambiarla no acumula votos duplicados.
CREATE TABLE IF NOT EXISTS publicacion_reaccion (
    publicacion_id BIGINT NOT NULL REFERENCES publicacion(id) ON DELETE CASCADE,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    tipo VARCHAR(7) NOT NULL CHECK (tipo IN ('like','dislike')),
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY(publicacion_id,usuario_id)
);
CREATE TABLE IF NOT EXISTS chat_mensaje (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id),
    rol VARCHAR(12) NOT NULL CHECK (rol IN ('user','assistant')),
    contenido VARCHAR(8000) NOT NULL,
    proveedor VARCHAR(16) NOT NULL CHECK (proveedor IN ('usuario','reglas','ollama')),
    aviso VARCHAR(240) NOT NULL DEFAULT '',
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
-- Feed limitado y lectura del historial propio por orden estable.
CREATE INDEX IF NOT EXISTS publicacion_reciente_idx ON publicacion (id DESC);
CREATE INDEX IF NOT EXISTS chat_usuario_idx ON chat_mensaje (usuario_id, id DESC);

CREATE TABLE IF NOT EXISTS chat_memoria (
    usuario_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    clave VARCHAR(24) NOT NULL CHECK (clave IN ('nombre','estudios','intereses','objetivo')),
    valor VARCHAR(160) NOT NULL,
    PRIMARY KEY(usuario_id,clave)
);
CREATE TABLE IF NOT EXISTS perfil_imagen (
    usuario_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    tipo VARCHAR(8) NOT NULL CHECK (tipo IN ('avatar','banner')),
    contenido BYTEA NOT NULL CHECK (octet_length(contenido)<=5242880),
    version UUID NOT NULL,
    PRIMARY KEY(usuario_id,tipo)
);
CREATE TABLE IF NOT EXISTS amistad (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    solicitante_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    destinatario_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    menor_id BIGINT GENERATED ALWAYS AS (LEAST(solicitante_id,destinatario_id)) STORED,
    mayor_id BIGINT GENERATED ALWAYS AS (GREATEST(solicitante_id,destinatario_id)) STORED,
    estado VARCHAR(12) NOT NULL DEFAULT 'pendiente' CHECK(estado IN ('pendiente','aceptada','rechazada','eliminada')),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    actualizado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK(solicitante_id<>destinatario_id), UNIQUE(menor_id,mayor_id)
);
CREATE TABLE IF NOT EXISTS mensaje_directo (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    amistad_id BIGINT NOT NULL REFERENCES amistad(id) ON DELETE CASCADE,
    emisor_id BIGINT NOT NULL REFERENCES usuario(id) ON DELETE CASCADE,
    tipo VARCHAR(8) NOT NULL CHECK(tipo IN ('texto','foto','voz')),
    contenido VARCHAR(4000) NOT NULL DEFAULT '',
    adjunto BYTEA,
    mime VARCHAR(40),
    duracion_ms INTEGER,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    editado_en TIMESTAMPTZ,
    leido_en TIMESTAMPTZ,
    CHECK((tipo='texto' AND length(trim(contenido))>0 AND adjunto IS NULL AND mime IS NULL AND duracion_ms IS NULL)
       OR (tipo='foto' AND adjunto IS NOT NULL AND octet_length(adjunto) BETWEEN 1 AND 5242880 AND mime IS NOT NULL AND mime='image/jpeg' AND duracion_ms IS NULL)
       OR (tipo='voz' AND adjunto IS NOT NULL AND octet_length(adjunto) BETWEEN 1 AND 8388608 AND mime IS NOT NULL AND mime='audio/mp4' AND duracion_ms IS NOT NULL AND duracion_ms BETWEEN 1 AND 300000))
);
CREATE INDEX IF NOT EXISTS amistad_destino_idx ON amistad(destinatario_id,estado);
CREATE INDEX IF NOT EXISTS amistad_origen_idx ON amistad(solicitante_id,estado);
CREATE INDEX IF NOT EXISTS dm_conversacion_idx ON mensaje_directo(amistad_id,id DESC);
CREATE INDEX IF NOT EXISTS dm_sin_leer_idx ON mensaje_directo(amistad_id,emisor_id) WHERE leido_en IS NULL;

-- ── Migración aditiva ───────────────────────────────────────────────────────────────────────────────
-- En una base nueva no hace nada útil; en una creada por una versión anterior conserva las filas y añade lo que falta.
ALTER TABLE chat_mensaje ALTER COLUMN contenido TYPE VARCHAR(8000);
ALTER TABLE cliente ADD COLUMN IF NOT EXISTS origen_id BIGINT REFERENCES origen(id);
ALTER TABLE cliente ADD COLUMN IF NOT EXISTS codigo_externo VARCHAR(40);
ALTER TABLE cliente ADD COLUMN IF NOT EXISTS creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP;
UPDATE cliente SET origen_id = (SELECT id FROM origen WHERE codigo = 'NAVI') WHERE origen_id IS NULL;
ALTER TABLE cliente ALTER COLUMN origen_id SET NOT NULL;
CREATE UNIQUE INDEX IF NOT EXISTS cliente_origen_codigo_uk ON cliente (origen_id, codigo_externo);
-- Filtrar y paginar por origen (la lista de Contactos).
CREATE INDEX IF NOT EXISTS cliente_origen_idx ON cliente (origen_id, id);
-- Las bases antiguas no tenían CHECK en cliente: se añaden (también se recrean, con la misma definición, en las nuevas).
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS cliente_nombre_check;
ALTER TABLE cliente ADD CONSTRAINT cliente_nombre_check CHECK (length(trim(nombre)) > 0);
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS cliente_apellido_check;
ALTER TABLE cliente ADD CONSTRAINT cliente_apellido_check CHECK (length(trim(apellido)) > 0);
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS cliente_correo_check;
ALTER TABLE cliente ADD CONSTRAINT cliente_correo_check CHECK (correo = lower(correo) AND correo ~ '^[^\s@]+@[^\s@]+\.[^\s@]+$');
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS cliente_telefono_check;
ALTER TABLE cliente ADD CONSTRAINT cliente_telefono_check CHECK (telefono = '' OR telefono ~* '^\+?[ ().-]*[0-9][0-9 ().-]*((ext\.?|x) *[0-9]+)?$');
ALTER TABLE cliente DROP CONSTRAINT IF EXISTS cliente_codigo_externo_check;
ALTER TABLE cliente ADD CONSTRAINT cliente_codigo_externo_check CHECK (codigo_externo ~ '^[A-Za-z0-9._-]+$');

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
