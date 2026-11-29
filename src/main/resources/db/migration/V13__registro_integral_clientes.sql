-- =====================================================================================
-- V13: Registro integral de clientes (catálogos, código postal, claves y comprobantes)
-- Migración ADITIVA e IDEMPOTENTE: solo crea tablas/columnas si no existen e inserta
-- semillas con ON CONFLICT DO NOTHING. No modifica ni elimina datos existentes.
-- =====================================================================================

-- 1. Catálogo de profesiones / ocupaciones
--    Fuente: INEGI, Sistema Nacional de Clasificación de Ocupaciones (SINCO) 2019,
--    grupos principales (2 dígitos) agrupados por división (1 dígito), tal como se publican en
--    "ENOE. Clasificaciones. Edición 2023" (INEGI).
CREATE TABLE IF NOT EXISTS catalogo_profesiones (
    id              BIGSERIAL PRIMARY KEY,
    clave           VARCHAR(10)  NOT NULL UNIQUE,
    nombre          VARCHAR(200) NOT NULL,
    division_clave  VARCHAR(2)   NOT NULL,
    division_nombre VARCHAR(200) NOT NULL,
    fuente          VARCHAR(100) NOT NULL DEFAULT 'INEGI SINCO 2019',
    orden           INTEGER      NOT NULL DEFAULT 0,
    activo          BOOLEAN      NOT NULL DEFAULT TRUE
);

INSERT INTO catalogo_profesiones (clave, nombre, division_clave, division_nombre, orden) VALUES
('11', 'Funcionarios y altas autoridades de los sectores público, privado y social', '1', 'Funcionarios, directores y jefes', 11),
('12', 'Directores y gerentes en servicios financieros, legales, administrativos y sociales', '1', 'Funcionarios, directores y jefes', 12),
('13', 'Directores y gerentes en producción, tecnología y transporte', '1', 'Funcionarios, directores y jefes', 13),
('14', 'Directores y gerentes de ventas, restaurantes, hoteles y otros establecimientos', '1', 'Funcionarios, directores y jefes', 14),
('15', 'Coordinadores y jefes de área en servicios financieros, administrativos y sociales', '1', 'Funcionarios, directores y jefes', 15),
('16', 'Coordinadores y jefes de área en producción y tecnología', '1', 'Funcionarios, directores y jefes', 16),
('17', 'Coordinadores y jefes de área de ventas, restaurantes, hoteles y otros establecimientos', '1', 'Funcionarios, directores y jefes', 17),
('19', 'Otros directores, funcionarios, gerentes, coordinadores y jefes de área, no clasificados anteriormente', '1', 'Funcionarios, directores y jefes', 19),
('21', 'Profesionistas en ciencias económico-administrativas, ciencias sociales, humanistas y en artes', '2', 'Profesionistas y técnicos', 21),
('22', 'Investigadores y profesionistas en ciencias exactas, biológicas, ingeniería, informática y en telecomunicaciones', '2', 'Profesionistas y técnicos', 22),
('23', 'Profesores y especialistas en docencia', '2', 'Profesionistas y técnicos', 23),
('24', 'Médicos, enfermeras y otros especialistas en salud', '2', 'Profesionistas y técnicos', 24),
('25', 'Auxiliares y técnicos en ciencias económico-administrativas, ciencias sociales, humanistas y en artes', '2', 'Profesionistas y técnicos', 25),
('26', 'Auxiliares y técnicos en ciencias exactas, biológicas, ingeniería, informática y en telecomunicaciones', '2', 'Profesionistas y técnicos', 26),
('27', 'Auxiliares y técnicos en educación, instructores y capacitadores', '2', 'Profesionistas y técnicos', 27),
('28', 'Enfermeras, técnicos en medicina y trabajadores de apoyo en salud', '2', 'Profesionistas y técnicos', 28),
('29', 'Otros profesionistas y técnicos, no clasificados anteriormente', '2', 'Profesionistas y técnicos', 29),
('31', 'Supervisores de personal de apoyo administrativo, secretarias, capturistas, cajeros y trabajadores de control de archivo y transporte', '3', 'Trabajadores auxiliares en actividades administrativas', 31),
('32', 'Supervisores y trabajadores que brindan y manejan información', '3', 'Trabajadores auxiliares en actividades administrativas', 32),
('39', 'Otros trabajadores auxiliares en actividades administrativas, no clasificadas anteriormente', '3', 'Trabajadores auxiliares en actividades administrativas', 39),
('41', 'Comerciantes en establecimientos', '4', 'Comerciantes, empleados en ventas y agentes de ventas', 41),
('42', 'Empleados de ventas en establecimientos', '4', 'Comerciantes, empleados en ventas y agentes de ventas', 42),
('43', 'Trabajadores en servicios de alquiler', '4', 'Comerciantes, empleados en ventas y agentes de ventas', 43),
('49', 'Otros comerciantes, empleados en ventas y agentes de ventas en establecimientos, no clasificados anteriormente', '4', 'Comerciantes, empleados en ventas y agentes de ventas', 49),
('51', 'Trabajadores en la preparación y servicio de alimentos y bebidas, así como en servicios de esparcimiento y de hotelería', '5', 'Trabajadores en servicios personales y vigilancia', 51),
('52', 'Trabajadores en cuidados personales y del hogar', '5', 'Trabajadores en servicios personales y vigilancia', 52),
('53', 'Trabajadores en servicios de protección y vigilancia', '5', 'Trabajadores en servicios personales y vigilancia', 53),
('54', 'Trabajadores de la Armada, Ejército y Fuerza Aérea', '5', 'Trabajadores en servicios personales y vigilancia', 54),
('61', 'Trabajadores en actividades agrícolas y ganaderas', '6', 'Trabajadores en actividades agrícolas, ganaderas, forestales, caza y pesca', 61),
('62', 'Trabajadores en actividades pesqueras, forestales, caza y similares', '6', 'Trabajadores en actividades agrícolas, ganaderas, forestales, caza y pesca', 62),
('63', 'Operadores de maquinaria agropecuaria y forestal', '6', 'Trabajadores en actividades agrícolas, ganaderas, forestales, caza y pesca', 63),
('71', 'Trabajadores en la extracción y la edificación de construcciones', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 71),
('72', 'Artesanos y trabajadores en el tratamiento y elaboración de productos de metal', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 72),
('73', 'Artesanos y trabajadores en la elaboración de productos de madera, papel, textiles y de cuero y piel', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 73),
('74', 'Artesanos y trabajadores en la elaboración de productos de hule, caucho, plásticos y de sustancias químicas', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 74),
('75', 'Trabajadores en la elaboración y procesamiento de alimentos, bebidas y productos de tabaco', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 75),
('76', 'Artesanos y trabajadores en la elaboración de productos de cerámica, vidrio, azulejo y similares', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 76),
('79', 'Otros trabajadores artesanales no clasificados anteriormente', '7', 'Trabajadores artesanales, en la construcción y otros oficios', 79),
('81', 'Operadores de instalaciones y maquinaria industrial', '8', 'Operadores de maquinaria industrial, ensambladores, choferes y conductores de transporte', 81),
('82', 'Ensambladores y montadores de herramientas, maquinaria, productos metálicos y electrónicos', '8', 'Operadores de maquinaria industrial, ensambladores, choferes y conductores de transporte', 82),
('83', 'Conductores de transporte y de maquinaria móvil', '8', 'Operadores de maquinaria industrial, ensambladores, choferes y conductores de transporte', 83),
('89', 'Otros operadores de maquinaria industrial, ensambladores y conductores de transporte, no clasificados anteriormente', '8', 'Operadores de maquinaria industrial, ensambladores, choferes y conductores de transporte', 89),
('91', 'Trabajadores de apoyo en actividades agropecuarias, forestales, pesca y caza', '9', 'Trabajadores en actividades elementales y de apoyo', 91),
('92', 'Trabajadores de apoyo en la minería, construcción e industria', '9', 'Trabajadores en actividades elementales y de apoyo', 92),
('93', 'Ayudantes de conductores de transporte, conductores de transporte de tracción humana y animal y cargadores', '9', 'Trabajadores en actividades elementales y de apoyo', 93),
('94', 'Ayudantes en la preparación de alimentos', '9', 'Trabajadores en actividades elementales y de apoyo', 94),
('95', 'Vendedores ambulantes', '9', 'Trabajadores en actividades elementales y de apoyo', 95),
('96', 'Trabajadores domésticos, de limpieza, planchadores y otros trabajadores de limpieza', '9', 'Trabajadores en actividades elementales y de apoyo', 96),
('97', 'Trabajadores de paquetería, de apoyo para espectáculos, mensajeros y repartidores de mercancías', '9', 'Trabajadores en actividades elementales y de apoyo', 97),
('98', 'Otros trabajadores en actividades elementales y de apoyo, no clasificados anteriormente', '9', 'Trabajadores en actividades elementales y de apoyo', 98)
ON CONFLICT (clave) DO NOTHING;

-- 2. Tabulador de rangos salariales (ingreso mensual en MXN). Catálogo único de negocio.
CREATE TABLE IF NOT EXISTS catalogo_rangos_salariales (
    id           BIGSERIAL PRIMARY KEY,
    clave        VARCHAR(20)    NOT NULL UNIQUE,
    descripcion  VARCHAR(100)   NOT NULL,
    monto_minimo NUMERIC(15, 2) NOT NULL,
    monto_maximo NUMERIC(15, 2),
    orden        INTEGER        NOT NULL DEFAULT 0,
    activo       BOOLEAN        NOT NULL DEFAULT TRUE
);

INSERT INTO catalogo_rangos_salariales (clave, descripcion, monto_minimo, monto_maximo, orden) VALUES
('RS01', 'Hasta $10,000.00 MXN', 0.01, 10000.00, 1),
('RS02', 'De $10,000.01 a $20,000.00 MXN', 10000.01, 20000.00, 2),
('RS03', 'De $20,000.01 a $35,000.00 MXN', 20000.01, 35000.00, 3),
('RS04', 'De $35,000.01 a $50,000.00 MXN', 35000.01, 50000.00, 4),
('RS05', 'De $50,000.01 a $80,000.00 MXN', 50000.01, 80000.00, 5),
('RS06', 'Más de $80,000.00 MXN', 80000.01, NULL, 6)
ON CONFLICT (clave) DO NOTHING;

-- 3. Catálogo de códigos postales (SEPOMEX - Correos de México).
--    Se llena con el importador del backend a partir del archivo oficial CPdescarga.txt.
CREATE TABLE IF NOT EXISTS codigos_postales (
    id                BIGSERIAL PRIMARY KEY,
    codigo_postal     VARCHAR(5)   NOT NULL,
    asentamiento      VARCHAR(255) NOT NULL,
    tipo_asentamiento VARCHAR(100),
    municipio         VARCHAR(255) NOT NULL,
    estado            VARCHAR(255) NOT NULL,
    ciudad            VARCHAR(255),
    zona              VARCHAR(50),
    clave_estado      VARCHAR(5),
    clave_municipio   VARCHAR(5),
    id_asentamiento   VARCHAR(10)
);
CREATE INDEX IF NOT EXISTS idx_codigos_postales_cp ON codigos_postales (codigo_postal);

-- 4. Columnas nuevas (nulas para no afectar registros existentes)
ALTER TABLE clientes ADD COLUMN IF NOT EXISTS entidad_nacimiento VARCHAR(2);
ALTER TABLE domicilio ADD COLUMN IF NOT EXISTS ciudad VARCHAR(255);
ALTER TABLE domicilio ADD COLUMN IF NOT EXISTS localidad VARCHAR(255);
ALTER TABLE informacion_laboral ADD COLUMN IF NOT EXISTS profesion_clave VARCHAR(10);
ALTER TABLE informacion_laboral ADD COLUMN IF NOT EXISTS rango_salarial_clave VARCHAR(20);
ALTER TABLE gestopago_transacciones ADD COLUMN IF NOT EXISTS num_autorizacion VARCHAR(50);
