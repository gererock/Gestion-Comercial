package gestion_comercial.support;

import org.springframework.beans.BeansException;
import org.springframework.beans.factory.BeanCreationException;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/** Falla antes de Flyway/JPA si la URL o la conexión real no son de test. */
public class TestDatabaseGuard implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    public static final String DATABASE = "gestion_comercial_tf_test";
    public static final String USER = "gestion_comercial_tf_runner";
    public static final String URL = "jdbc:postgresql://127.0.0.1:55437/" + DATABASE;
    static final String IDENTIDAD_SQL = """
            select current_database(), current_user, session_user,
                   (select not (rolsuper or rolcreatedb or rolcreaterole or rolreplication or rolbypassrls)
                      from pg_roles where rolname = current_user)
            """;

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var env = context.getEnvironment();
        validarUrl(env.getRequiredProperty("spring.datasource.url"));
        if (!USER.equals(env.getProperty("spring.datasource.username"))
                || !"validate".equals(env.getProperty("spring.jpa.hibernate.ddl-auto"))
                || !"never".equals(env.getProperty("spring.sql.init.mode"))
                || !Boolean.TRUE.equals(env.getProperty("spring.flyway.clean-disabled", Boolean.class))) {
            throw new IllegalStateException("La configuración efectiva de pruebas no cumple el aislamiento.");
        }
        for (String property : new String[]{"spring.flyway.url", "spring.flyway.user", "spring.flyway.password",
                "spring.datasource.jndi-name", "spring.datasource.hikari.jdbc-url", "spring.datasource.hikari.username",
                "spring.datasource.hikari.password", "spring.datasource.hikari.connection-init-sql",
                "spring.datasource.hikari.data-source-class-name", "spring.datasource.hikari.data-source-jndi",
                "spring.datasource.hikari.catalog"}) {
            if (env.containsProperty(property)) {
                throw new IllegalStateException("Configuración alternativa de conexión bloqueada: " + property);
            }
        }

        context.addBeanFactoryPostProcessor(factory -> factory.addBeanPostProcessor(new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String name) throws BeansException {
                if (bean instanceof DataSource source) {
                    try (Connection connection = source.getConnection();
                         Statement statement = connection.createStatement();
                         ResultSet result = statement.executeQuery(IDENTIDAD_SQL)) {
                        if (!result.next()) throw new SQLException("No se pudo identificar la base de datos.");
                        validarNombre(result.getString(1));
                        if (!USER.equals(result.getString(2)) || !USER.equals(result.getString(3)) || !result.getBoolean(4)) {
                            throw new IllegalStateException("La sesión no pertenece al usuario de pruebas sin privilegios.");
                        }
                    } catch (SQLException | IllegalStateException error) {
                        throw new BeanCreationException(name,
                                "US24: conexión de test bloqueada antes de Flyway. Solo se permite " + DATABASE, error);
                    }
                }
                return bean;
            }
        }));
    }

    public static void validarUrl(String url) {
        if (!URL.equals(url)) throw new IllegalStateException("Solo se permite la URL aislada " + URL);
    }

    public static void validarNombre(String nombre) {
        if (!DATABASE.equals(nombre)) {
            throw new IllegalStateException("US24: base real bloqueada: " + nombre + ". Se requiere " + DATABASE);
        }
    }
}
