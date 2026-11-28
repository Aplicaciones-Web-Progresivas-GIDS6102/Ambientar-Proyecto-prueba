-- =============================================================================
-- MIGRACIÓN V12: SOPORTE DE GOOGLE AUTHENTICATOR (TOTP) EN EL LOGIN
-- totp_secret      : secreto Base32 cifrado con AES (nunca en texto plano).
-- totp_habilitado  : true solo después de confirmar un código válido desde la app.
-- totp_ultimo_paso : último intervalo de 30 s aceptado, para impedir reutilizar un código.
-- =============================================================================

ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS totp_secret VARCHAR(255);
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS totp_habilitado BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE usuarios ADD COLUMN IF NOT EXISTS totp_ultimo_paso BIGINT;
