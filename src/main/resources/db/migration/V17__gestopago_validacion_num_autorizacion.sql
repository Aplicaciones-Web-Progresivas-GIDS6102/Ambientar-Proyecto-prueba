-- NUM_AUTORIZACION que devuelve GestoPago en la validación de origen (getProductList.do), guardado con la transacción
-- para mostrarlo en el comprobante tal como llegó (p. ej. -1). Migración aditiva e idempotente.

ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS validacion_num_autorizacion VARCHAR(50);
