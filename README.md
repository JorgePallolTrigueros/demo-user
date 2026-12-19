# demo-user · Cuentas de la tienda

Servicio de registro, acceso por correo y recuperación de contraseña. El listado de cuentas está reservado a administradores. La aplicación usa Spring Boot 3.5.16 y genera bytecode compatible con Java 17.

## Probar en local

Necesitas JDK 17 o 21 con `JAVA_HOME` configurado. La verificación se realizó con JDK 21 y Gradle 8.14.9. La primera compilación descarga dependencias.

```powershell
.\gradlew.bat clean build --no-daemon --max-workers=2
java -jar build/libs/demo-user-1.0.0.jar
```

En Linux y macOS sustituye `.\gradlew.bat` por `sh ./gradlew`. El servicio escucha en [127.0.0.1:8083](http://127.0.0.1:8083/v3/api-docs). Para detenerlo usa `Ctrl+C`.

El perfil local predeterminado crea una base H2 vacía en memoria y una clave de firma efímera. Al reiniciar desaparecen los datos y quedan invalidados los JWT. El envío de mensajes está desactivado. Puedes comprobar el restablecimiento completo con las pruebas automatizadas. La demo no crea administradores ni publica enlaces de recuperación.

Para probar el registro y el acceso desde otra consola PowerShell usa datos ficticios. El ejemplo mantiene la clave y la respuesta de acceso en variables locales y solo muestra si se recibió el JWT.

```powershell
$api = 'http://127.0.0.1:8083/v1/user'
$correo = [guid]::NewGuid().ToString() + '@example.invalid'
$clave = [guid]::NewGuid().ToString()
$alta = @{
    name = 'Luz'
    phoneNumber = '000'
    address = 'Calle de prueba'
    email = $correo
    user = $correo
    password = $clave
} | ConvertTo-Json
$registro = Invoke-RestMethod -Uri "$api/sign-up" -Method Post -ContentType 'application/json' -Body $alta
$datos = @{ user = $correo; password = $clave } | ConvertTo-Json
$acceso = Invoke-RestMethod -Uri "$api/login" -Method Post -ContentType 'application/json' -Body $datos
[bool]$acceso.jwt
```

## Contrato HTTP

| Método y ruta | Entrada y resultado |
| --- | --- |
| `POST /v1/user/sign-up` | Requiere los seis campos del ejemplo. Asigna el rol `GUEST` y devuelve `{ "jwt": "…" }`. Una cuenta duplicada devuelve 409 y permanece intacta. |
| `POST /v1/user/login` | Usa el correo en `user` y la clave en `password`. Devuelve un JWT o 401. |
| `GET /v1/user/` | Admite también la ruta sin barra final. Requiere `Authorization: Bearer <JWT>` con rol `ADMIN` o `ROLE_ADMIN`. Solo devuelve nombres y correos. |
| `POST /v1/user/recovery-password` | Recibe `email`. Para solicitudes válidas devuelve 200 sin cuerpo, exista o no la cuenta. |
| `GET /reset-password/{uuid}` | Muestra el formulario protegido por CSRF. Un enlace caducado o consumido devuelve 410. |
| `POST /reset-password/{uuid}` | Recibe `password`, `confirmPassword` y el token CSRF del formulario. Muestra la confirmación cuando se actualiza la clave. |

Las operaciones JSON públicas no requieren cabeceras de autenticación. Envía `Content-Type: application/json`. El alta conserva `user` por compatibilidad y usa `email` normalizado como identificador. Las nuevas contraseñas requieren 12 caracteres como mínimo y hasta 72 bytes UTF-8. Se almacenan con BCrypt, coste 12.

La [especificación OpenAPI](src/main/resources/api.yml) describe las operaciones JSON. Las interfaces y DTO de `generated/src/main/java` forman parte del código versionado. Al cambiar el contrato revisa ambos. La compilación no reescribe los fuentes. La documentación interactiva solo está disponible en local en [Swagger UI](http://127.0.0.1:8083/swagger-ui/index.html).

## Integración externa

Activa `externo` solo en un entorno preparado. Este perfil puede escribir en MySQL y publicar notificaciones reales. Configura los valores en el proceso mediante un gestor de secretos. No guardes claves en Git, en URLs ni en el historial del terminal.

| Variable | Configuración |
| --- | --- |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | URL JDBC MySQL y credenciales con permisos mínimos sobre la tabla `user`. |
| `JWT_SECRET_BASE64` | Clave aleatoria compartida con los servicios que verifican los JWT de la tienda, codificada en Base64 y de al menos 32 bytes antes de codificar. |
| `ACTIVEMQ_URL`, `ACTIVEMQ_USER`, `ACTIVEMQ_PASSWORD` | Conexión al broker y credenciales de publicación para las dos colas. |
| `PASSWORD_RECOVERY_QUEUE` | Opcional. Usa `password-recovery-queue` por defecto. |
| `PASSWORD_CHANGED_QUEUE` | Opcional. Usa `password-changed-queue` por defecto. |
| `JWT_EXPIRATION_MS` | Opcional. Una hora por defecto, con rango de 1.000 a 86.400.000 milisegundos. |
| `CORS_ORIGIN` | Opcional. Un origen HTTP o HTTPS exacto sin ruta ni barra final. Sin configurar, el navegador solo admite solicitudes del mismo origen. |

```sh
java -jar build/libs/demo-user-1.0.0.jar --spring.profiles.active=externo
```

El servicio no crea ni modifica el esquema MySQL. Comprueba las columnas `email` (clave primaria), `name`, `phone_number`, `address`, `password`, `rol` y `created_at`. El [esquema de muestra](src/main/resources/cuentas-demo.sql) es exclusivo de H2. Antes de migrar, revisa los identificadores por si existen correos que solo se diferencian en mayúsculas y verifica la capacidad de la columna de contraseñas para los hashes BCrypt. Rota las credenciales de versiones antiguas que sigan vigentes.

Los JWT usan HS256, correo como `sub`, rol en `rol` y una marca `ver` asociada a la contraseña. El listado vuelve a comprobar el rol y la marca contra la cuenta vigente. Los tokens anteriores a esta revisión requieren un acceso nuevo. Otros servicios deben aplicar su propia política de revocación.

El servicio de notificaciones recibe mensajes JMS de texto con JSON y propiedad `_type` para `com.shoppingcart.user.dto.UserDto`. La solicitud contiene `email`, `name` y `token`. La confirmación omite el token. Configura en el consumidor la URL de recuperación con el origen visible para el usuario.

Los enlaces duran cinco minutos y se consumen una sola vez. Una segunda solicitud dentro del primer minuto se ignora. Una solicitud posterior sustituye el enlace previo. La aplicación guarda solo una huella del token en memoria, por lo que un reinicio invalida los enlaces pendientes. Antes de usar varias réplicas, traslada este estado a un almacén compartido con consumo atómico y caducidad. En un despliegue de red, configura TLS, límites de solicitudes en el acceso y registros que excluyan los enlaces y las credenciales.

## Verificación

`gradle test` con Gradle 8.14.9 o `.\gradlew.bat test` ejecuta las pruebas con H2, claves efímeras y mensajería simulada. Cubren altas duplicadas, validación, permisos, CORS, expiración y revocación de JWT, CSRF, uso concurrente de enlaces y formato de los mensajes. No requieren MySQL, ActiveMQ ni un servidor de correo.
