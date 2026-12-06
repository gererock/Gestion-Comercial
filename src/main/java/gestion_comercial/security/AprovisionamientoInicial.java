package gestion_comercial.security;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Lazy(false)
public class AprovisionamientoInicial implements SmartInitializingSingleton {
    private static final Map<String, String> ROLES = Map.of(
            CuentasIniciales.ADMIN, "ADMINISTRADOR", CuentasIniciales.VENDEDOR, "VENDEDOR");
    private static final Pattern MARCADOR = Pattern.compile(
            "(?iu).*?(?:ejemplo|example|placeholder|changeme|change[_ -]?me|reemplaz|replace[_ -]?me|cambiar[_ -]|<[^>]+>).*");
    private final JdbcTemplate jdbc;
    private final PasswordEncoder encoder;
    private final TransactionTemplate transaccion;
    private final Environment entorno;

    public AprovisionamientoInicial(JdbcTemplate jdbc, PasswordEncoder encoder,
            TransactionTemplate transaccion, Environment entorno) {
        this.jdbc = jdbc;
        this.encoder = encoder;
        this.transaccion = transaccion;
        this.entorno = entorno;
    }

    // Spring completa la creación de singletons (incluido Flyway) antes de iniciar
    // los componentes Lifecycle, entre ellos el conector HTTP del servidor.
    @Override
    public void afterSingletonsInstantiated() {
        preparar(entorno.getProperty("BOOTSTRAP_ADMIN_PASSWORD"), entorno.getProperty("BOOTSTRAP_VENDEDOR_PASSWORD"));
    }

    private record Cuenta(int id, String email, String rol, String hash) {
        @Override public String toString() { return rol; }
    }

    void preparar(String admin, String vendedor) {
        transaccion.executeWithoutResult(status -> {
            List<Cuenta> cuentas = jdbc.query("""
                    SELECT u.id_usuario, lower(u.email), r.nombre, u.password_hash
                    FROM usuarios u JOIN roles r ON r.id_rol = u.id_rol
                    WHERE lower(u.email) IN (?, ?) ORDER BY u.id_usuario FOR UPDATE OF u
                    """, (rs, i) -> new Cuenta(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                    CuentasIniciales.ADMIN, CuentasIniciales.VENDEDOR);
            if (cuentas.size() != 2 || cuentas.get(0).email().equals(cuentas.get(1).email())
                    || cuentas.stream().anyMatch(c -> !c.rol().equals(ROLES.get(c.email())))) {
                throw new IllegalStateException("Verificar identidad y rol de las dos cuentas iniciales.");
            }
            Cuenta administrador = cuentas.get(0).email().equals(CuentasIniciales.ADMIN) ? cuentas.get(0) : cuentas.get(1);
            Cuenta ventas = administrador == cuentas.get(0) ? cuentas.get(1) : cuentas.get(0);
            boolean prepararAdmin = CuentasIniciales.conservaCredencial(administrador.hash(), encoder);
            boolean prepararVentas = CuentasIniciales.conservaCredencial(ventas.hash(), encoder);
            if (prepararAdmin && prepararVentas && admin != null && admin.equals(vendedor)) {
                throw new IllegalStateException("Las cuentas iniciales requieren contraseñas individuales.");
            }
            if (prepararAdmin) actualizar(administrador, admin, ventas);
            if (prepararVentas) actualizar(ventas, vendedor, administrador);
        });
    }

    private void actualizar(Cuenta cuenta, String clave, Cuenta otra) {
        if (clave == null || clave.isBlank() || clave.codePointCount(0, clave.length()) < 15
                || clave.getBytes(StandardCharsets.UTF_8).length > 72 || MARCADOR.matcher(clave).matches()
                || CuentasIniciales.accesoHistorico(cuenta.email(), clave) || encoder.matches(clave, otra.hash())) {
            throw new IllegalStateException("Revisar la contraseña de aprovisionamiento de " + cuenta.rol());
        }
        jdbc.update("UPDATE usuarios SET password_hash = ? WHERE id_usuario = ?", encoder.encode(clave), cuenta.id());
    }
}
