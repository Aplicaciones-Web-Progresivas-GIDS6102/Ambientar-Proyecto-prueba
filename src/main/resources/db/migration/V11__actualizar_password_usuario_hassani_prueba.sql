-- =============================================================================
-- MIGRACIÓN V11: ESTABLECER CONTRASEÑA VIGENTE PARA EL USUARIO 'hassani.prueba'
-- V10 insertó el usuario con un hash cuya contraseña ya no se conoce. En lugar de
-- editar una migración que pudo haberse aplicado, esta migración fija el hash vigente.
-- Solo se guarda el hash BCrypt; la contraseña no está en el repositorio.
-- =============================================================================

UPDATE usuarios
SET password_hash = '$2a$10$lbuQx8mIVZzdlFNYT2ShKO3TLFezBnxzal78qWpzuyFnSKeRECNxG',
    activo = true,
    intentos_fallidos = 0,
    bloqueado = false,
    fecha_actualizacion = NOW()
WHERE username = 'hassani.prueba';
