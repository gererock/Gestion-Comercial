# Gestion-Comercial

## Preparación segura de las cuentas iniciales

### Instalación nueva

1. Configurá el proceso con `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` y un `JWT_SECRET` privado apto para la firma de tokens. La plantilla `.env.example` enumera los nombres. El operador debe inyectarlos en el entorno del servicio.
2. Generá dos contraseñas individuales con un gestor de contraseñas. Suministralas mediante `BOOTSTRAP_ADMIN_PASSWORD` y `BOOTSTRAP_VENDEDOR_PASSWORD`. Cada una debe tener al menos 15 caracteres y como máximo 72 bytes UTF-8. Usá frases distintas, sin marcadores ni valores de la migración histórica. Evitá pasarlas como argumentos de línea de comandos o guardarlas en archivos del repositorio.
3. Iniciá la aplicación y comprobá el acceso de cada responsable mediante el login habitual. Conservá cada credencial en el gestor privado de su responsable. Retirá las variables de aprovisionamiento del entorno del servicio y reiniciá. El acceso debe seguir funcionando.

Flyway aplica las migraciones antes de la preparación. La aplicación busca los dos correos definidos en V3 y sus roles esperados, y comprueba con BCrypt si cada cuenta aún acepta la contraseña retirada. Esto también detecta la misma contraseña codificada con otra sal. El proceso conserva el estado de las cuentas, sus identificadores y sus asociaciones. Cuando ambas tienen claves propias, el reinicio no necesita las variables ni actualiza sus filas.

### Actualización de una instalación existente

Retirá de servicio todas las instancias antiguas antes del primer arranque y mantenelas fuera de la rotación de tráfico durante la actualización. Prepará solo las variables de las cuentas pendientes. Si una ya fue rotada, el proceso conserva su clave. Si la instalación pudo haber emitido tokens con las credenciales anteriores, rotá también el secreto JWT de forma coordinada en todas las instancias. Esto invalida las sesiones de todos los roles y obliga a iniciar sesión nuevamente.

### Diagnóstico y recuperación

- Si el arranque solicita revisar la contraseña de un rol, comprobá que la variable llegó al proceso, la longitud en bytes, la política de ejemplos y la diferencia entre ambas claves. Corregí el entorno y volvé a arrancar. Un error revierte las actualizaciones de ambas filas.
- Si falla la identificación, un operador autorizado debe comparar los correos y roles con V3 en la base correspondiente y resolver la ausencia, duplicación por mayúsculas o reasignación de identidad según el historial de esa instalación. Mantener el servicio detenido hasta resolver la discrepancia. El sistema nunca elige otra cuenta por su rol.
- Para una credencial histórica recodificada, utilizá el mismo aprovisionamiento de arranque. Si se perdió una contraseña propia, las variables iniciales no la restablecen. Durante mantenimiento, un operador autorizado debe confirmar la identidad, generar el BCrypt de una nueva contraseña individual con una herramienta privada compatible y actualizar solo `usuarios.password_hash` de la fila verificada en una transacción parametrizada. Comprobar que se afectó exactamente una fila antes de confirmar. Evitá historiales de consola, logs de parámetros y servicios web de generación de hashes. Revisá las sesiones JWT y verificá el login antes de reabrir el servicio.
- Las cuentas bloqueadas o inactivas conservan su estado. Un aprovisionamiento exitoso no las habilita.

### Desarrollo y pruebas

Desarrollo usa las mismas reglas con secretos privados propios. Para Maven utilizá el perfil `test`, un PostgreSQL aislado en `127.0.0.1:55437`, base `gestion_comercial_tf_test` y usuario sin privilegios `gestion_comercial_tf_runner`. Inyectá `TF_TEST_DB_PASSWORD` y `TF_TEST_JWT_SECRET` y, en una base recién migrada, las dos variables de aprovisionamiento con valores efímeros. Conservá activo `TestDatabaseGuard`. La suite de seguridad utiliza esquemas de prueba separados en esa base. Ejecutá `./mvnw -Dtest=AprovisionamientoInicialTest test` para el componente y `./mvnw verify` para la regresión completa (en Windows, `mvnw.cmd`).
