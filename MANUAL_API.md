# Manual de uso de la API

Guía para iniciar el servicio y probar sus endpoints. Está actualizada al código vigente (27/11/2026). La colección de Postman está en `postman/GestoPago_Pagos.postman_collection.json`.

## 1. Preparación

- **Base de datos.** La aplicación toma la URL de conexión en este orden: `SPRING_DATASOURCE_URL`, `DATABASE_URL` y, al final, `spring.datasource.url` de `application.properties`. Para trabajar con otra base, define `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME` y `SPRING_DATASOURCE_PASSWORD`.
- **Migraciones.** Flyway aplica automáticamente `V1` a `V10` al arrancar. No edites migraciones ya aplicadas; agrega una nueva.
- **Arranque.** En Windows: `gradlew.bat bootRun`. En Linux o Docker: `./gradlew bootRun`. Puerto `8080` (o la variable `PORT`).
- **Swagger.** `http://localhost:8080/swagger-ui/index.html`
- **Postman.** Importa `postman/GestoPago_Pagos.postman_collection.json` y ajusta `baseUrl` (por defecto `http://localhost:8080`).
- Envía siempre `Content-Type: application/json` en los cuerpos JSON.

## 2. Formato de respuestas y códigos HTTP

Todas las respuestas de error usan el mismo formato estándar:

```json
{ "codigo": 404, "mensaje": "No se encontró el cliente con ID: 99" }
```

Cuando falla la validación del cuerpo (`@Valid`), `codigo` es `1` y el mensaje lista los campos inválidos:

```json
{ "codigo": 1, "mensaje": "Datos no validos: {correo=El correo electrónico debe ser una dirección válida.}" }
```

| HTTP | Cuándo ocurre |
|---|---|
| 400 | Validación fallida, JSON mal formado, parámetro con formato inválido o regla de negocio (menor de edad, cuenta bloqueada) |
| 401 | Falta el token, es inválido o expiró; la sesión se cerró por inactividad; credenciales incorrectas en el login |
| 403 | Acceso denegado |
| 404 | Recurso inexistente (cliente, cuenta o ruta) |
| 405 | Método HTTP no permitido para esa ruta |
| 409 | CURP, RFC, correo o username duplicados; conflicto de integridad |
| 415 | `Content-Type` distinto de `application/json` |
| 422 | Saldo insuficiente o rechazo del proveedor de pagos |
| 500 | Error inesperado. La respuesta no expone detalles internos; revisa los logs |
| 502 / 503 | Respuesta inválida o servicio externo (GestoPago) no disponible |

## 3. Flujo recomendado

1. **POST** `/api/v1/registro` (recomendado, sección 4.4): en un solo envío y una sola transacción crea cliente, domicilio, información laboral, cuenta, saldo inicial (`cuenta.saldo-inicial`, 1,000.00 MXN) y usuario con contraseña BCrypt.
   - Flujo anterior, que se conserva por compatibilidad: **POST** `/api/v1/clientes` y luego **POST** `/auth/register` con el `clienteId`.
2. **POST** `/auth/login` con el correo y la contraseña. **La contraseña sola nunca da acceso**: la respuesta trae un `tokenPendiente` y hay que completar el segundo factor (sección 5.3) para recibir el `token`.
3. En las rutas protegidas envía `Authorization: Bearer <token>`.

Reglas de sesión:

- El token dura 24 horas (`expiresInSeconds: 86400`).
- La sesión se cierra tras **5 minutos sin actividad** (`jwt.session-inactivity-minutes`). Cada petición autenticada la renueva.
- Un nuevo inicio de sesión cierra las sesiones previas del mismo usuario.
- Cinco intentos fallidos bloquean el usuario. Cuentan las contraseñas incorrectas y los códigos de segundo factor incorrectos, y el contador solo se reinicia al completar ambos factores. No hay desbloqueo automático.
- Los tokens emitidos antes del 2FA obligatorio (sin el claim `tipo=ACCESO`) dejaron de ser válidos: hay que iniciar sesión de nuevo.

## 4. Clientes

Las rutas están disponibles bajo `/api/v1/clientes` y `/clientes`. Los ejemplos usan `/api/v1/clientes`.

### 4.1 Crear cliente

**POST** `/api/v1/clientes` · Pública · Responde `201 Created`

```json
{
  "nombre": "Maria",
  "segundoNombre": "Elena",
  "apellidoPaterno": "Garcia",
  "apellidoMaterno": "Lopez",
  "fechaNacimiento": "1990-01-15",
  "curp": "GODE900115MDFRRL09",
  "rfc": "GODE9001151A2",
  "sexo": "F",
  "nacionalidad": "MEXICANA",
  "estadoCivil": "SOLTERO(A)",
  "correo": "maria.garcia.demo@example.com",
  "telefonoMovil": "5512345678",
  "telefonoAlternativo": "5555551234",
  "informacionLaboral": {
    "ocupacion": "Ingeniera",
    "empresa": "Empresa de ejemplo",
    "ingresoMensual": 25000.00
  },
  "domicilio": {
    "calle": "Avenida Insurgentes",
    "numeroExterior": "123",
    "numeroInterior": "4B",
    "colonia": "Del Valle",
    "municipio": "Benito Juarez",
    "estado": "Ciudad de Mexico",
    "codigoPostal": "03100",
    "pais": "MEXICO"
  }
}
```

Reglas de validación:

- Nombre, apellido paterno y apellido materno: entre **3 y 62** caracteres, solo letras (acentos, ñ, ü) separadas por un espacio, sin espacios al inicio, al final ni dobles. El segundo nombre es opcional, con las mismas reglas.
- `entidadNacimiento`: clave RENAPO de 2 letras (`AS` … `ZS`, `NE`). Obligatoria en el registro integral.
- `fechaNacimiento` en formato `AAAA-MM-DD`. El cliente debe ser mayor de 18 años.
- `curp`: 18 caracteres con formato oficial (sexo `H`, `M` o `X`). `rfc`: 12 caracteres (persona moral) o 13 (persona física).
- `sexo`: `M`, `F` o `X`.
- `correo`: formato `usuario@dominio.ext`, único, sin distinguir mayúsculas.
- `telefonoMovil` (o el alias `movil`): **exactamente 10 dígitos**. `telefonoAlternativo`: opcional, de 10 a 15 dígitos.
- `domicilio` es obligatorio. `codigoPostal` tiene 5 dígitos. Campos opcionales nuevos: `ciudad` y `localidad`.
- `informacionLaboral` acepta además `profesionClave` y `rangoSalarialClave` (obligatorios en el registro integral).
- `informacionLaboral` es opcional. `ingresoMensual` debe ser mayor que cero. También se aceptan los campos planos `ocupacion`, `empresa` e `ingresoMensual`.
- El alta **no** crea credenciales. Para eso usa `POST /auth/register`.

Errores: `400` por validación, `409` si la CURP, el RFC o el correo ya existen.

### 4.2 Buscar clientes con filtros combinables

**POST** `/api/v1/clientes/busquedas` · Requiere JWT · El cuerpo es opcional. Sin cuerpo devuelve todos los clientes activos.

```json
{
  "nombre": "Maria",
  "correo": "maria.garcia.demo@example.com",
  "fechaCreacionDesde": "2026-01-01T00:00:00",
  "fechaCreacionHasta": "2026-12-31T23:59:59"
}
```

- `nombre` busca coincidencias parciales. `correo`, `curp` y `rfc` buscan coincidencia exacta.
- Solo devuelve clientes activos.
- No existen rutas `GET` de búsqueda por CURP, RFC o correo: todo se resuelve con este `POST`.
- Si `fechaCreacionDesde` es posterior a `fechaCreacionHasta`, responde `400`.

### 4.3 Dar de baja (baja lógica)

**PATCH** `/api/v1/clientes/baja` · Requiere JWT

```json
{ "id": 1, "motivo": "Solicitud del cliente" }
```

Marca el cliente como inactivo, guarda la fecha de baja y desactiva sus cuentas. No borra registros. Responde `404` si el cliente no existe y `409` si ya estaba dado de baja.

### 4.4 Registro integral en un solo envío

**POST** `/api/v1/registro` · Pública · Responde `201 Created`

```json
{
  "cliente": {
    "nombre": "Juan",
    "apellidoPaterno": "Pérez",
    "apellidoMaterno": "López",
    "fechaNacimiento": "1990-05-15",
    "sexo": "M",
    "entidadNacimiento": "DF",
    "curp": "PELJ900515HDFRPN07",
    "rfc": "PELJ900515XXX",
    "nacionalidad": "MEXICANA",
    "estadoCivil": "SOLTERO(A)",
    "correo": "juan.perez@example.com",
    "telefonoMovil": "5512345678",
    "informacionLaboral": {
      "ocupacion": "Investigadores y profesionistas en ciencias exactas, biológicas, ingeniería, informática y en telecomunicaciones",
      "profesionClave": "22",
      "empresa": "Empresa de ejemplo",
      "rangoSalarialClave": "RS02",
      "ingresoMensual": 15000.00
    },
    "domicilio": {
      "calle": "Avenida Insurgentes",
      "numeroExterior": "123",
      "colonia": "Del Valle Centro",
      "municipio": "Benito Juárez",
      "estado": "Ciudad de México",
      "ciudad": "Ciudad de México",
      "localidad": "Ciudad de México",
      "codigoPostal": "03100",
      "pais": "MÉXICO"
    }
  },
  "credenciales": {
    "username": "juanp",
    "password": "Rio-Verde_47k",
    "confirmacionPassword": "Rio-Verde_47k"
  }
}
```

Obtén `curp` y `rfc` con `POST /api/v1/catalogos/claves-identidad` (sección 4.5). El `rfc` del ejemplo es ilustrativo: usa el que devuelva ese endpoint.

Reglas adicionales (además de las de la sección 4.1):

- `credenciales.username`: 4 a 50 caracteres (letras, números, `.`, `_`, `-`), único. `password`: debe cumplir la política de contraseñas (sección 5.5). `confirmacionPassword` debe coincidir.
- `entidadNacimiento` y `telefonoMovil` son obligatorios.
- La CURP debe coincidir en sus 16 primeras posiciones con la calculada a partir de nombre, apellidos, fecha, sexo y entidad, y su dígito verificador debe ser correcto. El RFC debe coincidir en sus 10 primeras posiciones y tener un dígito verificador correcto. La homoclave puede diferir (la asignan RENAPO y el SAT).
- `profesionClave` y `rangoSalarialClave` deben existir en los catálogos. `ingresoMensual` debe estar dentro del rango elegido. La `ocupacion` se guarda con el nombre del catálogo.
- Si el catálogo SEPOMEX está cargado, el CP debe existir y `estado`, `municipio` y `colonia` deben corresponder a él. Si no está cargado, se acepta el domicilio capturado.
- Todo ocurre en una transacción: si algo falla, no se guarda nada.

Respuesta `201`:

```json
{
  "codigo": 0,
  "mensaje": "Registro completado. Ya puede iniciar sesión con su correo y contraseña.",
  "data": {
    "clienteId": 15, "usuarioId": 12, "username": "juanp",
    "numeroCuenta": "4000123456", "saldoInicial": 1000.00, "moneda": "MXN",
    "curp": "PELJ900515HDFRPN07", "rfc": "PELJ900515XXX",
    "origenClaves": "CALCULADA_POR_ALGORITMO", "clavesValidadasOficialmente": false
  }
}
```

Errores:

- `400`: por validación (`"Datos no validos: {cliente.nombre=..., credenciales.username=...}"`) o por regla de negocio.
- `404`: el CP no existe en SEPOMEX.
- `409`: la CURP, el RFC, el correo o el usuario ya existen.

### 4.5 Catálogos públicos del registro

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/v1/catalogos/profesiones` | Grupos principales del SINCO 2019 (INEGI), agrupados por división |
| GET | `/api/v1/catalogos/rangos-salariales` | Tabulador de ingreso mensual (`RS01` … `RS06`, MXN) |
| GET | `/api/v1/catalogos/entidades-federativas` | Claves RENAPO de entidad de nacimiento |
| GET | `/api/v1/catalogos/estados-civiles` | Estados civiles activos de la tabla `estado_civil` |
| POST | `/api/v1/catalogos/codigos-postales/consulta` | Cuerpo `{"codigoPostal":"03100"}`. Devuelve estado, municipio, ciudad y colonias. `404` si el CP no existe; `503` si el catálogo SEPOMEX no está cargado |
| POST | `/api/v1/catalogos/municipios/consulta` | Cuerpo `{"claveEntidad":"DF"}` (clave RENAPO). Municipios o alcaldías del estado según el INEGI (tabla `catalogo_municipios`, migración `V15`). Se usa cuando el CP no se puede consultar; el código postal se sigue capturando y validando |
| POST | `/api/v1/catalogos/claves-identidad` | Calcula CURP y RFC. Cuerpo: `nombre`, `segundoNombre`, `apellidoPaterno`, `apellidoMaterno`, `fechaNacimiento`, `sexo`, `entidadNacimiento` |

Todas responden con `GenericResponse` (`codigo: 0` y `data`).

**CURP y RFC calculados, no oficiales.** No hay acceso a un servicio oficial de validación:

- RENAPO solo ofrece la consulta web en gob.mx/curp; sus servicios web son para instituciones públicas autorizadas.
- El SAT no publica una API abierta de validación de RFC.
- Existen intermediarios comerciales con contrato y API key, que no están integrados.

Por eso la respuesta indica `"validadaOficialmente": false`. La posición 17 de la CURP usa el valor por defecto: `0` antes de 2000 y `A` desde 2000.

**Código postal (SEPOMEX).** La fuente es el Catálogo Nacional de Códigos Postales de Correos de México (`CPdescarga.txt`, texto separado por `|`, ISO-8859-1; ~160 mil asentamientos y ~31 mil códigos postales). El archivo se proporciona «para uso particular, sin permitir su distribución a terceros», por eso **no está en el repositorio**: el backend lo descarga solo.

- **Carga automática.** Al arrancar, si la tabla `codigos_postales` está vacía, un hilo en segundo plano descarga el catálogo de la página oficial de exportación de Correos de México (todos los estados, formato TXT) y lo importa por JDBC en lotes, en una sola transacción (tarda unos segundos; no retrasa el arranque). Un candado de PostgreSQL evita que dos instancias carguen a la vez. Si falla, reintenta (`sepomex.descarga.intentos`, por defecto 6, cada `sepomex.descarga.espera-minutos`, por defecto 5). Una vez cargado no vuelve a descargar.
- **Mientras se carga**, `POST /api/v1/catalogos/codigos-postales/consulta` responde `503` con «se está cargando por primera vez» y el formulario ofrece elegir estado y municipio.
- **Archivo local (opcional).** Con `SEPOMEX_ARCHIVO` se importa ese archivo en lugar de descargarlo. Para actualizar el catálogo, vacía la tabla y reinicia.
- Las columnas se localizan por su encabezado (`d_codigo`, `d_asenta`, `d_tipo_asenta`, `D_mnpio`, `d_estado`, `d_ciudad`, `d_zona`, `c_estado`, `c_mnpio`, `id_asenta_cpcons`).

SEPOMEX no publica "localidad" por separado: el frontend propone la ciudad y el usuario puede ajustarla.

## 5. Autenticación

### 5.1 Registrar usuario para un cliente

**POST** `/auth/register` · Pública · Responde `201 Created`

```json
{
  "clienteId": 1,
  "username": "usuario_demo",
  "password": "Rio-Verde_47k"
}
```

- `username`: entre 4 y 50 caracteres, único.
- `password`: debe cumplir la política de contraseñas (sección 5.5). Se guarda cifrada con BCrypt.
- Es el flujo anterior. El frontend ya no lo usa: emplea `POST /api/v1/registro`.
- Responde `404` si el cliente no existe, `409` si el username ya está en uso y `400` si el cliente ya tiene un usuario.
- El `username` ya no se usa para iniciar sesión. Queda como identificador interno único.

### 5.2 Iniciar sesión (primer factor)

**POST** `/auth/login` · Pública

```json
{
  "correo": "maria.garcia.demo@example.com",
  "password": "Rio-Verde_47k"
}
```

- `correo`: el correo electrónico registrado del cliente. Se compara sin distinguir mayúsculas. Por compatibilidad se acepta `username` como alias, con el correo como valor.
- `codigoTotp` (opcional): si el usuario tiene Google Authenticator activo y lo envía válido en la misma petición, se completan ambos factores y se responde `AUTENTICADO`.

La respuesta `200` tiene un `estado`:

| estado | Significado | Qué trae |
|---|---|---|
| `SEGUNDO_FACTOR_REQUERIDO` | Contraseña correcta; el usuario ya tiene un segundo factor | `tokenPendiente`, `metodos` (`TOTP`, `EMAIL`), `metodoSugerido`, `correoEnmascarado`. Si el único método es `EMAIL`, el servidor intenta enviar el código y `correoEnviado` dice si el proveedor lo confirmó (`false` = no se envió; el cliente lo muestra como error y ofrece «Reenviar código») |
| `CONFIGURACION_2FA_REQUERIDA` | Contraseña correcta; el usuario no tiene ningún segundo factor | `tokenPendiente` y `metodos` disponibles para configurar |
| `AUTENTICADO` | Ambos factores validados | `token`, `tokenType`, `username`, `clienteId`, `expiresInSeconds` |

```json
{
  "estado": "SEGUNDO_FACTOR_REQUERIDO",
  "tokenPendiente": "eyJhbGciOi...",
  "tokenPendienteExpiraEnSegundos": 600,
  "metodos": ["TOTP", "EMAIL"],
  "metodoSugerido": "TOTP",
  "correoEnmascarado": "m***o@example.com",
  "mensaje": "Escribe el código de 6 dígitos de Google Authenticator."
}
```

El `tokenPendiente` dura 10 minutos y **no da acceso a ningún endpoint protegido**: el filtro JWT lo rechaza con `401` ("Debe completar la verificación en dos pasos para acceder.").

Errores: `401` si el correo o la contraseña son incorrectos; `400` si la cuenta está bloqueada o inactiva, o si el cliente asociado no está activo.

### 5.3 Segundo factor (obligatorio)

Todas son públicas, reciben el `tokenPendiente` en el cuerpo y responden `401` si ese token expiró o no es válido.

| Método | Ruta | Cuerpo | Respuesta |
|---|---|---|---|
| POST | `/auth/2fa/correo/enviar` | `{tokenPendiente}` | Envía (o reenvía) el código al correo. Espera de 30 s entre envíos y máximo 5 cada 15 min. `503` si el proveedor de correo no confirmó el envío |
| POST | `/auth/2fa/verificar` | `{tokenPendiente, metodo: "TOTP"\|"EMAIL", codigo}` | `AUTENTICADO` con el `token`. Solo en estado `SEGUNDO_FACTOR_REQUERIDO` |
| POST | `/auth/2fa/totp/configurar` | `{tokenPendiente}` | QR (`qrBase64`) y clave de Google Authenticator. Solo en estado `CONFIGURACION_2FA_REQUERIDA` |
| POST | `/auth/2fa/activar` | `{tokenPendiente, metodo, codigo, codigoCorreo?}` | Activa el primer método y responde `AUTENTICADO`. Con `metodo=EMAIL`, `codigo` es el código del correo. Con `metodo=TOTP`, `codigo` es el de la app y además se exige `codigoCorreo` |

Reglas:

- Los códigos se validan siempre en el servidor. Los del correo tienen 6 dígitos, son de un solo uso y vencen en 5 minutos (`brevo.otp.validity-minutes`). Solo se guarda su hash BCrypt en `codigos_2fa`. Cada código admite 5 intentos.
- Los códigos de Google Authenticator no se pueden reutilizar dentro de su ventana de 30 s, y el secreto se guarda cifrado con AES.
- Mensajes de error (`401`): código incorrecto con los intentos restantes, código expirado, intentos agotados y "No hay un código vigente".
- Para activar Google Authenticator antes del primer acceso también se exige el código del correo. Así, quien solo conoce la contraseña no puede vincular su propio autenticador.
- El envío nunca se simula. Si Brevo (o el SMTP de respaldo, si está configurado) no acepta el correo, el código se elimina, la respuesta es `503` con un mensaje claro y no se aplica la espera de reenvío. El código nunca se escribe en la bitácora; solo se registra el `messageId` que devuelve Brevo.
- Lo mismo aplica al OTP de pagos (`/api/v1/gestopago/pagos/solicitar-2fa`): si el correo no sale, el OTP queda invalidado y se responde `503`.

### 5.5 Política de contraseñas

El backend es la autoridad final (`PoliticaContrasena`, anotación `@ContrasenaSegura` y validación en la creación del usuario). La web y la app móvil muestran las mismas reglas en tiempo real, con una barra de fortaleza (Débil / Media / Fuerte), la lista de requisitos y un botón de ojo para mostrar u ocultar la contraseña.

- Entre 8 y 100 caracteres (se recomiendan 12 o más).
- Al menos una mayúscula, una minúscula, un número y un carácter especial.
- Sin espacios al inicio ni al final.
- No puede ser común ni predecible. Por ejemplo, se rechazan `Password123!`, `P@ssw0rd123`, `Qwerty123$`, `Contraseña1!` y `12345678Aa!`.
- No puede contener el nombre de usuario, el nombre, el primer apellido ni la parte local del correo.

Si no se cumple, la respuesta es `400` y el mensaje lista los requisitos que faltan. Al iniciar sesión no se aplica la política, para que las cuentas que ya existen sigan entrando.

### 5.4 Gestión con la sesión iniciada

| Método | Ruta | Descripción |
|---|---|---|
| GET | `/api/v1/usuarios/2fa/estado` | `{totp, correo}`: qué métodos están activos |
| POST | `/api/v1/usuarios/2fa/correo/enviar` | Envía un código para activar o desactivar la verificación por correo |
| POST | `/api/v1/usuarios/2fa/correo/activar` | `{codigo}`: activa la verificación por correo |
| POST | `/api/v1/usuarios/2fa/correo/desactivar` | `{codigo}`: la desactiva, solo si Google Authenticator está activo |
| * | `/api/v1/usuarios/totp/*` | Google Authenticator (configurar, activar, desactivar, estado). Desactivarlo exige tener activa la verificación por correo |

Siempre debe quedar al menos un método activo.

## 6. Cuentas bancarias

Requieren JWT. Son consultas `GET` sin cuerpo.

| Método | Ruta | Uso |
|---|---|---|
| GET | `/cuentas/{numeroCuenta}` | Consulta una cuenta por su número |
| GET | `/cuentas/{numeroCuenta}/saldo` | Consulta el saldo disponible y contable |
| GET | `/cuentas/activas` | Lista las cuentas activas |
| GET | `/cuentas/cliente/{clienteId}` | Lista las cuentas de un cliente |

> **Pendiente de seguridad:** hoy cualquier usuario autenticado puede consultar cualquier cuenta. Ver `ANALISIS_COHERENCIA_2026-11-27.md`.

## 7. Biometría

Usa solo metadatos ficticios de prueba. No envíes plantillas, vectores ni muestras biométricas reales.

**POST** `/biometria` · Requiere JWT

```json
{
  "clienteId": 1,
  "tipoBiometria": "HUELLA_DACTILAR",
  "vectorCaracteristicas": "VECTOR_DEMO_NO_REAL",
  "hashBiometrico": "HASH_DEMO_NO_REAL",
  "algoritmo": "DEMO",
  "puntuacionCalidad": 0.95,
  "activo": true
}
```

- `tipoBiometria` admite `HUELLA_DACTILAR`, `RECONOCIMIENTO_FACIAL`, `IRIS` o `PATRON_VOZ`.
- **GET** `/biometria/cliente/{clienteId}`: lista los registros de un cliente.
- **PUT** `/biometria/{id}/desactivar`: desactiva un registro. Sin cuerpo.

## 8. GestoPago

| Método | Ruta | Acceso | Descripción |
|---|---|---|---|
| GET | `/api/v1/gestopago/productos` | Pública | Catálogo de productos. Si el proveedor no responde, usa la copia en base de datos |
| POST | `/api/v1/gestopago/productos` | Pública | Consulta productos con las credenciales del servicio externo |
| POST | `/api/v1/gestopago/sincronizar` | Pública | Fuerza la sincronización con el proveedor |
| POST | `/api/v1/gestopago/pagos/solicitar-2fa` (alias `/otp`) | JWT | Envía el código de segundo factor al correo del cliente |
| POST | `/api/v1/gestopago/pagos` (alias `/`, `/servicios`) | JWT | Paga un servicio |
| POST | `/api/v1/gestopago/pagos/confirmar/{upc}` | JWT | Concilia una transacción por su UPC |

Cuerpo de `solicitar-2fa`:

```json
{
  "numCuenta": "4000789012",
  "idServicio": "2284",
  "idProducto": "14302",
  "monto": 100.00,
  "telefono": "5512345679",
  "referencia": "1234567890"
}
```

El pago usa los mismos campos más `codigo2FA`, el código que llegó al correo.

**Teléfono en recargas y planes.** Los productos del catálogo con `tipoReferencia` `a` o `t` (Telcel, Movistar, Unefon, AT&T, MVNO...) se pagan a un número telefónico: **exactamente 10 dígitos**, sin letras, espacios ni guiones. El backend responde `400` con un mensaje claro («solo admite dígitos…», «un teléfono tiene exactamente 10 dígitos; capturaste N…»). Los productos de referencia (`b`, `c`, `bc`: servicios, tags) conservan la referencia alfanumérica de hasta 50 caracteres. La web y la app limitan el campo a 10 dígitos, descartan las letras al escribir o pegar y avisan en el momento.

**Códigos de respuesta de `sendTx.do`:**

| Código GestoPago | Estado | Efecto |
|---|---|---|
| `0` / `00` | `APLICADO` | Se descuenta el saldo |
| `82` o sin respuesta | `PENDIENTE_CONFIRMACION` | No se descuenta; se concilia con `/confirmar/{upc}` |
| `01` (operación no válida) y cualquier otro | `RECHAZADO` | No se descuenta; se devuelve un comprobante de pago no válido |

> El código `01` es rechazo (confirmado por negocio). Falta confirmar con la documentación de GestoPago cuál es el código de éxito; hoy se aceptan `0` y `00`.

Respuesta de un pago rechazado (`422`):

```json
{
  "codigo": 422,
  "mensaje": "Operacion no valida",
  "data": {
    "estado": "RECHAZADO",
    "upc": "UPC-DEL-SISTEMA",
    "codigoProveedor": "01",
    "mensaje": "Operacion no valida",
    "fechaOperacion": "2026-11-29T10:30:00",
    "comprobante": {
      "tipo": "PAGO_NO_VALIDO",
      "upc": "UPC-DEL-SISTEMA",
      "fechaHora": "2026-11-29T10:30:00",
      "resultado": "RECHAZADO",
      "codigoProveedor": "01",
      "mensajeProveedor": "Operacion no valida",
      "producto": "ABIB — ABIB 100",
      "leyendaProducto": "Recibe soporte las 24h del dia marcando desde tu telefono al *787 ... Conserva tu comprobante de pago.",
      "monto": 100.00,
      "moneda": "MXN",
      "leyenda": "PAGO NO VÁLIDO: la operación fue rechazada por GestoPago. No se realizó ningún cargo a su cuenta y este comprobante no ampara un pago."
    }
  }
}
```

- `upc` es siempre el que genera nuestro sistema y tiene **exactamente 10 caracteres**: `GP` + 8 letras mayúsculas o números (por ejemplo `GP7K2M9QX4`). Se verifica que no exista y se reintenta ante una colisión. Los folios anteriores, más largos, se conservan.
- **Operación no exitosa cuando la API no aplica.** Antes de enviar el pago se consulta la validación de origen de GestoPago (`getProductList.do`). Si responde `isValid=false` (código `05`, por ejemplo cuando la IP no está autorizada), **no se envía el pago**: la operación queda `RECHAZADO` (HTTP `422`), sin cargo, y el mensaje incluye lo que respondió el proveedor, por ejemplo: *«Operación no exitosa: GestoPago no autorizó el origen de la solicitud (código 05 · message: Origen Valido · isValid: false). No se realizó ningún cargo a tu cuenta.»* Un HTTP `401`/`403` del proveedor también deja la operación `RECHAZADO`. **Al final, la respuesta dice que no se pudo realizar el pago, no se descuenta nada y se envía al correo del cliente un mensaje «No se pudo realizar tu operación»** con el motivo y la respuesta de GestoPago desglosada: `NUM_AUTORIZACION`, `CODIGO`, `validationCompleted`, `isValid`, `message`, `idDistribuidor`, la IP de origen de la solicitud y el `codigoDispositivo` (nunca la lista de IP autorizadas). La respuesta incluye `correoExplicacionEnviado` (`true` solo si el proveedor de correo aceptó el mensaje; `false` si falló, sin afectar el rechazo) y `correoEnmascarado`. Los mismos campos se guardan en la transacción (migración `V18`) y se muestran en el ticket y en el detalle del historial. Del texto del proveedor solo se conservan `message`, `isValid` y `validationCompleted`; nunca IPs, dispositivo ni listas de IP.
- `numAutorizacion` solo aparece si GestoPago envió uno real (`-1` o vacío significan que no lo envió). Nunca se genera localmente. El valor original se guarda en `gestopago_transacciones.num_autorizacion`.
- El código y el texto de GestoPago se guardan en `codigo_respuesta` y `mensaje_respuesta`.
- `producto` y `leyendaProducto` salen del catálogo de GestoPago guardado en la base de datos (`gestopago_productos.legend`). Si el producto no tiene leyenda, el campo no se envía.
- **Información de validación del servicio.** La respuesta y el comprobante incluyen `validacionServicio` (`codigoRespuesta`, `resultado` = `Validado`/`No validado`, `validacionCompletada`, `mensajeProveedor`, `leyenda`). Los valores se extraen de la respuesta real de `getProductList.do` (`MENSAJE/CODIGO` y `isValid`, `validationCompleted`, `message` del `TEXTO`), se guardan en `gestopago_validaciones_servicio` y se copian a la transacción (migración `V16`). No se guardan IPs, dispositivo ni tokens. Es la validación de origen: no cambia el estado del pago, y el `NUM_AUTORIZACION = -1` no se presenta como autorización. `fechaOperacion` es la fecha original de la transacción.
- El frontend muestra el comprobante en el resultado del pago y en el detalle del historial, y permite descargarlo como ticket en PDF (jsPDF) o imprimirlo.

Credenciales del servicio externo: usa valores válidos de tu entorno y no los guardes en archivos que compartas.

> **Pendiente de seguridad:** `POST /api/v1/gestopago/sincronizar` es público. Ver el análisis.

## 9. Configuración y cambios de esquema

| Propiedad | Variable de entorno | Valor por defecto | Uso |
|---|---|---|---|
| `cuenta.saldo-inicial` | `CUENTA_SALDO_INICIAL` | `1000.00` | Regla única del saldo inicial de cada cuenta nueva (MXN) |
| `sepomex.archivo` | `SEPOMEX_ARCHIVO` | vacío | Ruta de un `CPdescarga.txt` local; si se indica, se importa ese archivo en lugar de descargarlo |
| `sepomex.descarga.habilitada` | `SEPOMEX_DESCARGA_HABILITADA` | `true` | Descarga automática del catálogo de Correos de México cuando la tabla está vacía |
| `sepomex.descarga.url` | `SEPOMEX_DESCARGA_URL` | página oficial de exportación | URL del formulario de descarga (solo cambiarla si Correos de México la mueve) |
| `sepomex.descarga.intentos` / `espera-minutos` | `SEPOMEX_DESCARGA_INTENTOS` / `SEPOMEX_DESCARGA_ESPERA_MINUTOS` | `6` / `5` | Reintentos de la descarga y minutos entre intentos |
| `gestopago.simulacion.exitosa` | `GESTOPAGO_SIMULACION_EXITOSA` | `false` | Modo de demostración: si es `true`, los pagos se simulan como exitosos sin llamar a GestoPago. **Debe estar en `false` en producción** |
| `brevo.api.key` | `BREVO_API_KEY` | vacío | Clave de la API de Brevo. Sin ella (y sin SMTP) los códigos no se pueden enviar y se responde `503` |
| `brevo.from.email` | `BREVO_FROM_EMAIL` | — | Remitente. Debe ser de un **dominio propio autenticado en Brevo** (SPF/DKIM/DMARC). Con un remitente `@gmail.com`, `@hotmail.com`, etc., Gmail, Yahoo y Microsoft rechazan los correos o los mandan a spam aunque Brevo responda que los aceptó; al arrancar se registra una advertencia |
| `brevo.from.name` | `BREVO_FROM_NAME` | `Banco GestoPago` | Nombre visible del remitente |
| `brevo.otp.validity-minutes` | `BREVO_OTP_VALIDITY_MINUTES` | `5` | Vigencia de los códigos enviados por correo |
| `spring.mail.*` | `SPRING_MAIL_HOST`, etc. | sin configurar | SMTP de respaldo opcional. Railway bloquea el SMTP saliente en algunos planes |

La migración `V13__registro_integral_clientes.sql` es aditiva e idempotente:

- Crea `catalogo_profesiones`, `catalogo_rangos_salariales` y `codigos_postales`, con sus semillas.
- Agrega columnas que admiten nulos: `clientes.entidad_nacimiento`, `domicilio.ciudad`, `domicilio.localidad`, `informacion_laboral.profesion_clave`, `informacion_laboral.rango_salarial_clave` y `gestopago_transacciones.num_autorizacion`.

No se agregaron dependencias nuevas ni en el backend ni en el frontend.

## 10. Usuario de prueba

La migración `V10` crea un cliente y un usuario de prueba con saldo de 2,500.00 MXN. Para iniciar sesión usa el correo `hassani.prueba.demo@example.com` y la contraseña que se entregó aparte. La contraseña no está en el repositorio: solo se guarda su hash BCrypt.
