-- =============================================================================
-- MIGRACIÓN V9: CONFIGURAR USUARIO 'lizeth' CON CONTRASEÑA 'linux123'
-- =============================================================================

DO $$
DECLARE
    v_nacionalidad_id BIGINT;
    v_estado_civil_id BIGINT;
    v_estatus_cuenta_id BIGINT;
    v_cliente_id BIGINT;
    v_cuenta_id BIGINT;
    -- Hash BCrypt de 'linux123'
    v_hash CONSTANT VARCHAR := '$2a$10$mCy5cmXweH.j0wLiwSeOIOqLdMbVS4F5DpinZRb3Y3SzsagGx7eji';
BEGIN
    -- 1. Obtener o crear cliente base (rmm.che@gmail.com)
    SELECT id INTO v_cliente_id FROM clientes WHERE correo = 'rmm.che@gmail.com' LIMIT 1;

    IF v_cliente_id IS NULL THEN
        SELECT id INTO v_nacionalidad_id FROM paises WHERE codigo_iso = 'MEX' LIMIT 1;
        IF v_nacionalidad_id IS NULL THEN
            INSERT INTO paises (nombre, codigo_iso, activo) VALUES ('MÉXICO', 'MEX', true) RETURNING id INTO v_nacionalidad_id;
        END IF;

        SELECT id INTO v_estado_civil_id FROM estado_civil WHERE descripcion = 'SOLTERO(A)' LIMIT 1;
        IF v_estado_civil_id IS NULL THEN
            INSERT INTO estado_civil (descripcion, activo) VALUES ('SOLTERO(A)', true) RETURNING id INTO v_estado_civil_id;
        END IF;

        INSERT INTO clientes (
            nombre, apellido_paterno, apellido_materno, fecha_nacimiento,
            curp, rfc, sexo, nacionalidad_id, estado_civil_id, correo,
            telefono_movil, activo, fecha_creacion, fecha_actualizacion
        ) VALUES (
            'LIZETH', 'RAMIREZ', 'HERNANDEZ', '1995-05-15',
            'RAML950515HMCRGR01', 'RAML950515XX1', 'F', v_nacionalidad_id, v_estado_civil_id, 'rmm.che@gmail.com',
            '4771234567', true, NOW(), NOW()
        ) RETURNING id INTO v_cliente_id;
    ELSE
        UPDATE clientes SET nombre = 'LIZETH', activo = true, fecha_actualizacion = NOW() WHERE id = v_cliente_id;
    END IF;

    -- 2. Asegurar cuenta activa y saldo
    SELECT id INTO v_estatus_cuenta_id FROM estatus_cuenta WHERE nombre = 'ACTIVA' LIMIT 1;
    IF v_estatus_cuenta_id IS NULL THEN
        INSERT INTO estatus_cuenta (nombre, descripcion, activo) VALUES ('ACTIVA', 'Cuenta Activa', true) RETURNING id INTO v_estatus_cuenta_id;
    END IF;

    SELECT id INTO v_cuenta_id FROM cuentas WHERE cliente_id = v_cliente_id LIMIT 1;
    IF v_cuenta_id IS NULL THEN
        INSERT INTO cuentas (
            cliente_id, numero_cuenta, estatus_cuenta_id, fecha_creacion, fecha_actualizacion
        ) VALUES (
            v_cliente_id, '4000123456', v_estatus_cuenta_id, NOW(), NOW()
        ) RETURNING id INTO v_cuenta_id;
    END IF;

    IF NOT EXISTS (SELECT 1 FROM saldos WHERE cuenta_id = v_cuenta_id) THEN
        INSERT INTO saldos (
            cuenta_id, saldo_disponible, saldo_contable, moneda, fecha_actualizacion
        ) VALUES (
            v_cuenta_id, 2500.00, 2500.00, 'MXN', NOW()
        );
    END IF;

    -- 3. Crear o actualizar el usuario 'lizeth' con contraseña 'linux123'
    IF EXISTS (SELECT 1 FROM usuarios WHERE username = 'lizeth') THEN
        UPDATE usuarios
        SET password_hash = v_hash,
            activo = true,
            intentos_fallidos = 0,
            bloqueado = false,
            fecha_actualizacion = NOW()
        WHERE username = 'lizeth';
    ELSIF EXISTS (SELECT 1 FROM usuarios WHERE cliente_id = v_cliente_id) THEN
        UPDATE usuarios
        SET username = 'lizeth',
            password_hash = v_hash,
            activo = true,
            intentos_fallidos = 0,
            bloqueado = false,
            fecha_actualizacion = NOW()
        WHERE cliente_id = v_cliente_id;
    ELSE
        INSERT INTO usuarios (
            cliente_id, username, password_hash, activo, intentos_fallidos, bloqueado, fecha_creacion, fecha_actualizacion
        ) VALUES (
            v_cliente_id, 'lizeth', v_hash, true, 0, false, NOW(), NOW()
        );
    END IF;
END $$;
