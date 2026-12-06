package gestion_comercial.service.impl;

import gestion_comercial.dto.request.ReposicionStockRequest;
import gestion_comercial.repository.MovimientoStockRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.security.JwtService;
import gestion_comercial.support.TestDatabaseGuard;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
class StockAdministradorHttpTest {
    private static final String STOCK = "/api/admin/stock";
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired UsuarioRepository usuarios;
    @Autowired JwtService jwt;
    @Autowired ObjectMapper json;
    @Autowired ReposicionStockService reposiciones;
    @MockitoSpyBean MovimientoStockRepository movimientos;
    @Value("${app.jwt.secret}") String jwtSecret;

    private final List<Integer> productos = new ArrayList<>();
    private final List<Integer> usuariosPrueba = new ArrayList<>();
    private final String prefijo = "Stock QA " + UUID.randomUUID();
    private String admin;
    private int producto;
    private int adminId;

    @BeforeEach
    void datos() {
        TestDatabaseGuard.validarNombre(sql.queryForObject("select current_database()", String.class));
        admin = token("ADMINISTRADOR");
        adminId = usuariosPrueba.getFirst();
        producto = producto(5, 3);
    }

    @AfterEach
    void limpiarDatosPropios() {
        for (int id : productos) {
            List<Integer> pedidos = sql.queryForList("select id_pedido from detalle_pedido where id_producto=?", Integer.class, id);
            sql.update("delete from reservas_stock where id_detalle_pedido in (select id_detalle_pedido from detalle_pedido where id_producto=?)", id);
            sql.update("delete from movimientos_stock where id_producto=?", id);
            sql.update("delete from detalle_pedido where id_producto=?", id);
            for (int pedido : pedidos) sql.update("delete from pedidos where id_pedido=?", pedido);
            sql.update("delete from productos where id_producto=?", id);
        }
        for (int id : usuariosPrueba) {
            sql.update("delete from clientes where id_usuario=?", id);
            sql.update("delete from usuarios where id_usuario=?", id);
        }
    }

    @Test
    void reposicionValidaYReintentoConDatosOriginales() throws Exception {
        String clave = UUID.randomUUID().toString();
        String cuerpo = datos(producto, "3", clave, null, "Entrega de proveedor");
        for (int i = 0; i < 2; i++) {
            mvc.perform(post(STOCK + "/reposiciones").header("Authorization", admin)
                    .contentType("application/json").content(cuerpo))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.idUsuario").value(adminId))
                    .andExpect(jsonPath("$.stockAnterior").value(5)).andExpect(jsonPath("$.stockPosterior").value(8))
                    .andExpect(jsonPath("$.tipoMovimiento").value("ENTRADA"))
                    .andExpect(jsonPath("$.origen").value("REPOSICION_STOCK"))
                    .andExpect(jsonPath("$.observacion").value("Entrega de proveedor"))
                    .andExpect(jsonPath("$.fecha").isNotEmpty());
        }
        assertEquals(409, escribir("/reposiciones", admin, datos(producto, "3", clave, null, "Otro motivo")));
        assertEquals(8, stock(producto));
        assertEquals(1, cantidadMovimientos(producto));
    }

    @Test
    void reposicionRechazaProductoInexistenteYCantidadesInvalidas() throws Exception {
        for (String cantidad : List.of("", "0", "-1", "1.5", "1000001")) {
            assertEquals(400, escribir("/reposiciones", admin, datos(producto, cantidad, UUID.randomUUID().toString(), null, null)));
            assertEquals(400, escribir("/ajustes", admin, datos(producto, cantidad, UUID.randomUUID().toString(), "POSITIVO", "Motivo")));
        }
        assertEquals(404, escribir("/reposiciones", admin, datos(Integer.MAX_VALUE, "1", UUID.randomUUID().toString(), null, null)));
        assertEquals(5, stock(producto));
        assertEquals(0, cantidadMovimientos(producto));
    }

    @Test
    void ajustesExigenMotivoYNoPuedenConsumirMasQueElStockLibre() throws Exception {
        for (String motivo : new String[]{null, "  ", "a".repeat(501)}) {
            assertEquals(400, escribir("/ajustes", admin, datos(producto, "1", UUID.randomUUID().toString(), "POSITIVO", motivo)));
        }
        String positivo = datos(producto, "2", UUID.randomUUID().toString(), "POSITIVO", "Corrección");
        assertEquals(201, escribir("/ajustes", admin, positivo));
        assertEquals(201, escribir("/ajustes", admin, positivo));
        assertEquals(409, escribir("/ajustes", admin, datos(producto, "8", UUID.randomUUID().toString(), "NEGATIVO", "Conteo")));
        assertEquals(201, escribir("/ajustes", admin, datos(producto, "7", UUID.randomUUID().toString(), "NEGATIVO", "Conteo")));
        assertEquals(0, stock(producto));
        assertEquals(List.of("AJUSTE_POSITIVO", "AJUSTE_NEGATIVO"), sql.queryForList("""
                select tipo_movimiento from movimientos_stock where id_producto=? order by id_movimiento_stock
                """, String.class, producto));
    }

    @Test
    void falloAlGuardarMovimientoRevierteElStockYaEnviadoAPostgres() {
        var fallo = new IllegalStateException("Fallo deliberado del movimiento");
        doAnswer(invocacion -> {
            movimientos.flush();
            assertEquals(8, stock(producto));
            throw fallo;
        }).when(movimientos).saveAndFlush(any());
        assertSame(fallo, assertThrows(IllegalStateException.class, () -> reposiciones.registrar(
                new ReposicionStockRequest(String.valueOf(producto), "3", UUID.randomUUID().toString(), null),
                usuarios.findById(adminId).orElseThrow().getEmail())));
        assertEquals(5, stock(producto));
        assertEquals(0, cantidadMovimientos(producto));
    }

    @Test
    void dosSolicitudesIgualesYColisionEntreDistintosProductos() throws Exception {
        String clave = UUID.randomUUID().toString();
        String cuerpo = datos(producto, "3", clave, null, null);
        assertEquals(List.of(201, 201), carrera(() -> escribir("/reposiciones", admin, cuerpo),
                () -> escribir("/reposiciones", admin, cuerpo)));
        assertEquals(8, stock(producto));
        assertEquals(1, cantidadMovimientos(producto));

        int otro = producto(5, 1);
        String compartida = UUID.randomUUID().toString();
        assertEquals(List.of(201, 409), carrera(
                () -> escribir("/reposiciones", admin, datos(producto, "2", compartida, null, null)),
                () -> escribir("/ajustes", admin, datos(otro, "2", compartida, "POSITIVO", "Conteo"))));
        assertEquals(15, stock(producto) + stock(otro));
        assertEquals(2, cantidadMovimientos(producto) + cantidadMovimientos(otro));
    }

    @Test
    void reposicionYCheckoutOVentaLocalConservanAmbasActualizaciones() throws Exception {
        String cliente = cliente();
        for (boolean online : new boolean[]{true, false}) {
            int id = producto(5, 3);
            assertEquals(List.of(201, 201), carrera(
                    () -> escribir("/reposiciones", admin, datos(id, "3", UUID.randomUUID().toString(), null, null)),
                    () -> online ? checkout(id, cliente, 2).getResponse().getStatus() : venta(id, 2)));
            assertEquals(6, stock(id));
            assertEquals(2, cantidadMovimientos(id));
            assertEquals(online ? 2 : 0, reservaActiva(id));
        }
    }

    @Test
    void ajusteNegativoCompiteConCheckoutOVentaLocalPorElMismoStockLibre() throws Exception {
        String cliente = cliente();
        for (boolean online : new boolean[]{true, false}) {
            int id = producto(5, 3);
            assertEquals(List.of(201, 409), carrera(
                    () -> escribir("/ajustes", admin, datos(id, "4", UUID.randomUUID().toString(), "NEGATIVO", "Rotura")),
                    () -> online ? checkout(id, cliente, 2).getResponse().getStatus() : venta(id, 2)));
            assertTrue(stock(id) == 1 || stock(id) == 3);
            assertEquals(1, cantidadMovimientos(id));
            assertEquals(online && stock(id) == 3 ? 2 : 0, reservaActiva(id));
        }
    }

    @Test
    void edicionYModificacionAdministrativaConservanAmbosCambios() throws Exception {
        String edicion = """
                {"nombre":"Producto QA editado","precioVenta":23000,"enOferta":false,
                 "estado":"ACTIVO","publicadoOnline":true}
                """;
        assertEquals(List.of(200, 201), carrera(
                () -> escribir("/ajustes", admin, datos(producto, "2", UUID.randomUUID().toString(), "NEGATIVO", "Conteo")),
                () -> enviar(put("/api/productos/{id}", producto), admin, edicion).getResponse().getStatus()));
        assertEquals(3, stock(producto));
        assertEquals(1, cantidadMovimientos(producto));
        assertEquals("Producto QA editado", sql.queryForObject("select nombre from productos where id_producto=?", String.class, producto));
    }

    @Test
    void ajusteYCancelacionLiberanSoloLaReservaDelPedido() throws Exception {
        String cliente = cliente();
        var pedido = checkout(producto, cliente, 2);
        assertEquals(201, pedido.getResponse().getStatus());
        int idPedido = json.readTree(pedido.getResponse().getContentAsString()).path("idPedido").asInt();
        assertEquals(2, reservaActiva(producto));
        assertEquals(List.of(200, 201), carrera(
                () -> escribir("/ajustes", admin, datos(producto, "2", UUID.randomUUID().toString(), "NEGATIVO", "Rotura")),
                () -> mvc.perform(patch("/api/vendedor/pedidos/{id}/cancelar", idPedido).header("Authorization", admin))
                        .andReturn().getResponse().getStatus()));
        assertEquals(3, stock(producto));
        assertEquals(0, reservaActiva(producto));
        assertEquals(3, cantidadMovimientos(producto));
    }

    @Test
    void historialConFiltrosCombinadosYPermisosDeLectura() throws Exception {
        sql.update("""
                insert into movimientos_stock(id_producto,id_usuario,tipo_movimiento,origen,cantidad,stock_anterior,stock_posterior,fecha)
                values (?,?,'RESERVA','RESERVA_PEDIDO',2,7,5,?)
                """, producto, adminId, LocalDate.of(2001, 4, 5).atTime(12, 0));
        String ruta = STOCK + "/movimientos";
        mvc.perform(get(ruta).header("Authorization", admin).param("idProducto", String.valueOf(producto))
                        .param("tipoMovimiento", "RESERVA").param("origen", "RESERVA_PEDIDO")
                        .param("fechaDesde", "2001-04-05").param("fechaHasta", "2001-04-05"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].stockAnterior").value(7)).andExpect(jsonPath("$[0].stockPosterior").value(5))
                .andExpect(jsonPath("$[0].idUsuario").value(adminId));
        mvc.perform(get(ruta).header("Authorization", admin).param("idProducto", String.valueOf(producto))
                .param("origen", "VENTA_LOCAL")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(ruta).header("Authorization", admin).param("fechaDesde", "2001-04-06")
                .param("fechaHasta", "2001-04-05")).andExpect(status().isBadRequest());
        mvc.perform(post(ruta).header("Authorization", admin)).andExpect(status().isMethodNotAllowed());
        for (String rol : List.of("VENDEDOR", "CLIENTE")) {
            String token = token(rol);
            mvc.perform(get(ruta).header("Authorization", token)).andExpect(status().isForbidden());
            assertEquals(403, escribir("/reposiciones", token, datos(producto, "1", UUID.randomUUID().toString(), null, null)));
            assertEquals(403, escribir("/ajustes", token, datos(producto, "1", UUID.randomUUID().toString(), "NEGATIVO", "Conteo")));
        }
        mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
        mvc.perform(post(STOCK + "/ajustes").header("Authorization", "Bearer invalido"))
                .andExpect(status().isUnauthorized());
        String vencido = Jwts.builder().subject(usuarios.findById(adminId).orElseThrow().getEmail())
                .claim("rol", "ADMINISTRADOR").expiration(Date.from(Instant.now().minusSeconds(600)))
                .signWith(Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8))).compact();
        assertEquals(401, escribir("/reposiciones", "Bearer " + vencido,
                datos(producto, "1", UUID.randomUUID().toString(), null, null)));
        mvc.perform(get(STOCK + "/productos-bajo-stock").header("Authorization", admin))
                .andExpect(status().isForbidden());
    }

    @Test
    void clasificacionYFiltroCompartidosIncluyenCeroSoloSiMinimoEsPositivo() throws Exception {
        int cero = producto(0, 3), ceroMinimoCero = producto(0, 0);
        int bajo = producto(1, 3), limite = producto(3, 3);
        for (String token : List.of(admin, token("VENDEDOR"))) {
            for (var esperado : List.of(List.of(cero, "SIN_STOCK"), List.of(ceroMinimoCero, "SIN_STOCK"),
                    List.of(bajo, "BAJO_STOCK"), List.of(limite, "LIMITE_MINIMO"), List.of(producto, "DISPONIBLE"))) {
                mvc.perform(get("/api/productos").header("Authorization", token).param("idProducto", esperado.getFirst().toString()))
                        .andExpect(status().isOk()).andExpect(jsonPath("$[0].estadoStock").value(esperado.get(1)));
            }
            var respuesta = mvc.perform(get("/api/productos").header("Authorization", token)
                    .param("nombre", prefijo).param("bajoStock", "true")).andExpect(status().isOk()).andReturn();
            var ids = json.readTree(respuesta.getResponse().getContentAsString()).valueStream()
                    .map(n -> n.path("idProducto").asInt()).sorted().toList();
            assertEquals(List.of(cero, bajo), ids);
        }
    }

    private int escribir(String ruta, String token, String body) throws Exception {
        return enviar(post(STOCK + ruta), token, body).getResponse().getStatus();
    }

    private MvcResult enviar(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        return mvc.perform(request.header("Authorization", token).contentType("application/json").content(body)).andReturn();
    }

    private String datos(int id, String cantidad, String clave, String tipo, String observacion) {
        var objeto = json.createObjectNode().put("idProducto", String.valueOf(id)).put("cantidad", cantidad)
                .put("claveOperacion", clave).put("observacion", observacion);
        if (tipo != null) objeto.put("tipoAjuste", tipo);
        return objeto.toString();
    }

    private int producto(int libre, int minimo) {
        int id = sql.queryForObject("""
                insert into productos(nombre,precio_venta,stock_actual,stock_minimo,publicado_online)
                values (?,20000,?,?,true) returning id_producto
                """, Integer.class, prefijo, libre, minimo);
        productos.add(id);
        return id;
    }

    private String token(String rol) {
        int id = sql.queryForObject("""
                insert into usuarios(nombre,email,id_rol,password_hash)
                select 'Stock QA', ?, id_rol, 'fixture' from roles where nombre=? returning id_usuario
                """, Integer.class, UUID.randomUUID() + "@example.test", rol);
        usuariosPrueba.add(id);
        return "Bearer " + jwt.generateToken(usuarios.findById(id).orElseThrow());
    }

    private String cliente() {
        String token = token("CLIENTE");
        sql.update("insert into clientes(nombre,id_usuario) values ('Stock QA',?)", usuariosPrueba.getLast());
        return token;
    }

    private int efectivo() {
        return sql.queryForObject("select id_medio_pago from medios_pago where nombre='Efectivo' and activo", Integer.class);
    }

    private MvcResult checkout(int id, String token, int cantidad) throws Exception {
        return enviar(post("/api/cliente/pedidos"), token, """
                {"claveConfirmacion":"%s","productos":[{"idProducto":%d,"cantidad":%d}],
                "idMedioPago":%d,"medioEntrega":"RETIRO_LOCAL"}
                """.formatted(UUID.randomUUID(), id, cantidad, efectivo()));
    }

    private int venta(int id, int cantidad) throws Exception {
        return enviar(post("/api/vendedor/ventas-locales"), admin, """
                {"claveOperacion":"%s","items":[{"idProducto":%d,"cantidad":%d}],"idMedioPago":%d,"estadoPago":"PAGADO"}
                """.formatted(UUID.randomUUID(), id, cantidad, efectivo())).getResponse().getStatus();
    }

    private int stock(int id) {
        return sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, id);
    }

    private int cantidadMovimientos(int id) {
        return sql.queryForObject("select count(*) from movimientos_stock where id_producto=?", Integer.class, id);
    }

    private int reservaActiva(int id) {
        return sql.queryForObject("""
                select coalesce(sum(r.cantidad),0) from reservas_stock r join detalle_pedido d using(id_detalle_pedido)
                where d.id_producto=? and r.estado='ACTIVA'
                """, Integer.class, id);
    }

    private List<Integer> carrera(Callable<Integer> a, Callable<Integer> b) throws Exception {
        var listos = new CountDownLatch(2);
        var inicio = new CountDownLatch(1);
        try (var ejecutor = Executors.newFixedThreadPool(2)) {
            var primero = ejecutor.submit(() -> simultanea(a, listos, inicio));
            var segundo = ejecutor.submit(() -> simultanea(b, listos, inicio));
            assertTrue(listos.await(5, TimeUnit.SECONDS));
            inicio.countDown();
            return List.of(primero.get(12, TimeUnit.SECONDS), segundo.get(12, TimeUnit.SECONDS)).stream().sorted().toList();
        } finally {
            inicio.countDown();
        }
    }

    private int simultanea(Callable<Integer> operacion, CountDownLatch listos, CountDownLatch inicio) throws Exception {
        listos.countDown();
        assertTrue(inicio.await(5, TimeUnit.SECONDS));
        return operacion.call();
    }
}
