package gestion_comercial.service.impl;

import gestion_comercial.entity.EstadoUsuario;
import gestion_comercial.entity.Usuario;
import gestion_comercial.repository.RolRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.security.JwtService;
import gestion_comercial.support.TestDatabaseGuard;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
class GestionClientesEtapa3HttpTest {
    private static final String CLIENTES = "/api/admin/clientes";
    private static final String CON_VALIDOS = """
            {"nombre":"Ana","apellido":"Silva","dni":"81234567","telefono":"3538123456",
             "correo":"ana@example.test","razonSocial":"Ana Silva SRL"}
            """;
    private static final String PRODUCTOS = "/api/productos";
    private static final String PRODUCTO = """
            {"nombre":"Producto QA","precioVenta":123.45,"stockMinimo":2,
             "enOferta":true,"porcentajeDescuentoOferta":12.34,"estado":"ACTIVO","publicadoOnline":true}
            """;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate sql;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired JwtService jwt;
    @Autowired EntityManager entidades;

    @Test
    void altaActivaSinCuentaYConsultaEnVentaLocal() throws Exception {
        String admin = token("ADMINISTRADOR");
        int id = id(enviar(post(CLIENTES), admin, CON_VALIDOS).andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value(true)), "idCliente");
        assertNull(sql.queryForObject("select id_usuario from clientes where id_cliente=?", Integer.class, id));
        assertNull(sql.queryForObject("select descuento_porcentaje from clientes where id_cliente=?", BigDecimal.class, id));
        enviar(get("/api/vendedor/clientes/{id}", id), token("VENDEDOR"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value(true))
                .andExpect(jsonPath("$.dni").value("81234567"))
                .andExpect(jsonPath("$.descuentoPorcentaje").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.notaInterna").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"apellido\":\"Silva\"}", "{\"nombre\":\"Ana\",\"dni\":\"ABC\"}",
            "{\"nombre\":\"Ana\",\"telefono\":\"123\"}", "{\"nombre\":\"Ana\",\"correo\":\"incorrecto\"}"})
    void mantieneValidacionesDeAlta(String body) throws Exception {
        enviar(post(CLIENTES), token("ADMINISTRADOR"), body).andExpect(status().isBadRequest());
    }

    @Test
    void combinaBusquedaYEstadoSinCambiarPermisos() throws Exception {
        String nombre = "Filtro-" + UUID.randomUUID();
        sql.update("insert into clientes(nombre, estado) values (?, true), (?, false)", nombre, nombre);
        String consulta = "/api/vendedor/clientes";
        for (String rol : new String[]{"ADMINISTRADOR", "VENDEDOR"}) {
            String token = token(rol);
            enviar(get(consulta).param("busqueda", nombre), token, null)
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            for (boolean activo : new boolean[]{true, false}) {
                enviar(get(consulta).param("busqueda", nombre).param("estado", Boolean.toString(activo)), token, null)
                        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                        .andExpect(jsonPath("$[0].estado").value(activo));
            }
        }
        enviar(get(consulta).param("estado", "false"), token("CLIENTE"), null).andExpect(status().isForbidden());
        enviar(put(CLIENTES + "/1"), token("VENDEDOR"), CON_VALIDOS).andExpect(status().isForbidden());
    }

    @Test
    void editaSinPisarLaFichaLegadaNiLaAsociacion() throws Exception {
        String admin = token("ADMINISTRADOR");
        int id = id(enviar(post(CLIENTES), admin, CON_VALIDOS).andExpect(status().isCreated()), "idCliente");
        Usuario usuario = crearUsuario("CLIENTE");
        sql.update("""
                update clientes set id_usuario=?, cuit='20812345671', condicion_iva='Monotributista',
                direccion_facturacion='Calle de facturacion 1',localidad_facturacion='Villa Maria',
                provincia_facturacion='Cordoba',descuento_porcentaje=13.50,nota_interna='Nota legada'
                where id_cliente=?
                """, usuario.getIdUsuario(), id);
        int direccion = sql.queryForObject("""
                insert into direcciones_envio_cliente(id_cliente,calle,numero,localidad)
                values (?,'San Martin','100','VILLA_MARIA') returning id_direccion_envio
                """, Integer.class, id);
        var antes = legado(id);
        entidades.clear();

        enviar(put(CLIENTES + "/{id}", id), admin, CON_VALIDOS.replace("Ana\"", "Elena\"")
                .replace("}", ",\"estado\":false}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre").value("Elena")).andExpect(jsonPath("$.estado").value(false))
                .andExpect(jsonPath("$.cuit").doesNotHaveJsonPath());
        enviar(put(CLIENTES + "/{id}", id), admin, CON_VALIDOS.replace("}", ",\"estado\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value(true));
        assertEquals(antes, legado(id));
        assertEquals(id, sql.queryForObject("select id_cliente from direcciones_envio_cliente where id_direccion_envio=?", Integer.class, direccion));
        enviar(get("/api/vendedor/clientes/{id}", id), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.idUsuario").value(usuario.getIdUsuario()))
                .andExpect(jsonPath("$.cuit").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.notaInterna").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.descuentoPorcentaje").doesNotHaveJsonPath());
    }

    @ParameterizedTest
    @ValueSource(strings = {"cuit", "condicionIva", "direccionFacturacion", "localidadFacturacion",
            "provinciaFacturacion", "notaInterna", "descuentoPorcentaje", "idUsuario", "password", "rol"})
    void rechazaCamposRetiradosInclusoConNull(String campo) throws Exception {
        String admin = token("ADMINISTRADOR");
        int id = id(enviar(post(CLIENTES), admin, CON_VALIDOS).andExpect(status().isCreated()), "idCliente");
        String datos = CON_VALIDOS.replace("}", ",\"" + campo + "\":null}");
        enviar(post(CLIENTES), admin, datos).andExpect(status().isBadRequest());
        enviar(put(CLIENTES + "/{id}", id), admin, datos.replace("}", ",\"estado\":true}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registroOnlineNoReclamaUnaFichaInternaConElMismoCorreo() throws Exception {
        String correo = UUID.randomUUID() + "@example.test";
        String admin = token("ADMINISTRADOR");
        var ficha = enviar(post(CLIENTES), admin, CON_VALIDOS.replace("ana@example.test", correo))
                .andExpect(status().isCreated());
        int idInterno = id(ficha, "idCliente");
        var registro = enviar(post("/api/auth/registro"), null, """
                {"nombre":"Ana","apellido":"Silva","email":"%s",
                 "password":"Ficticia para pruebas","confirmacionPassword":"Ficticia para pruebas"}
                """.formatted(correo)).andExpect(status().isOk());
        int online = id(registro, "IdCliente");
        assertTrue(online > 0);
        assertNotEquals(idInterno, online);
        assertNull(sql.queryForObject("select id_usuario from clientes where id_cliente=?", Integer.class, idInterno));
        assertNotNull(sql.queryForObject("select id_usuario from clientes where id_cliente=?", Integer.class, online));
    }

    @Test
    void bloqueaRutasRetiradasYSostieneLaAutorizacionPorRol() throws Exception {
        String admin = token("ADMINISTRADOR");
        String vendedor = token("VENDEDOR");
        enviar(get(CLIENTES + "-usuarios/clientes"), admin, null).andExpect(status().isForbidden());
        enviar(post(CLIENTES + "-usuarios"), admin, "{}").andExpect(status().isForbidden());
        enviar(get(CLIENTES + "-frecuentes"), admin, null).andExpect(status().isForbidden());
        enviar(patch(CLIENTES + "/1/descuento"), admin, "{}").andExpect(status().isForbidden());
        enviar(patch(CLIENTES + "/1/nota-interna"), admin, "{}").andExpect(status().isForbidden());
        enviar(get("/api/vendedor/clientes/1/historial"), vendedor, null).andExpect(status().isForbidden());
        enviar(post(CLIENTES), vendedor, CON_VALIDOS).andExpect(status().isForbidden());
        enviar(put(CLIENTES + "/1"), vendedor, CON_VALIDOS).andExpect(status().isForbidden());
        enviar(get("/api/vendedor/clientes"), token("CLIENTE"), null).andExpect(status().isForbidden());
        enviar(post(CLIENTES), null, CON_VALIDOS).andExpect(status().isUnauthorized());
    }

    @Test
    void productoConservaMayoristaLegadoYRechazaNuevasConfiguraciones() throws Exception {
        String admin = token("ADMINISTRADOR");
        int id = id(enviar(post(PRODUCTOS), admin, PRODUCTO).andExpect(status().isCreated()), "idProducto");
        sql.update("update productos set cantidad_minima_mayorista=3, porcentaje_descuento_mayorista=24 where id_producto=?", id);
        entidades.clear();
        for (String campo : new String[]{"cantidadMinimaMayorista", "porcentajeDescuentoMayorista"}) {
            String noPermitido = PRODUCTO.replace("}", ",\"" + campo + "\":null}");
            enviar(post(PRODUCTOS), admin, noPermitido).andExpect(status().isBadRequest());
            enviar(put(PRODUCTOS + "/{id}", id), admin, noPermitido).andExpect(status().isBadRequest());
        }
        enviar(put(PRODUCTOS + "/{id}", id), admin, PRODUCTO.replace("123.45", "129.99"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.precioVenta").value(129.99))
                .andExpect(jsonPath("$.cantidadMinimaMayorista").doesNotHaveJsonPath());
        assertEquals(3, sql.queryForObject("select cantidad_minima_mayorista from productos where id_producto=?", Integer.class, id));
        assertEquals(new BigDecimal("24.00"), sql.queryForObject(
                "select porcentaje_descuento_mayorista from productos where id_producto=?", BigDecimal.class, id));
    }

    private Object legado(int id) {
        return sql.queryForMap("""
                select id_usuario,cuit,condicion_iva,direccion_facturacion,localidad_facturacion,
                provincia_facturacion,descuento_porcentaje,nota_interna,fecha_alta from clientes where id_cliente=?
                """, id);
    }

    private Usuario crearUsuario(String rol) {
        var usuario = new Usuario();
        usuario.setNombre("Etapa QA");
        usuario.setEmail(UUID.randomUUID() + "@example.test");
        usuario.setPasswordHash("fixture");
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setRol(roles.findByNombre(rol).orElseThrow());
        usuario.setFechaAlta(LocalDateTime.now());
        return usuarios.saveAndFlush(usuario);
    }

    private String token(String rol) {
        return "Bearer " + jwt.generateToken(crearUsuario(rol));
    }

    private int id(ResultActions respuesta, String campo) throws Exception {
        return json.readTree(respuesta.andReturn().getResponse().getContentAsString()).path(campo).asInt();
    }

    private ResultActions enviar(AbstractMockHttpServletRequestBuilder<?> request, String token, String body) throws Exception {
        if (token != null) request.header("Authorization", token);
        if (body != null) request.contentType("application/json").content(body);
        return mvc.perform(request);
    }
}
