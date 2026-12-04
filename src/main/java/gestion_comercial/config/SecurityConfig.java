package gestion_comercial.config;

import gestion_comercial.exception.RestAccessDeniedHandler;
import gestion_comercial.exception.RestAuthenticationEntryPoint;
import gestion_comercial.security.JwtAuthenticationFilter;

import java.util.Arrays;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    private final RestAuthenticationEntryPoint authenticationEntryPoint;
    private final RestAccessDeniedHandler accessDeniedHandler;
    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    @Value("${app.cors.allowed-origins}")
    private String allowedOrigins;


    public SecurityConfig(
            RestAuthenticationEntryPoint authenticationEntryPoint,
            RestAccessDeniedHandler accessDeniedHandler,
            JwtAuthenticationFilter jwtAuthenticationFilter
    ) {

        this.authenticationEntryPoint =
                authenticationEntryPoint;

        this.accessDeniedHandler =
                accessDeniedHandler;

        this.jwtAuthenticationFilter =
                jwtAuthenticationFilter;
    }


    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http
    ) throws Exception {

        http
                .csrf(
                        csrf ->
                                csrf.disable()
                )

                .cors(
                        cors ->
                                cors.configurationSource(
                                        corsConfigurationSource()
                                )
                )

                .sessionManagement(
                        session ->
                                session.sessionCreationPolicy(
                                        SessionCreationPolicy.STATELESS
                                )
                )

                .authorizeHttpRequests(
                        auth ->
                                auth

                                        // FRONTEND
                                        .requestMatchers(
                                                "/",
                                                "/index.html",
                                                "/favicon.ico",
                                                "/categorias.html",
                                                "/marcas.html",
                                                "/css/**",
                                                "/js/**",
                                                "/data/**",
                                                "/img/**",
                                                "/images/**",
                                                "/login/**",
                                                "/registro/**",
                                                "/admin/**",
                                                "/vendedor/**",
                                                "/cliente/**",
                                                "/catalogo/**",
                                                "/carrito/**",
                                                "/crear-producto.html",
                                                "/editar-producto.html",
                                                "/grupos-catalogo.html",
                                                "/productos-stock.html"
                                        )
                                        .permitAll()


                                        .requestMatchers(
                                                "/error"
                                        )
                                        .permitAll()


                                        .requestMatchers(
                                                "/api/auth/**"
                                        )
                                        .permitAll()


                                        .requestMatchers(
                                                "/api/public/**"
                                        )
                                        .permitAll()


                                        // =========================
                                        // CATEGORÍAS
                                        // =========================

                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/categorias",
                                                "/api/categorias/**"
                                        )
                                        .hasAnyRole(
                                                "ADMINISTRADOR",
                                                "VENDEDOR"
                                        )


                                        .requestMatchers(
                                                "/api/categorias",
                                                "/api/categorias/**"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        .requestMatchers("/api/medios-pago", "/api/medios-pago/**",
                                                "/api/configuracion-comercio", "/api/configuracion-comercio/**")
                                        .hasRole("ADMINISTRADOR")

                                        .requestMatchers("/api/grupos-catalogo", "/api/grupos-catalogo/**",
                                                "/api/admin/stock/productos-bajo-stock",
                                                "/api/admin/clientes-usuarios", "/api/admin/clientes-usuarios/**",
                                                "/api/admin/gastos", "/api/admin/gastos/**",
                                                "/api/admin/categorias-gasto", "/api/admin/categorias-gasto/**",
                                                "/api/admin/ticket-promedio", "/api/admin/ticket-promedio/**",
                                                "/api/admin/clientes-frecuentes", "/api/admin/clientes-frecuentes/**",
                                                "/api/admin/clientes/*/descuento", "/api/admin/clientes/*/nota-interna")
                                        .denyAll()


                                        // =========================
                                        // MARCAS
                                        // =========================

                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/marcas",
                                                "/api/marcas/**"
                                        )
                                        .hasAnyRole(
                                                "ADMINISTRADOR",
                                                "VENDEDOR"
                                        )


                                        .requestMatchers(
                                                "/api/marcas",
                                                "/api/marcas/**"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        // =========================
                                        // PRODUCTOS
                                        // =========================

                                        .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/productos"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/productos/**"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        // US29
                                        .requestMatchers(
                                                HttpMethod.PATCH,
                                                "/api/productos/*/pausar",
                                                "/api/productos/*/discontinuar"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/productos",
                                                "/api/productos/**"
                                        )
                                        .hasAnyRole(
                                                "ADMINISTRADOR",
                                                "VENDEDOR"
                                        )


                                        // =========================
                                        // ROLES
                                        // =========================

                                        .requestMatchers(
                                                "/api/admin/**"
                                        )
                                        .hasRole(
                                                "ADMINISTRADOR"
                                        )


                                        .requestMatchers(
                                                "/api/vendedor/**"
                                        )
                                        .hasAnyRole(
                                                "VENDEDOR",
                                                "ADMINISTRADOR"
                                        )


                                        .requestMatchers(
                                                "/api/cliente/**"
                                        )
                                        .hasRole(
                                                "CLIENTE"
                                        )


                                        .anyRequest()
                                        .authenticated()
                )

                .exceptionHandling(
                        exception ->
                                exception
                                        .authenticationEntryPoint(
                                                authenticationEntryPoint
                                        )
                                        .accessDeniedHandler(
                                                accessDeniedHandler
                                        )
                )

                .formLogin(
                        form ->
                                form.disable()
                )

                .httpBasic(
                        basic ->
                                basic.disable()
                )

                .addFilterBefore(
                        jwtAuthenticationFilter,
                        UsernamePasswordAuthenticationFilter.class
                );


        return http.build();
    }


    @Bean
    public PasswordEncoder passwordEncoder() {

        return new BCryptPasswordEncoder();
    }


    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration
    ) throws Exception {

        return authenticationConfiguration
                .getAuthenticationManager();
    }


    @Bean
    public CorsConfigurationSource corsConfigurationSource() {

        CorsConfiguration configuration =
                new CorsConfiguration();


        configuration.setAllowedOrigins(
                Arrays.stream(
                                allowedOrigins.split(",")
                        )
                        .map(
                                String::trim
                        )
                        .toList()
        );


        configuration.setAllowedMethods(
                List.of(
                        "GET",
                        "POST",
                        "PUT",
                        "PATCH",
                        "DELETE",
                        "OPTIONS"
                )
        );


        configuration.setAllowedHeaders(
                List.of(
                        "Authorization",
                        "Content-Type",
                        "Accept"
                )
        );


        configuration.setAllowCredentials(
                true
        );


        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();


        source.registerCorsConfiguration(
                "/**",
                configuration
        );


        return source;
    }
}