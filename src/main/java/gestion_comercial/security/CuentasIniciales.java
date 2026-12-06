package gestion_comercial.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.crypto.password.PasswordEncoder;

/** V3 es inmutable. Leer su marcador evita duplicar la credencial retirada. */
public final class CuentasIniciales {
    static final String ADMIN = "admin@gestion.local";
    static final String VENDEDOR = "vendedor@gestion.local";
    private static final String HISTORICA = leerCredencialRetirada();

    private CuentasIniciales() {}

    private static String leerCredencialRetirada() {
        var recurso = new ClassPathResource("db/migration/V3__usuarios_iniciales.sql");
        try {
            var linea = Pattern.compile("(?m)^-- Contraseña temporal para desarrollo: ([^\\s]+)\\s*$")
                    .matcher(recurso.getContentAsString(StandardCharsets.UTF_8));
            if (linea.find()) return linea.group(1);
        } catch (IOException ignored) {
            // El diagnóstico no incluye el contenido del recurso.
        }
        throw new IllegalStateException("No se pudo verificar la referencia histórica de V3.");
    }

    static boolean conservaCredencial(String hash, PasswordEncoder encoder) {
        return encoder.matches(HISTORICA, hash);
    }

    public static boolean accesoHistorico(String email, String candidata) {
        return (ADMIN.equalsIgnoreCase(email) || VENDEDOR.equalsIgnoreCase(email))
                && HISTORICA.equals(candidata);
    }
}
