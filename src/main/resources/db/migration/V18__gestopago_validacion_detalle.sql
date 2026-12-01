-- Detalle de la respuesta de validación de origen de GestoPago para explicarlo al cliente (ticket y correo):
-- IP desde la que se hizo la solicitud, código de dispositivo y distribuidor. NO se guarda la lista de IP autorizadas.
-- Migración aditiva e idempotente.

ALTER TABLE gestopago_validaciones_servicio ADD COLUMN IF NOT EXISTS codigo_dispositivo VARCHAR(50);
ALTER TABLE gestopago_validaciones_servicio ADD COLUMN IF NOT EXISTS ip_origen VARCHAR(45);

ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_id_distribuidor VARCHAR(20);
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_dispositivo VARCHAR(50);
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_ip VARCHAR(45);
