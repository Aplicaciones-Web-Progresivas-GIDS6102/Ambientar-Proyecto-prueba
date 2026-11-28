-- =============================================================================
-- MIGRACIÓN V10: NUEVO REGISTRO DE PRUEBA (CLIENTE, DOMICILIO, INFORMACIÓN LABORAL,
-- CUENTA, SALDO Y USUARIO DE ACCESO)
-- Replica lo que producen POST /api/v1/clientes y POST /auth/register.
-- Usuario: hassani.prueba. La contraseña NO se guarda en este archivo; solo su hash BCrypt.
-- =============================================================================

DO $$
DECLARE
    v_nacionalidad_id   BIGINT;
    v_estado_civil_id   BIGINT;
    v_estatus_cuenta_id BIGINT;
    v_cliente_id        BIGINT;
    v_cuenta_id         BIGINT;
    -- Hash BCrypt (cost 10) de la contraseña de prueba entregada al responsable del proyecto
    v_hash CONSTANT VARCHAR := '$2a$10$hbQw84KhXLM2TzITOJTm7.EYpL03qmsk17ukasGwJ4EJugW8Gwlte';
BEGIN
    -- 1. Catálogos base (solo se crean si faltan, igual que en V8 y V9)
    SELECT id INTO v_nacionalidad_id FROM paises WHERE codigo_iso = 'MEX' LIMIT 1;
    IF v_nacionalidad_id IS NULL THEN
        INSERT INTO paises (nombre, codigo_iso, activo) VALUES ('MÉXICO', 'MEX', true) RETURNING id INTO v_nacionalidad_id;
    END IF;

    SELECT id INTO v_estado_civil_id FROM estado_civil WHERE descripcion = 'SOLTERO(A)' LIMIT 1;
    IF v_estado_civil_id IS NULL THEN
        INSERT INTO estado_civil (descripcion, activo) VALUES ('SOLTERO(A)', true) RETURNING id INTO v_estado_civil_id;
    END IF;

    SELECT id INTO v_estatus_cuenta_id FROM estatus_cuenta WHERE nombre = 'ACTIVA' LIMIT 1;
    IF v_estatus_cuenta_id IS NULL THEN
        INSERT INTO estatus_cuenta (nombre, descripcion, activo) VALUES ('ACTIVA', 'Cuenta Activa', true) RETURNING id INTO v_estatus_cuenta_id;
    END IF;

    -- 2. Cliente (se reutiliza si ya existe por CURP o correo)
    SELECT id INTO v_cliente_id FROM clientes
     WHERE curp = 'HAPD900115HDFRRS09' OR correo = 'hassani.prueba.demo@example.com'
     LIMIT 1;
    IF v_cliente_id IS NULL THEN
        INSERT INTO clientes (
            nombre, apellido_paterno, apellido_materno, fecha_nacimiento,
            curp, rfc, sexo, nacionalidad_id, estado_civil_id, correo,
            telefono_movil, activo, fecha_creacion, fecha_actualizacion
        ) VALUES (
            'HASSANI', 'PRUEBA', 'DEMO', '1990-01-15',
            'HAPD900115HDFRRS09', 'HAPD900115K4P', 'M', v_nacionalidad_id, v_estado_civil_id, 'hassani.prueba.demo@example.com',
            '5512345679', true, NOW(), NOW()
        ) RETURNING id INTO v_cliente_id;
    END IF;

    -- 3. Domicilio (relación 1:1 con el cliente)
    IF NOT EXISTS (SELECT 1 FROM domicilio WHERE cliente_id = v_cliente_id) THEN
        INSERT INTO domicilio (
            cliente_id, calle, numero_exterior, numero_interior, colonia, municipio, estado, codigo_postal, pais_id
        ) VALUES (
            v_cliente_id, 'Avenida Insurgentes', '100', '4B', 'Del Valle', 'Benito Juárez', 'Ciudad de México', '03100', v_nacionalidad_id
        );
    END IF;

    -- 4. Información laboral (relación 1:1 con el cliente)
    IF NOT EXISTS (SELECT 1 FROM informacion_laboral WHERE cliente_id = v_cliente_id) THEN
        INSERT INTO informacion_laboral (cliente_id, ocupacion, empresa, ingreso_mensual)
        VALUES (v_cliente_id, 'Desarrollador de software', 'Empresa de prueba', 25000.00);
    END IF;

    -- 5. Cuenta bancaria (prefijo 4000, igual que CuentaServiceImpl)
    SELECT id INTO v_cuenta_id FROM cuentas WHERE cliente_id = v_cliente_id LIMIT 1;
    IF v_cuenta_id IS NULL THEN
        INSERT INTO cuentas (
            cliente_id, numero_cuenta, estatus_cuenta_id, fecha_creacion, fecha_actualizacion
        ) VALUES (
            v_cliente_id, '4000789012', v_estatus_cuenta_id, NOW(), NOW()
        ) RETURNING id INTO v_cuenta_id;
    END IF;

    -- 6. Saldo inicial de prueba (2,500.00 MXN, para probar pagos de GestoPago)
    IF NOT EXISTS (SELECT 1 FROM saldos WHERE cuenta_id = v_cuenta_id) THEN
        INSERT INTO saldos (
            cuenta_id, saldo_disponible, saldo_contable, moneda, fecha_actualizacion
        ) VALUES (
            v_cuenta_id, 2500.00, 2500.00, 'MXN', NOW()
        );
    END IF;

    -- 7. Usuario de acceso (un cliente tiene como máximo un usuario; username único)
    IF NOT EXISTS (SELECT 1 FROM usuarios WHERE username = 'hassani.prueba')
       AND NOT EXISTS (SELECT 1 FROM usuarios WHERE cliente_id = v_cliente_id) THEN
        INSERT INTO usuarios (
            cliente_id, username, password_hash, activo, intentos_fallidos, bloqueado, fecha_creacion, fecha_actualizacion
        ) VALUES (
            v_cliente_id, 'hassani.prueba', v_hash, true, 0, false, NOW(), NOW()
        );
    END IF;
END $$;
