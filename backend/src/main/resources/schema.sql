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
