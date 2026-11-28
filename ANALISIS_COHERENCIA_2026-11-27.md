# Análisis de coherencia del proyecto

Fecha: 27/11/2026. Alcance: código fuente, configuración, migraciones Flyway, manual de la API y los cambios sin commitear de la carpeta `prueba`.

## 1. Resumen

- Se corrigieron incoherencias entre el código, la documentación y la base de datos.
- Se creó un registro de prueba completo (cliente, domicilio, información laboral, cuenta, saldo y usuario) mediante la migración `V10`. La migración `V11` fija la contraseña vigente de ese usuario.
- **No se pudo compilar ni ejecutar las pruebas de Gradle** desde el entorno de análisis: no hay acceso a Maven Central ni a la base de datos del proyecto. Las verificaciones realizadas se describen en la sección 2.
- Quedan decisiones de seguridad pendientes (sección 4). Varias son urgentes porque hay secretos escritos en el código.

## 2. Qué se verificó

| Verificación | Resultado |
|---|---|
| Migraciones `V1` a `V9` ejecutadas en orden sobre PostgreSQL 16 | Sin errores |
| Migración `V10` ejecutada dos veces | Sin errores; es idempotente |
| Registro de prueba frente a las reglas de la API (CURP, RFC, teléfono, código postal, mayoría de edad) | Cumple todas |
| Hash BCrypt de `V8` (`Password123!`) y de `V9` (`linux123`) | Coinciden con su contraseña documentada |
| Hash BCrypt del nuevo usuario | Acepta la contraseña nueva y rechaza una incorrecta |
| Sintaxis de los archivos Java editados (`javac`) | Sin errores de sintaxis; solo faltan las dependencias de Spring, que no están en el entorno |
| Compilación completa y pruebas unitarias (`gradlew test`) | **No verificado** (requiere dependencias) |

## 3. Correcciones aplicadas

| # | Archivo | Problema | Corrección |
|---|---|---|---|
| 1 | `config/GlobalExceptionHandler.java` | Ruta inexistente, método HTTP no permitido, `Content-Type` inválido o parámetro con tipo incorrecto devolvían **500** | Ahora responden 404, 405, 415 y 400 con el formato `GenericResponse` |
| 2 | `config/SecurityConfig.java` | Sin token o con token expirado la respuesta era **403** (comportamiento por defecto de Spring Security); el manual indica 401 | Punto de entrada de autenticación que responde **401** con `GenericResponse` |
| 3 | `security/JwtAuthenticationFilter.java` | El error se armaba a mano: `codigo` como texto y campos extra (`estado`, `timestamp`) | Usa `ErrorResponseWriter`; `codigo` es numérico, como en el resto de la API |
| 4 | `security/ErrorResponseWriter.java` (nuevo) | Formato de error duplicado | Un solo escritor para toda la capa de seguridad |
| 5 | `config/SecurityConfig.java` (CORS) | `allowCredentials(true)` junto con origen `*` es una combinación insegura y no hace falta: la autenticación va en el encabezado `Authorization`, no en cookies | `allowCredentials(false)` |
| 6 | `dto/ClienteRequestDTO.java` | Los campos `username` y `password` se aceptaban en el alta, pero **nunca se usaban**: se descartaban en silencio | Eliminados. Las credenciales se crean con `POST /auth/register`, como indica el manual |
| 7 | `dto/ClienteRequestDTO.java` | El teléfono móvil aceptaba de 10 a 15 dígitos, pero la base exige **exactamente 10**. Un número de 11 a 15 dígitos devolvía un 409 confuso | Validación de 10 dígitos; ahora el error es un 400 con mensaje claro |
| 8 | `db/migration/V10__create_usuario_hassani_prueba.sql` (nuevo) | Falta un registro de prueba completo | Cliente, domicilio, información laboral, cuenta `4000789012`, saldo 2,500.00 MXN y usuario `hassani.prueba` (solo se guarda el hash) |
| 9 | `MANUAL_API.md` | Documentaba rutas que ya no existen (`PUT` y `DELETE` de cliente, `GET` de búsquedas, `/personas`), una base en `localhost`, un nombre de colección incorrecto, el campo `detalles` y una sesión de 24 h (en realidad se cierra tras 5 min de inactividad) | Reescrito según el código vigente |
| 10 | `db/migration/V11__actualizar_password_usuario_hassani_prueba.sql` (nuevo) | El hash de `V10` no corresponde a una contraseña conocida, y `V10` no debe editarse porque puede estar ya aplicada | `V11` actualiza el hash de `hassani.prueba` y reactiva la cuenta. Es idempotente y no requiere editar `V10` |

## 4. Pendiente: decisiones y riesgos

**Urgente**

- **A. Secretos en código.** `application.properties` contiene valores reales como fallback: la contraseña de la base de datos de Railway, `gestopago.auth.password`, `gestopago.products.bearer-token` y el `jwt.secret` por defecto. Si se commitean, quedan en el historial de Git. Recomendación: rotar esas credenciales y leerlas de variables de entorno antes del próximo commit.
- **B. Control de acceso en `/cuentas/**`.** Cualquier usuario autenticado puede consultar el saldo y los datos de cualquier cuenta. Recomendación: validar que la cuenta pertenezca al `clienteId` del JWT. No lo cambié porque puede afectar a pantallas que hoy consultan cuentas ajenas; confírmame si debo hacerlo.
- **C. `POST /api/v1/gestopago/sincronizar` es público.** Cualquiera puede disparar la sincronización contra el proveedor. Recomendación: protegerlo con JWT o con un rol de administración.

**Importante**

- **D. Tres bases de datos distintas.** `application.properties` apunta a Railway; `.env.local` y `.neon` apuntan a Neon (rama `production`); el manual anterior apuntaba a `localhost`. Hay que definir cuál es la oficial. La migración V10 se aplicará en la base a la que la aplicación se conecte al arrancar.
- **E. `FlywayConfig` ejecuta `flyway.repair()` antes de `migrate()`.** Esto reescribe los checksums de migraciones editadas y oculta cambios en migraciones ya aplicadas. Recomendación: quitar `repair()` y no editar migraciones aplicadas.
- **F. Contraseña en comentario de V9.** `V9__create_usuario_lizeth.sql` documenta `linux123` en texto plano dentro del repositorio. Recomendación: cambiarla si esa cuenta se usa fuera de pruebas.
- **G. Documentación obsoleta sin tocar.** `DOCUMENTACION_ENTREGABLE.md` todavía describe `/personas`. `CORRECCIONES.md` afirma "79 pruebas aprobadas" y "pendientes: ninguno", algo que no pude verificar.

**Menor**

- **H. Saldos de prueba.** `V10` crea saldo de 2,500.00 MXN (igual que `V8` y `V9`). Las cuentas creadas por la API inician en 0.00.
- **I. Fines de línea.** Muchos archivos aparecen modificados solo por cambios de CRLF/LF. Conviene agregar un `.gitattributes`.
- **J. `gradlew.bat`** contiene una ruta fija de JDK 17 como respaldo. Es un cambio local; mejor usar `JAVA_HOME`.
- **K. Pruebas unitarias.** No se ejecutaron. Conviene agregar casos para 401 sin token, 405, 415 y teléfonos de 11 dígitos antes de commitear.

## 5. Antes de commitear y pasos para tu equipo (Windows)

**Riesgo:** `gradle.properties` tiene una línea local `org.gradle.java.home=C:/Program Files/Eclipse Adoptium/jdk-17.0.21.9-hotspot`. Ese archivo es el que copian el Dockerfile y el Jenkinsfile, así que si la línea se commitea, el build en Linux falla. **No modifiqué el archivo** porque es un cambio tuyo sin commitear.


1. Antes de commitear, quita la línea `org.gradle.java.home` de `gradle.properties` y colócala en `C:\Users\<tu_usuario>\.gradle\gradle.properties`. Así tu build local sigue funcionando y el repositorio no contiene rutas de tu equipo.
2. Ejecuta `gradlew.bat clean test jacocoTestCoverageVerification` y revisa el resultado.
3. Arranca la aplicación con `gradlew.bat bootRun`. Flyway aplicará `V10`.
4. Inicia sesión con el usuario de prueba. Su contraseña se entregó en el mensaje de esta sesión y no está en el repositorio.
