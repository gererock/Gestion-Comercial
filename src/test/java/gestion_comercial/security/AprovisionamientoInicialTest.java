package gestion_comercial.security;

import gestion_comercial.support.TestDatabaseGuard;
import gestion_comercial.service.AuthService;
import gestion_comercial.dto.request.LoginRequest;
import org.springframework.security.authentication.BadCredentialsException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class AprovisionamientoInicialTest {
    @Autowired JdbcTemplate base;
    @Autowired Environment entorno;
    @Autowired AuthService auth;
    @Autowired TransactionTemplate transacciones;
    @Autowired PasswordEncoder encoder;
    JdbcTemplate sql;
    AprovisionamientoInicial servicio;
    String esquema;
    String retirada;
    String admin = UUID.randomUUID().toString();
    String vendedor = UUID.randomUUID().toString();

    @BeforeEach void prepararEsquemaPrivado() throws Exception {
        esquema = "prueba_cuentas_" + UUID.randomUUID().toString().replace("-", "");
        base.execute("CREATE SCHEMA " + esquema);
        var ds = new DriverManagerDataSource(TestDatabaseGuard.URL + "?currentSchema=" + esquema,
                TestDatabaseGuard.USER, entorno.getRequiredProperty("spring.datasource.password"));
        sql = new JdbcTemplate(ds);
        sql.execute("create table roles (id_rol integer primary key, nombre text)");
        sql.execute("create table usuarios (id_usuario integer primary key, email text, id_rol integer, password_hash text, estado text)");
        sql.update("insert into roles values (11,'VENDEDOR'), (22,'ADMINISTRADOR'), (33,'CLIENTE')");
        var texto = new ClassPathResource("db/migration/V3__usuarios_iniciales.sql").getContentAsString(StandardCharsets.UTF_8);
        var patron = Pattern.compile("(?m)^-- Contraseña temporal para desarrollo: (\\S+)").matcher(texto);
        assertTrue(patron.find());
        retirada = patron.group(1);
        // Sales aleatorias distintas a las originales también deben detectarse.
        sql.update("insert into usuarios values (17,?,22,?,'BLOQUEADO'), (39,?,11,?,'INACTIVO'), (81,'cliente@test.local',33,?,'ACTIVO')",
                CuentasIniciales.ADMIN, encoder.encode(retirada), CuentasIniciales.VENDEDOR, encoder.encode(retirada), encoder.encode(admin));
        servicio = new AprovisionamientoInicial(sql, encoder, new TransactionTemplate(new DataSourceTransactionManager(ds)), entorno);
    }

    @AfterEach void cerrarEsquemaPrivado() {
        base.execute("DROP SCHEMA " + esquema + " CASCADE");
    }

    private String hash(int id) {
        return sql.queryForObject("select password_hash from usuarios where id_usuario=?", String.class, id);
    }

    @ParameterizedTest
    @ValueSource(strings={"ausentes","solo-admin","solo-vendedor","iguales","corta","bytes","vacia","marcador","historica"})
    void configuracionInvalidaRevierteAmbasFilas(String caso) {
        String primera = switch(caso) { case "ausentes","solo-vendedor" -> null; default -> admin; };
        String segunda = switch(caso) {
            case "ausentes","solo-admin" -> null;
            case "iguales" -> admin;
            case "corta" -> "a".repeat(14);
            case "bytes" -> "界".repeat(25);
            case "vacia" -> " ".repeat(20);
            case "marcador" -> "<reemplazar-antes-de-usar>";
            case "historica" -> retirada;
            default -> vendedor;
        };
        String antesAdmin = hash(17), antesVendedor = hash(39);
        assertThrows(IllegalStateException.class, () -> servicio.preparar(primera, segunda));
        assertTrue(antesAdmin.equals(hash(17)) && antesVendedor.equals(hash(39)));
    }

    @Test void preparaAmbasUnaVezYPreservaIdentidades() {
        String cliente = hash(81);
        String multibyte = "界".repeat(24);
        servicio.preparar(admin, multibyte);
        assertTrue(encoder.matches(admin, hash(17)) && encoder.matches(multibyte, hash(39)));
        assertTrue(CuentasIniciales.accesoHistorico(CuentasIniciales.ADMIN.toUpperCase(), retirada));
        assertTrue(CuentasIniciales.accesoHistorico(CuentasIniciales.VENDEDOR, retirada));
        assertFalse(CuentasIniciales.accesoHistorico("cliente@test.local", retirada));
        var versiones = sql.queryForList("select xmin::text from usuarios order by id_usuario", String.class);
        servicio.preparar(null, null);
        servicio.preparar(UUID.randomUUID().toString(), UUID.randomUUID().toString());
        assertEquals(versiones, sql.queryForList("select xmin::text from usuarios order by id_usuario", String.class));
        assertTrue(cliente.equals(hash(81)));
        assertEquals(2, sql.queryForObject("select count(*) from usuarios where (id_usuario=17 and id_rol=22 and estado='BLOQUEADO') or (id_usuario=39 and id_rol=11 and estado='INACTIVO')", Integer.class));
    }

    @Test void parcialRespetaLaClaveExistente() {
        String propio = encoder.encode(admin);
        sql.update("update usuarios set password_hash=? where id_usuario=17", propio);
        assertThrows(IllegalStateException.class, () -> servicio.preparar(null, admin));
        servicio.preparar(null, vendedor);
        assertTrue(propio.equals(hash(17)) && encoder.matches(vendedor, hash(39)));
    }

    @ParameterizedTest
    @ValueSource(strings={"ausente","ambigua","rol"})
    void identidadInvalidaDetieneProceso(String caso) {
        switch(caso) {
            case "ausente" -> sql.update("delete from usuarios where id_usuario=39");
            case "ambigua" -> sql.update("update usuarios set email=? where id_usuario=81", CuentasIniciales.ADMIN.toUpperCase());
            case "rol" -> sql.update("update usuarios set id_rol=33 where id_usuario=39");
        }
        assertThrows(IllegalStateException.class, () -> servicio.preparar(admin, vendedor));
        assertTrue(encoder.matches(retirada, hash(17)));
    }

    @Test void dosInstanciasConservanUnSoloPar() throws Exception {
        var inicio = new CountDownLatch(1);
        String otroAdmin = UUID.randomUUID().toString(), otroVendedor = UUID.randomUUID().toString();
        try (var pool = Executors.newFixedThreadPool(2)) {
            var a = pool.submit(() -> { inicio.await(); servicio.preparar(admin, vendedor); return true; });
            var b = pool.submit(() -> { inicio.await(); servicio.preparar(otroAdmin, otroVendedor); return true; });
            inicio.countDown();
            assertTrue(a.get(15, TimeUnit.SECONDS) && b.get(15, TimeUnit.SECONDS));
        }
        assertTrue((encoder.matches(admin, hash(17)) && encoder.matches(vendedor, hash(39)))
                || (encoder.matches(otroAdmin, hash(17)) && encoder.matches(otroVendedor, hash(39))));
    }

    @Test void loginRechazaCredencialHistoricaRecodificadaDespuesDelArranque() {
        transacciones.executeWithoutResult(tx -> {
            tx.setRollbackOnly();
            for (String email : java.util.List.of(CuentasIniciales.ADMIN, CuentasIniciales.VENDEDOR)) {
                String recodificada = encoder.encode(retirada);
                assertEquals(1, base.update("update usuarios set password_hash=? where lower(email)=?", recodificada, email));
                assertTrue(encoder.matches(retirada, recodificada));
                assertThrows(BadCredentialsException.class, () -> auth.login(new LoginRequest(email, retirada)));
            }
        });
    }
}
