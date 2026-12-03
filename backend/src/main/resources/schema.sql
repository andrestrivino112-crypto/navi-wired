CREATE TABLE IF NOT EXISTS cliente (
    id BIGSERIAL PRIMARY KEY,
    nombre VARCHAR(80) NOT NULL,
    apellido VARCHAR(80) NOT NULL,
    correo VARCHAR(120) NOT NULL UNIQUE,
    telefono VARCHAR(20) NOT NULL DEFAULT ''
);

CREATE TABLE IF NOT EXISTS usuario (
    id BIGSERIAL PRIMARY KEY,
    alias VARCHAR(32) NOT NULL UNIQUE,
    correo VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(256) NOT NULL,
    descripcion VARCHAR(240) NOT NULL DEFAULT '',
    preferencias JSONB NOT NULL DEFAULT '{"crt":0,"sonido":false,"acento":"azul","animaciones":true}',
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE TABLE IF NOT EXISTS publicacion (
    id BIGSERIAL PRIMARY KEY,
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
    id BIGSERIAL PRIMARY KEY,
    usuario_id BIGINT NOT NULL REFERENCES usuario(id),
    rol VARCHAR(12) NOT NULL CHECK (rol IN ('user','assistant')),
    contenido VARCHAR(2000) NOT NULL,
    proveedor VARCHAR(16) NOT NULL CHECK (proveedor IN ('usuario','reglas','ollama')),
    aviso VARCHAR(240) NOT NULL DEFAULT '',
    creado_en TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
-- Feed limitado y lectura del historial propio por orden estable.
CREATE INDEX IF NOT EXISTS publicacion_reciente_idx ON publicacion (id DESC);
CREATE INDEX IF NOT EXISTS chat_usuario_idx ON chat_mensaje (usuario_id, id DESC);

-- Migraciones aditivas: preservan las cuentas y conversaciones existentes.
ALTER TABLE chat_mensaje ALTER COLUMN contenido TYPE VARCHAR(8000);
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

-- Red social: el directorio académico cliente permanece independiente.
CREATE TABLE IF NOT EXISTS amistad (
    id BIGSERIAL PRIMARY KEY,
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
    id BIGSERIAL PRIMARY KEY,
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
       OR (tipo='voz' AND adjunto IS NOT NULL AND octet_length(adjunto) BETWEEN 1 AND 8388608 AND mime IS NOT NULL AND mime='audio/mp4' AND duracion_ms IS NOT NULL AND duracion_ms BETWEEN 1 AND 60500))
);
CREATE INDEX IF NOT EXISTS amistad_destino_idx ON amistad(destinatario_id,estado);
CREATE INDEX IF NOT EXISTS amistad_origen_idx ON amistad(solicitante_id,estado);
CREATE INDEX IF NOT EXISTS dm_conversacion_idx ON mensaje_directo(amistad_id,id DESC);
CREATE INDEX IF NOT EXISTS dm_sin_leer_idx ON mensaje_directo(amistad_id,emisor_id) WHERE leido_en IS NULL;
