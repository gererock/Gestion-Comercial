package gestion_comercial.service;

import gestion_comercial.config.SecurityConfig;
import gestion_comercial.controller.AuthController;
import gestion_comercial.entity.EstadoUsuario;
import gestion_comercial.entity.Rol;
import gestion_comercial.entity.Usuario;
import gestion_comercial.exception.GlobalExceptionHandler;
import gestion_comercial.exception.RestAccessDeniedHandler;
import gestion_comercial.exception.RestAuthenticationEntryPoint;
import gestion_comercial.repository.ClienteRepository;
import gestion_comercial.repository.RolRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.security.CustomUserDetailsService;
import gestion_comercial.security.JwtAuthenticationFilter;
import gestion_comercial.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringJUnitWebConfig(AuthFlujoTest.Config.class)
@TestPropertySource(properties = {
        "app.cors.allowed-origins=http://localhost",
        "app.jwt.secret=clave-sintetica-exclusiva-de-esta-prueba-sin-base",
        "app.jwt.expiration-ms=60000"
})
class AuthFlujoTest {
    private static final String CORREO = "qa@example.test";
    private static final String PASSWORD = "clave de prueba";

    @Autowired WebApplicationContext contexto;
    @Autowired UsuarioRepository usuarios;
    @Autowired ClienteRepository clientes;
    @Autowired RolRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired JwtService jwt;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        reset(usuarios, clientes, roles);
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "ADMINISTRADOR", "VENDEDOR"})
    void registroSiempreCreaClienteConBCrypt(String rolSolicitado) throws Exception {
        when(roles.findByNombre("CLIENTE")).thenReturn(Optional.of(rol("CLIENTE")));
        when(usuarios.save(any())).thenAnswer(i -> {
            Usuario usuario = i.getArgument(0);
            assertEquals(CORREO, usuario.getEmail());
            assertTrue(usuario.getPasswordHash().startsWith("$2"));
            assertNotEquals(PASSWORD, usuario.getPasswordHash());
            assertTrue(encoder.matches(PASSWORD, usuario.getPasswordHash()));
            assertEquals("CLIENTE", usuario.getRol().getNombre());
            usuario.setIdUsuario(1);
            return usuario;
        });
        when(clientes.save(any())).thenAnswer(i -> i.getArgument(0));
        registro("Ana", "QA@EXAMPLE.TEST", PASSWORD, PASSWORD, rolSolicitado)
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("CLIENTE"));
        verify(clientes).save(argThat(cliente -> cliente.getUsuario().getIdUsuario() == 1));
        verify(roles).findByNombre("CLIENTE");
    }

    @Test
    void registroRechazaDatosInvalidosYDuplicadosAntesDeGuardar() throws Exception {
        mvc.perform(post("/api/auth/registro").contentType("application/json").content("{}"))
                .andExpect(status().isBadRequest());
        registro("Ana", "incorrecto", PASSWORD, PASSWORD, "CLIENTE").andExpect(status().isBadRequest());
        registro("Ana", CORREO, "corta", "corta", "CLIENTE").andExpect(status().isBadRequest());
        registro("Ana", CORREO, PASSWORD, "otra contraseña", "CLIENTE").andExpect(status().isBadRequest());
        String larga = "á".repeat(37);
        registro("Ana", CORREO, larga, larga, "CLIENTE").andExpect(status().isBadRequest());
        when(usuarios.existsByEmailIgnoreCase(CORREO)).thenReturn(true);
        registro("Ana", "QA@EXAMPLE.TEST", PASSWORD, PASSWORD, "CLIENTE").andExpect(status().isConflict());
        verify(usuarios, never()).save(any());
        verifyNoInteractions(clientes);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CLIENTE", "ADMINISTRADOR", "VENDEDOR"})
    void loginYPermisosPorRol(String nombreRol) throws Exception {
        Usuario usuario = usuario(nombreRol);
        when(usuarios.findByEmailIgnoreCase(CORREO)).thenReturn(Optional.of(usuario));

        login("incorrecta").andExpect(status().isUnauthorized());
        login(PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value(nombreRol))
                .andExpect(jsonPath("$.token").isNotEmpty());

        var token = "Bearer " + jwt.generateToken(usuario);
        for (String path : new String[]{"/api/cliente/prueba-auth", "/api/productos"}) {
            boolean permitido = path.startsWith("/api/cliente/") == nombreRol.equals("CLIENTE");
            mvc.perform(get(path).header("Authorization", token))
                    .andExpect(permitido ? status().isOk() : status().isForbidden());
        }
    }

    @Test
    void recursosPrivadosRechazanAusenciaJwtInvalidoYJwtVencido() throws Exception {
        var vencido = new JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtExpiration", -1000L);
        String ruta = "/api/cliente/prueba-auth";
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
        mvc.perform(get(ruta).header("Authorization", "Bearer " + vencido.generateToken(usuario("CLIENTE"))))
                .andExpect(status().isUnauthorized());
    }

    private org.springframework.test.web.servlet.ResultActions registro(
            String nombre, String email, String password, String confirmacion, String rol) throws Exception {
        return mvc.perform(post("/api/auth/registro").contentType("application/json").content("""
                {"nombre":"%s","apellido":"García","email":"%s","password":"%s","confirmacionPassword":"%s","rol":"%s"}
                """.formatted(nombre, email, password, confirmacion, rol)));
    }

    private org.springframework.test.web.servlet.ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType("application/json").content(
                "{\"email\":\"" + CORREO + "\",\"password\":\"" + password + "\"}"));
    }

    private Usuario usuario(String nombreRol) {
        var usuario = new Usuario();
        usuario.setIdUsuario(1);
        usuario.setEmail(CORREO);
        usuario.setNombre("Ana");
        usuario.setRol(rol(nombreRol));
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setPasswordHash(encoder.encode(PASSWORD));
        return usuario;
    }

    private Rol rol(String nombre) {
        var rol = new Rol();
        rol.setNombre(nombre);
        return rol;
    }

    @Configuration
    @EnableWebMvc
    @EnableWebSecurity
    @Import({SecurityConfig.class, AuthController.class, AuthService.class, GlobalExceptionHandler.class,
            JwtAuthenticationFilter.class, JwtService.class, CustomUserDetailsService.class,
            RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class, RecursosPrivados.class})
    static class Config {
        @Bean tools.jackson.databind.ObjectMapper objectMapper() {
            return tools.jackson.databind.json.JsonMapper.builder().build();
        }
        @Bean UsuarioRepository usuarios() { return mock(UsuarioRepository.class); }
        @Bean RolRepository roles() { return mock(RolRepository.class); }
        @Bean ClienteRepository clientes() { return mock(ClienteRepository.class); }
    }

    @RestController
    static class RecursosPrivados {
        @GetMapping({"/api/cliente/prueba-auth", "/api/productos"})
        String recurso() { return "ok"; }
    }
}

