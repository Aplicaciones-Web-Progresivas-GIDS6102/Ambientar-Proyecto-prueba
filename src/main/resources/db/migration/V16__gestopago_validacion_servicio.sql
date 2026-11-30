-- Resultado de validación de origen que devuelve GestoPago en getProductList.do (MENSAJE/CODIGO y TEXTO:
-- validationCompleted, isValid, message, NUM_AUTORIZACION, idDistribuidor). No se guardan IPs ni datos del dispositivo.
-- Migración aditiva e idempotente: tabla nueva y columnas que admiten nulos.

CREATE TABLE IF NOT EXISTS gestopago_validaciones_servicio (
    id                    BIGSERIAL PRIMARY KEY,
    codigo_respuesta      VARCHAR(10),
    validacion_completada BOOLEAN,
    valido                BOOLEAN,
    mensaje               VARCHAR(255),
    num_autorizacion      VARCHAR(50),
    id_distribuidor       VARCHAR(20),
    fecha_consulta        TIMESTAMP NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_gp_validaciones_fecha ON gestopago_validaciones_servicio (fecha_consulta);

ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_codigo VARCHAR(10);
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_valida BOOLEAN;
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_completada BOOLEAN;
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_mensaje VARCHAR(255);
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_fecha TIMESTAMP;
