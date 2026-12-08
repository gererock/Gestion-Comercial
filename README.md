# Gestión Comercial

Gestión Comercial es un sistema web desarrollado como trabajo final de la Tecnicatura Universitaria en Programación de la Universidad Tecnológica Nacional, Facultad Regional Villa María. Reúne en una aplicación la publicación de productos, la toma y preparación de pedidos, las ventas de mostrador, el control de existencias y la consulta de resultados comerciales.

## Funcionalidades principales

| Rol | Operaciones |
| --- | --- |
| Cliente | Acceder a la portada pública, buscar y filtrar en el catálogo, consultar productos e imágenes y gestionar el carrito. Registrarse e iniciar sesión, confirmar pedidos, elegir un medio de pago y optar por retiro o envío a una dirección propia. Consultar el estado y el historial de los pedidos propios. |
| Vendedor | Consultar pedidos y su detalle, aprobarlos o cancelarlos, gestionar la preparación y la entrega y actualizar el pago de pedidos online no cancelados. Consultar clientes, productos y stock. Registrar ventas locales pagadas a consumidor final o a un cliente activo, con un medio de pago obligatorio. |
| Administrador | Gestionar productos, imágenes, categorías y marcas, reponer y ajustar existencias y consultar movimientos. Dar de alta y editar clientes, consultar ventas y sus detalles, revisar el reporte general y los productos más vendidos y configurar medios de pago, mínimo de envío y localidades habilitadas. |

El alcance comprende **35 historias independientes**, distribuidas en 13 de cliente, 8 de vendedor y 14 de administrador.

En `POST /api/vendedor/ventas-locales`, omitir `estadoPago` o enviarlo como `null` equivale a `PAGADO`. Un valor explícito `PENDIENTE` se rechaza con HTTP 400. Las ventas locales históricas conservan su estado y los pedidos online mantienen su propio flujo de pago.

## Tecnologías utilizadas

| Tecnología | Uso |
| --- | --- |
| Java 21 y Spring Boot 4.1.1 | Nivel de compilación del proyecto y ejecución del backend. |
| Spring MVC, Spring Data JPA e Hibernate | API REST, acceso a datos y validación del esquema. |
| PostgreSQL y Flyway | Persistencia relacional y migraciones versionadas. |
| Spring Security, BCrypt y JJWT 0.13.0 | Autorización por rol, almacenamiento de contraseñas y firma de tokens. |
| HTML, CSS y JavaScript | Interfaz web servida por la misma aplicación. |
| Maven Wrapper 3.3.4 y Apache Maven 3.9.16 | Compilación, pruebas y empaquetado con la distribución fijada por el repositorio. |
| JUnit, Spring Boot Test y Mockito | Pruebas automatizadas unitarias y de integración. |

La validación definitiva utilizó JDK 24 compilando con destino Java 21, PostgreSQL 17.10 y Chrome con Playwright 1.65.2. Para desarrollar y ejecutar la aplicación, se toma Java 21 como referencia. PostgreSQL 17.10 identifica la versión comprobada.

## Arquitectura del sistema

Spring Boot sirve los recursos estáticos y expone la API REST que consume el frontend. Los controladores reciben las solicitudes y se apoyan en DTO para los contratos de entrada y salida. Los servicios aplican las reglas comerciales y coordinan las transacciones. Los repositorios acceden a PostgreSQL mediante JPA y las entidades representan el modelo persistente.

Spring Security aplica los permisos por rol. El login verifica las credenciales con BCrypt y emite un JWT para las solicitudes autenticadas. Las migraciones se aplican al arrancar y el aprovisionamiento de cuentas iniciales se completa antes de habilitar el servidor HTTP.

Las imágenes cargadas desde la administración se escriben bajo `uploads/productos` por defecto y se sirven por `/images/productos/`. La ruta de disco puede configurarse con `PRODUCT_IMAGE_UPLOAD_DIR`. El proceso necesita permiso para crear o escribir en ese directorio. En una instalación persistente, usar una ubicación respaldada junto con la base de datos. Las imágenes institucionales forman parte de los recursos estáticos empaquetados.

## Requisitos previos

- Git para clonar el repositorio.
- JDK 21 para compilar y desarrollar. Para ejecutar el JAR se necesita Java compatible con el nivel 21.
- PostgreSQL, acceso a `psql` para preparar la base y un usuario administrador de PostgreSQL para crear la base y el rol de aplicación.
- Un navegador web. El frontend se sirve desde el JAR, sin un proceso separado de Node.js.
- Acceso a los repositorios de Maven para la primera descarga de la distribución y las dependencias, o una caché local que ya las contenga. Los scripts `mvnw.cmd` y `mvnw` usan la versión declarada en el repositorio.
- Para la suite de integración, un clúster PostgreSQL independiente en loopback, con el puerto y rol descritos en [Ejecución de pruebas](#ejecución-de-pruebas).

## Instalación del proyecto

### Obtener el código

La versión reducida definitiva del trabajo final está integrada en la [rama dev](https://github.com/gererock/Gestion-Comercial/tree/dev) mediante el [PR #107](https://github.com/gererock/Gestion-Comercial/pull/107).

La [rama proyecto-completo](https://github.com/gererock/Gestion-Comercial/tree/proyecto-completo) conserva el código versionado anterior a la reducción del alcance. Este respaldo histórico excluye las bases de datos y puede carecer de las correcciones de seguridad posteriores.

```sh
git clone --branch dev https://github.com/gererock/Gestion-Comercial.git Gestion-Comercial-Trabajo-Final
cd Gestion-Comercial-Trabajo-Final
```

### Preparar una base nueva

Desde `psql`, con una sesión administrativa en la instancia elegida para la instalación, crear una base vacía y un rol dedicado. `\password` pide la contraseña de forma interactiva. El ejemplo usa nombres propios de una instalación nueva.

```sql
CREATE ROLE gestion_comercial_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
\password gestion_comercial_app
CREATE DATABASE gestion_comercial_instalacion OWNER gestion_comercial_app;
\connect gestion_comercial_instalacion
GRANT USAGE, CREATE ON SCHEMA public TO gestion_comercial_app;
```

El rol necesita conectarse a la base, crear los objetos que aplica Flyway y leer y escribir los datos de la aplicación. La configuración usa el mismo origen de datos para Flyway y para el servicio.

### Configurar, compilar y arrancar

1. Configurar las variables en la misma terminal o en el entorno privado del servicio. Usar la URL de la base nueva y preparar las dos contraseñas iniciales.
2. Elegir uno de los comandos de [Ejecución de la aplicación](#ejecución-de-la-aplicación). En el primer arranque, Flyway crea el esquema y el aprovisionamiento prepara las dos cuentas.
3. Abrir [la portada local](http://localhost:8080/) e iniciar sesión con la credencial individual de cada cuenta inicial. Sus identidades corresponden a las cuentas de administrador y vendedor definidas en V3.
4. Retirar del entorno las variables de aprovisionamiento después de verificar ambos accesos. Reiniciar y comprobar que las credenciales individuales sigan funcionando.

## Variables de entorno

[.env.example](.env.example) es una plantilla. Spring Boot recibe las variables del entorno del proceso. Guardar la plantilla o copiarla a un archivo `.env` no las exporta automáticamente.

| Variable | Uso | Requisito y valor predeterminado |
| --- | --- | --- |
| `DB_URL` | URL JDBC de PostgreSQL. | Configurar explícitamente para cada instalación. El valor de respaldo es `jdbc:postgresql://localhost:5432/gestion_comercial`. |
| `DB_USERNAME` | Rol de conexión para la aplicación y Flyway. | Configurar el rol dedicado. El valor de respaldo es `postgres`. |
| `DB_PASSWORD` | Contraseña del rol de PostgreSQL. | Requerida, sin valor predeterminado. |
| `JWT_SECRET` | Material privado de firma JWT, interpretado como texto UTF-8. | Requerido, sin valor predeterminado. Usar un secreto aleatorio de al menos 32 bytes UTF-8. |
| `BOOTSTRAP_ADMIN_PASSWORD` | Nueva contraseña de la cuenta inicial de administrador. | Requerida mientras esa cuenta conserve la credencial histórica. Sin valor predeterminado. |
| `BOOTSTRAP_VENDEDOR_PASSWORD` | Nueva contraseña de la cuenta inicial de vendedor. | Requerida mientras esa cuenta conserve la credencial histórica. Sin valor predeterminado. |
| `CORS_ALLOWED_ORIGINS` | Orígenes permitidos para solicitudes entre distintos orígenes, separados por comas. | Opcional. Por defecto permite `http://localhost:5500` y `http://127.0.0.1:5500`. El frontend servido por la aplicación usa su mismo origen. |
| `JWT_EXPIRATION_MS` | Vigencia de los tokens en milisegundos. | Opcional. Por defecto `28800000`, equivalente a 8 horas. |
| `PRODUCT_IMAGE_UPLOAD_DIR` | Directorio de escritura y lectura de las imágenes cargadas. | Opcional. Por defecto `uploads/productos`, relativo al directorio de trabajo del proceso. |

### Ejemplo en PowerShell

Introducir los valores desde un gestor de secretos o con un indicador privado. `Read-Host -AsSecureString` evita que el valor quede visible en pantalla o escrito en el comando. La conversión de abajo lo entrega como variable del proceso, que heredan las aplicaciones iniciadas desde esta terminal. No volcar el entorno ni guardar la sesión en una transcripción.

```powershell
function Set-VariablePrivada([string]$Nombre) {
    $valor = Read-Host -Prompt $Nombre -AsSecureString
    try {
        $texto = [System.Net.NetworkCredential]::new('', $valor).Password
        [Environment]::SetEnvironmentVariable($Nombre, $texto, 'Process')
    } finally {
        $valor.Dispose()
    }
}

$env:DB_URL = 'jdbc:postgresql://127.0.0.1:5432/gestion_comercial_instalacion'
$env:DB_USERNAME = 'gestion_comercial_app'
Set-VariablePrivada DB_PASSWORD
Set-VariablePrivada JWT_SECRET
Set-VariablePrivada BOOTSTRAP_ADMIN_PASSWORD
Set-VariablePrivada BOOTSTRAP_VENDEDOR_PASSWORD
```

## Ejecución de la aplicación

Desde la raíz del repositorio, con las variables de instalación configuradas:

| Acción | Windows PowerShell | Linux |
| --- | --- | --- |
| Ejecutar durante el desarrollo | `.\mvnw.cmd spring-boot:run` | `sh ./mvnw spring-boot:run` |
| Construir el JAR para una instalación | `.\mvnw.cmd -DskipTests clean package` | `sh ./mvnw -DskipTests clean package` |

El wrapper se invoca con `sh` en Linux porque el archivo está versionado sin permiso de ejecución.

El comando de empaquetado de la tabla separa la construcción para instalar de la ejecución de la suite, que requiere su propio PostgreSQL. Para construir y validar en una sola ejecución, usar `clean verify` con el entorno de pruebas ya preparado.

```sh
java -jar target/gestion-comercial-0.0.1-SNAPSHOT.jar
```

El puerto HTTP predeterminado es **8080**. Para una ejecución local limitada a loopback:

```sh
java -jar target/gestion-comercial-0.0.1-SNAPSHOT.jar --server.address=127.0.0.1
```

## Seguridad de las cuentas iniciales

### Aprovisionamiento y reinicio

En una instalación nueva, Flyway aplica V3 e incorpora las identidades iniciales. Antes de habilitar HTTP, el servicio identifica esas cuentas por correo y rol y comprueba con BCrypt si conservan la credencial histórica, incluso si fue recodificada con otra sal. Prepara únicamente las cuentas pendientes dentro de una sola transacción. Un error aborta el arranque y revierte la actualización.

Generar contraseñas individuales de **al menos 15 caracteres y hasta 72 bytes UTF-8**. Deben ser distintas entre sí. Se rechazan valores vacíos, marcadores de ejemplo y la credencial histórica. El proceso conserva los identificadores, las asociaciones, los roles y los estados. Una cuenta bloqueada o inactiva conserva su estado. El login rechaza la credencial histórica para ambas identidades.

En una instalación existente, suministrar solo la contraseña de cada cuenta pendiente. Las contraseñas propias se conservan. Después de verificar el acceso, eliminar las variables del entorno del servicio. En PowerShell se pueden retirar de la sesión con:

```powershell
Remove-Item Env:BOOTSTRAP_ADMIN_PASSWORD, Env:BOOTSTRAP_VENDEDOR_PASSWORD -ErrorAction SilentlyContinue
```

### Actualización y sesiones

Retirar de servicio todas las instancias antiguas antes de actualizar y mantenerlas fuera de la rotación de tráfico durante el aprovisionamiento. Si pudieron emitirse tokens con las credenciales anteriores, rotar `JWT_SECRET` de forma coordinada en todas las instancias. Esto invalida los JWT anteriores de todos los roles y requiere un nuevo inicio de sesión.

### Diagnóstico y recuperación

- Si falta la contraseña de un rol o se rechaza su valor, comprobar que la variable llegue al proceso y cumpla longitud, límite UTF-8 y unicidad. Corregir la configuración y reiniciar.
- Si una identidad falta, aparece duplicada al comparar correos sin distinguir mayúsculas o tiene un rol inesperado, mantener el servicio detenido. Un operador autorizado debe contrastar la identidad y el rol con V3 y resolver la discrepancia según el historial de esa instalación.
- Si una cuenta conserva la contraseña histórica con otra sal, usar el mismo aprovisionamiento inicial. Si se pierde una contraseña propia, las variables de arranque no la restablecen. Durante mantenimiento, el operador autorizado puede confirmar la identidad, generar un nuevo BCrypt con una herramienta privada compatible y actualizar únicamente `usuarios.password_hash` de la fila verificada en una transacción parametrizada. Comprobar que se afectó una sola fila antes de confirmar. Evitar historiales de consola, registros de parámetros y servicios web de generación. Revisar las sesiones y comprobar el login antes de reabrir el servicio.

## Base de datos

PostgreSQL conserva **18 tablas de negocio y una tabla técnica** de Flyway. El modelo incluye **14 tablas operativas**, **160 columnas físicas** contando la tabla técnica y **19 claves foráneas**. Los pedidos y las ventas retienen sus importes y demás datos históricos aunque cambien las condiciones vigentes.

Flyway aplica las migraciones **V1 a V10** desde `classpath:db/migration`. V10 incorpora la observación opcional de movimientos de stock. Hibernate valida el esquema mediante `ddl-auto=validate`. En una instalación nueva se entrega a Flyway una base vacía. El esquema y las cuentas sembradas proceden de las migraciones.

## Estructura del proyecto

```text
.
├── .mvn/wrapper/
├── .env.example
├── mvnw
├── mvnw.cmd
├── pom.xml
└── src/
    ├── main/
    │   ├── java/gestion_comercial/
    │   │   ├── config/
    │   │   ├── controller/
    │   │   ├── dto/
    │   │   ├── entity/
    │   │   ├── exception/
    │   │   ├── mapper/
    │   │   ├── repository/
    │   │   ├── security/
    │   │   └── service/
    │   └── resources/
    │       ├── application.properties
    │       ├── db/migration/
    │       └── static/
    │           ├── admin/
    │           ├── carrito/
    │           ├── catalogo/
    │           ├── cliente/
    │           ├── css/
    │           ├── data/
    │           ├── img/
    │           ├── js/
    │           ├── login/
    │           ├── registro/
    │           └── vendedor/
    └── test/
        ├── java/gestion_comercial/
        └── resources/application-test.properties
```

`config` y `security` reúnen la configuración web, los permisos y el aprovisionamiento inicial. `exception` y `mapper` gestionan errores y conversiones entre modelos. `static` contiene las páginas y recursos del navegador. `src/test` reúne las pruebas, el perfil de PostgreSQL aislado y el guardián que lo protege.

## Ejecución de pruebas

Preparar un **clúster PostgreSQL exclusivo para pruebas** que escuche en `127.0.0.1:55437`. Usar un directorio de datos nuevo y confirmar que el puerto esté libre antes de iniciarlo. Por ejemplo, desde la raíz del repositorio, con las herramientas de PostgreSQL en el PATH y con `.tf-local/` ya creado:

```sh
initdb -D .tf-local/pg-pruebas -U tf_test_bootstrap -A scram-sha-256 -W -E UTF8
pg_ctl -D .tf-local/pg-pruebas -l .tf-local/pg-pruebas.log -o "-h 127.0.0.1 -p 55437" -w start
psql -X -h 127.0.0.1 -p 55437 -U tf_test_bootstrap -d postgres -W
```

En esa sesión de `psql`, confirmar primero que `SHOW data_directory;` identifique el directorio nuevo. Preparar la base y el rol que exige el perfil `test`:

```sql
CREATE ROLE gestion_comercial_tf_runner LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
\password gestion_comercial_tf_runner
CREATE DATABASE gestion_comercial_tf_test OWNER gestion_comercial_tf_runner;
REVOKE CONNECT ON DATABASE postgres, template1, gestion_comercial_tf_test FROM PUBLIC;
\connect gestion_comercial_tf_test
GRANT USAGE, CREATE ON SCHEMA public TO gestion_comercial_tf_runner;
```

El perfil `test` fija la URL `jdbc:postgresql://127.0.0.1:55437/gestion_comercial_tf_test` y el rol `gestion_comercial_tf_runner`. `TestDatabaseGuard` verifica la configuración efectiva y la identidad de la conexión antes de Flyway, exige un rol sin privilegios elevados y bloquea conexiones alternativas. La suite de seguridad también crea esquemas de prueba en esa base.

Configurar `TF_TEST_DB_PASSWORD` con la contraseña del rol de pruebas y `TF_TEST_JWT_SECRET` con un secreto efímero apto para firmar. En una base recién migrada, suministrar además dos contraseñas efímeras e individuales mediante `BOOTSTRAP_ADMIN_PASSWORD` y `BOOTSTRAP_VENDEDOR_PASSWORD`. En Windows, usar la función de entrada privada del ejemplo anterior. Mantener las variables de instalación fuera de la sesión de pruebas y conservar el perfil y el guardián activos.

Windows PowerShell:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'test'
.\mvnw.cmd '-Dspring.config.location=classpath:/application.properties' clean verify
```

Linux:

```sh
SPRING_PROFILES_ACTIVE=test sh ./mvnw -Dspring.config.location=classpath:/application.properties clean verify
```

Para ejecutar solo la clase de aprovisionamiento, usar `-Dtest=AprovisionamientoInicialTest test` en lugar de `clean verify`, con el mismo entorno. Surefire guarda los informes en `target/surefire-reports/`. Al terminar, detener el clúster aislado con `pg_ctl -D .tf-local/pg-pruebas -m fast -w stop`.

## Resultados de validación

| Validación | Resultado |
| --- | --- |
| Automatizada con Maven Wrapper, etapa 9.9.4.2 | **514 pruebas aprobadas** en 36 clases, 104 unitarias y 410 de integración. Cero fallos, errores u omisiones. |
| Pruebas de usuario con Chrome y Playwright, etapa 9.9.4.3 | **35 historias y 10 recorridos integrales aprobados**. Se verificaron 1.272 respuestas HTTP, incluidos 50 rechazos esperados, con cero errores inesperados. |
| Diseño responsive | **84 comprobaciones** a 390, 768 y 1200 píxeles, sin desbordamiento horizontal de la página en las vistas medidas. |

La evidencia corresponde al entorno aislado y al JAR verificado en esas etapas. La validación de navegador se realizó en Chrome.

## Autores

- Rocchietti Geremías.
- Acosta Platini Mateo.

Tecnicatura Universitaria en Programación

Universidad Tecnológica Nacional – Facultad Regional Villa María.
