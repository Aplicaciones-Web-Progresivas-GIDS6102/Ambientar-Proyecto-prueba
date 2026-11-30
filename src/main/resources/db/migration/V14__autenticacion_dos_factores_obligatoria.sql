-- =====================================================================================
-- V14: Autenticación de dos factores (2FA) obligatoria en el inicio de sesión
-- Migración ADITIVA e IDEMPOTENTE.
--
-- usuarios.correo_2fa_habilitado : el usuario verificó su correo y recibe ahí un código en cada inicio de
--                                  sesión (segundo mecanismo, además de Google Authenticator / TOTP).
-- codigos_2fa                    : códigos de un solo uso enviados por correo (solo se guarda su hash BCrypt).
--   proposito: LOGIN (verificar el acceso), CONFIGURACION (activar el 2FA obligatorio antes del primer acceso),
--              GESTION (activar/desactivar el 2FA por correo desde la sesión).
-- =====================================================================================

ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS correo_2fa_habilitado BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS codigos_2fa (
    id               BIGSERIAL PRIMARY KEY,
    usuario_id       BIGINT       NOT NULL REFERENCES usuarios (id),
    codigo_hash      VARCHAR(100) NOT NULL,
    proposito        VARCHAR(20)  NOT NULL,
    intentos         INTEGER      NOT NULL DEFAULT 0,
    consumido        BOOLEAN      NOT NULL DEFAULT FALSE,
    fecha_expiracion TIMESTAMP    NOT NULL,
    fecha_creacion   TIMESTAMP    NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_codigos_2fa_usuario ON codigos_2fa (usuario_id, proposito, consumido);
