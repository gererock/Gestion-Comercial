package gestion_comercial.service.impl;

import gestion_comercial.entity.*;
import gestion_comercial.repository.*;
import gestion_comercial.security.JwtService;
import gestion_comercial.support.TestDatabaseGuard;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.*;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.stream.Stream;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers=TestDatabaseGuard.class)
@Transactional
class ConsultaGastoHttpTest {
    @Autowired MockMvc mvc;
    @Autowired GastoRepository gastos;
    @Autowired CategoriaGastoRepository categorias;
    @Autowired MedioPagoRepository medios;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired JwtService jwt;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate sql;
    @Value("${app.jwt.secret}") String secretoJwt;
    CategoriaGasto categoria, otra;
    MedioPago efectivo, transferencia;
    Usuario admin;
    LocalDate desde=LocalDate.of(2090,1,10), hasta=LocalDate.of(2090,1,20);

    @BeforeEach void preparar() {
        categoria=categorias.saveAndFlush(CategoriaGasto.builder().nombre("US57 "+UUID.randomUUID()).build());
        otra=categorias.saveAndFlush(CategoriaGasto.builder().nombre("US57 "+UUID.randomUUID()).build());
        efectivo=medios.saveAndFlush(new MedioPago(null,"US57 "+UUID.randomUUID(),true));
        transferencia=medios.saveAndFlush(new MedioPago(null,"US57 "+UUID.randomUUID(),true));
        admin=usuario("ADMINISTRADOR");
        guardar(desde.minusDays(1),categoria,efectivo,"900.00");
        guardar(desde,categoria,efectivo,"10.10");
        guardar(hasta,categoria,transferencia,"20.25");
        guardar(hasta,otra,efectivo,"30.30");
        guardar(hasta,otra,null,"40.40");
        guardar(hasta.plusDays(1),categoria,efectivo,"800.00");
        em.flush(); em.clear();
    }
    Usuario usuario(String rol) {
        var u=new Usuario(); u.setNombre("Ana");u.setApellido("Perez");u.setEmail(UUID.randomUUID()+"@test.local");
        u.setRol(roles.findByNombre(rol).orElseThrow());u.setEstado(EstadoUsuario.ACTIVO);
        u.setPasswordHash("test-no-login");u.setFechaAlta(LocalDateTime.now());return usuarios.saveAndFlush(u);
    }
    Gasto guardar(LocalDate fecha,CategoriaGasto c,MedioPago m,String monto) {
        return gastos.saveAndFlush(Gasto.builder().fecha(fecha).categoriaGasto(c).medioPago(m).usuario(admin)
                .descripcion("Gasto US57").monto(new BigDecimal(monto)).claveOperacion(UUID.randomUUID().toString()).build());
    }
    MockHttpServletRequestBuilder rango() {
        return get("/api/admin/gastos").param("periodo","RANGO").param("desde",desde.toString()).param("hasta",hasta.toString());
    }
    MockHttpServletRequestBuilder autorizado(MockHttpServletRequestBuilder req) {
        return req.header("Authorization","Bearer "+jwt.generateToken(admin));
    }
    @Test void sinAutenticacionDevuelve401() throws Exception {mvc.perform(rango()).andExpect(status().isUnauthorized());}
    @Test void tokenInvalidoDevuelve401() throws Exception {mvc.perform(rango().header("Authorization","Bearer invalido")).andExpect(status().isUnauthorized());}
    @ParameterizedTest @ValueSource(strings={"VENDEDOR","CLIENTE"})
    void otrosRolesDevuelven403(String rol) throws Exception {
        mvc.perform(rango().header("Authorization","Bearer "+jwt.generateToken(usuario(rol)))).andExpect(status().isForbidden());
    }
    @Test void administradorNoPuedeConsultarImportesNiDatosHistoricos() throws Exception {
        mvc.perform(autorizado(rango())).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.gastos").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.total").doesNotHaveJsonPath());
    }
    @ParameterizedTest @CsvSource({"true,false", "false,true", "true,true"})
    void filtrosIndividualesYCombinadosNoHabilitanLaConsulta(boolean porCategoria,boolean porMedio) throws Exception {
        var req=rango();
        if(porCategoria) req.param("idCategoriaGasto",categoria.getIdCategoriaGasto().toString());
        if(porMedio) req.param("idMedioPago",efectivo.getIdMedioPago().toString());
        mvc.perform(autorizado(req)).andExpect(status().isForbidden());
    }
    @Test void rangoSinResultadosTambienSeRechaza() throws Exception {
        mvc.perform(autorizado(get("/api/admin/gastos").param("desde","2091-01-01").param("hasta","2091-01-02")))
                .andExpect(status().isForbidden());
    }
    @ParameterizedTest @EnumSource(value=PeriodoConsultaGasto.class,names={"DIA","SEMANA","MES"})
    void periodosDelCalendarioNoHabilitanLaConsulta(PeriodoConsultaGasto periodo) throws Exception {
        mvc.perform(autorizado(get("/api/admin/gastos").param("periodo",periodo.name())
                .param("idCategoriaGasto",categoria.getIdCategoriaGasto().toString())))
                .andExpect(status().isForbidden());
    }
    @ParameterizedTest @CsvSource({"periodo,ANUAL", "desde,fecha", "hasta,2026-02-30", "idCategoriaGasto,abc", "idMedioPago,abc", "idCategoriaGasto,0", "idMedioPago,-1"})
    void seguridadPrecedeALaValidacionDeParametros(String parametro,String valor) throws Exception {
        mvc.perform(autorizado(get("/api/admin/gastos").param(parametro,valor))).andExpect(status().isForbidden());
    }
    @ParameterizedTest @ValueSource(strings={"idCategoriaGasto","idMedioPago"})
    void filtrosInexistentes(String parametro) throws Exception {
        mvc.perform(autorizado(rango().param(parametro,"2147483647"))).andExpect(status().isForbidden());
    }
    @Test void rangoInvertido() throws Exception {
        mvc.perform(autorizado(get("/api/admin/gastos").param("desde",hasta.toString()).param("hasta",desde.toString())))
                .andExpect(status().isForbidden());
    }
    static Stream<Arguments> operacionesRetiradas() {
        return Stream.of("ADMINISTRADOR", "VENDEDOR", "CLIENTE", "ANONIMO", "VENCIDO")
                .flatMap(rol -> Stream.of(
                        "GET /api/admin/gastos", "POST /api/admin/gastos",
                        "GET /api/admin/gastos/1", "GET /api/admin/categorias-gasto",
                        "GET /api/admin/categorias-gasto/{id}", "POST /api/admin/categorias-gasto",
                        "PUT /api/admin/categorias-gasto/{id}",
                        "PATCH /api/admin/categorias-gasto/{id}/activar",
                        "PATCH /api/admin/categorias-gasto/{id}/desactivar")
                        .map(operacion -> Arguments.of(rol, operacion)));
    }

    @ParameterizedTest
    @MethodSource("operacionesRetiradas")
    void bloqueaCadaOperacionYPreservaLosRegistros(String rol, String operacion) throws Exception {
        otra.setActiva(false);
        categorias.saveAndFlush(otra);
        var antes = huellaHistorica();
        String[] partes = operacion.split(" ", 2);
        String ruta = partes[1].replace("{id}", (partes[1].endsWith("/activar")
                ? otra.getIdCategoriaGasto() : categoria.getIdCategoriaGasto()).toString());
        var solicitud = request(HttpMethod.valueOf(partes[0]), ruta);
        if (!partes[0].equals("GET")) {
            String cuerpo = ruta.equals("/api/admin/gastos") ? """
                    {"idCategoriaGasto":%d,"idMedioPago":%d,"descripcion":"Registro bloqueado",
                     "monto":17.25,"fecha":"2020-01-01","claveOperacion":"%s"}
                    """.formatted(categoria.getIdCategoriaGasto(), efectivo.getIdMedioPago(), UUID.randomUUID())
                    : "{\"nombre\":\"Categoría bloqueada\",\"descripcion\":\"Prueba de exclusión\"}";
            solicitud.contentType("application/json").content(cuerpo);
        }
        if (rol.equals("VENCIDO")) {
            var vencido = new JwtService();
            ReflectionTestUtils.setField(vencido, "jwtSecret", secretoJwt);
            ReflectionTestUtils.setField(vencido, "jwtExpiration", -60_000L);
            solicitud.header("Authorization", "Bearer " + vencido.generateToken(admin));
        } else if (!rol.equals("ANONIMO")) {
            solicitud.header("Authorization", "Bearer " + jwt.generateToken(rol.equals("ADMINISTRADOR") ? admin : usuario(rol)));
        }
        mvc.perform(solicitud).andExpect(status().is(rol.equals("ANONIMO") || rol.equals("VENCIDO") ? 401 : 403));
        assertEquals(antes, huellaHistorica());
    }

    private List<Object> huellaHistorica() {
        return List.of(
                sql.queryForObject("select count(*) from gastos", Long.class),
                sql.queryForObject("select count(*) from categorias_gasto", Long.class),
                sql.queryForList("select row_to_json(g)::text from gastos g where id_usuario=? order by id_gasto",
                        String.class, admin.getIdUsuario()),
                sql.queryForList("select row_to_json(c)::text from categorias_gasto c where id_categoria_gasto in (?,?) order by id_categoria_gasto",
                        String.class, categoria.getIdCategoriaGasto(), otra.getIdCategoriaGasto()),
                sql.queryForList("select row_to_json(m)::text from medios_pago m where id_medio_pago in (?,?) order by id_medio_pago",
                        String.class, efectivo.getIdMedioPago(), transferencia.getIdMedioPago()),
                sql.queryForObject("select row_to_json(u)::text from usuarios u where id_usuario=?",
                        String.class, admin.getIdUsuario()));
    }

    @Test void consultaPersonalizadaOrdenaYConservaMedioPagoNulo() {
        var r=gastos.buscarPorFiltros(desde,hasta,null,null);
        assertEquals(4,r.size());assertNull(r.getFirst().getMedioPago());
        assertEquals(desde,r.getLast().getFecha());
        assertTrue(r.get(0).getIdGasto()>r.get(1).getIdGasto());
    }
    @Test void consultaPersonalizadaAdmiteRangosAbiertos() {
        assertEquals(4,gastos.buscarPorFiltros(desde,null,categoria.getIdCategoriaGasto(),null).size()+gastos.buscarPorFiltros(null,desde.minusDays(1),categoria.getIdCategoriaGasto(),null).size());
        assertEquals(1,gastos.buscarPorFiltros(null,desde.minusDays(1),categoria.getIdCategoriaGasto(),null).size());
    }
}

