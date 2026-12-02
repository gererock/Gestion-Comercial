
package gestion_comercial.service.impl;

import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.MedioPago;
import gestion_comercial.entity.Producto;
import gestion_comercial.repository.MedioPagoRepository;
import gestion_comercial.repository.ProductoRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.support.TestDatabaseGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
class CheckoutFlujoPostgresTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired ProductoRepository productos;
    @Autowired MedioPagoRepository medios;
    @Autowired UsuarioRepository usuarios;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate sql;
    @Autowired org.springframework.context.ApplicationContext contexto;
    @Autowired gestion_comercial.security.JwtService jwt;

    @Test
    void registroLoginEnvioYRetiroPersistenLosImportesDeLaOfertaYReservanStock() throws Exception {
        Comprador comprador = registrarYEntrar();
        Producto producto = producto(EstadoProducto.ACTIVO, true, true);
        assertEquals(18000, json.readTree(mvc.perform(get("/api/public/catalogo/productos/" + producto.getIdProducto()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("precioOferta").asInt());
        // El carrito pudo haberse armado con el precio anterior.
        producto.setPrecioVenta(new BigDecimal("25000.00"));
        productos.saveAndFlush(producto);
        sql.update("update clientes set descuento_porcentaje=25 where id_cliente=?", comprador.cliente());

        Comprador otroCliente = registrarYEntrar();
        int direccion = direccion(comprador);
        mvc.perform(get("/api/cliente/direcciones-envio/" + direccion).header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.calle").value("San Martin"));
        mvc.perform(get("/api/cliente/direcciones-envio/" + direccion).header("Authorization", otroCliente.token()))
                .andExpect(status().isBadRequest());

        int transferencia = medio("Transferencia"), efectivo = medio("Efectivo");
        var clave = UUID.randomUUID();
        String cuerpo = cuerpo(producto.getIdProducto(), 2, transferencia, "ENVIO", direccion, clave);
        mvc.perform(post("/api/cliente/pedidos").contentType("application/json").content(cuerpo))
                .andExpect(status().isUnauthorized());
        int pedido = json.readTree(mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estadoPago").value("PENDIENTE"))
                .andExpect(jsonPath("$.estadoPedido").value("PENDIENTE_APROBACION"))
                .andExpect(jsonPath("$.total").value(45000))
                .andReturn().getResponse().getContentAsString()).path("idPedido").asInt();

        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(cuerpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.idPedido").value(pedido));

        mvc.perform(get("/api/cliente/pedidos/" + pedido).header("Authorization", comprador.token()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cliente/pedidos/" + pedido).header("Authorization", otroCliente.token()))
                .andExpect(status().isNotFound());

        assertEquals(comprador.cliente(), sql.queryForObject("select id_cliente from pedidos where id_pedido=?", Integer.class, pedido));
        assertEquals(transferencia, sql.queryForObject("select id_medio_pago from pedidos where id_pedido=?", Integer.class, pedido));
        assertEquals("San Martin 100, 2A", sql.queryForObject("select direccion_envio from pedidos where id_pedido=?", String.class, pedido));
        assertEquals(new BigDecimal("45000.00"), sql.queryForObject("select total from pedidos where id_pedido=?", BigDecimal.class, pedido));
        assertEquals(new BigDecimal("0.00"), sql.queryForObject("select descuento_cliente+descuento_mayorista from pedidos where id_pedido=?", BigDecimal.class, pedido));
        assertEquals(new BigDecimal("45000.00"), sql.queryForObject("select subtotal from detalle_pedido where id_pedido=?", BigDecimal.class, pedido));
        assertEquals(2, sql.queryForObject("""
                select r.cantidad from reservas_stock r join detalle_pedido d using (id_detalle_pedido)
                where d.id_pedido=? and r.estado='ACTIVA'
                """, Integer.class, pedido));
        assertEquals(3, productos.findById(producto.getIdProducto()).orElseThrow().getStockActual());

        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token()).contentType("application/json")
                        .content(cuerpo(producto.getIdProducto(), 1, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.medioEntrega").value("RETIRO_LOCAL"))
                .andExpect(jsonPath("$.estadoPago").value("PENDIENTE"));
    }

    @Test
    void rechazaProductosNoPublicosYRestriccionesSinCrearPedidos() throws Exception {
        var comprador = registrarYEntrar();
        var activo = producto(EstadoProducto.ACTIVO, true, false);
        var pausado = producto(EstadoProducto.PAUSADO, true, false);
        var oculto = producto(EstadoProducto.ACTIVO, false, false);
        var otroMedio = medios.saveAndFlush(new MedioPago(null, "Tarjeta QA", true));
        var efectivo = medio("Efectivo");
        for (var noPublico : new Producto[]{pausado, oculto}) {
            mvc.perform(get("/api/public/catalogo").param("nombre", noPublico.getNombre()))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get("/api/public/catalogo/productos/" + noPublico.getIdProducto()))
                    .andExpect(status().isNotFound());
            rechazar(comprador, cuerpo(noPublico.getIdProducto(), 1, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        }
        rechazar(comprador, cuerpo(Integer.MAX_VALUE, 1, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        rechazar(comprador, cuerpo(activo.getIdProducto(), 6, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        rechazar(comprador, cuerpo(activo.getIdProducto(), 0, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID()), 400);
        rechazar(comprador, """
                {"claveConfirmacion":"%s","productos":[],"idMedioPago":%d,"medioEntrega":"RETIRO_LOCAL"}
                """.formatted(UUID.randomUUID(), efectivo), 400);
        rechazar(comprador, cuerpo(activo.getIdProducto(), 1, efectivo, "ENVIO", null, UUID.randomUUID()), 409);
        rechazar(comprador, cuerpo(activo.getIdProducto(), 1, efectivo, "ENVIO", direccion(comprador), UUID.randomUUID()), 409);

        var otroComprador = registrarYEntrar();
        int direccionAjena = direccion(otroComprador);
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json")
                        .content(cuerpo(activo.getIdProducto(), 2, efectivo, "ENVIO", direccionAjena, UUID.randomUUID())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("dirección")));
        rechazar(comprador, cuerpo(activo.getIdProducto(), 1, otroMedio.getIdMedioPago(), "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        mvc.perform(get("/api/cliente/medios-pago").header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/cliente/medios-pago/" + otroMedio.getIdMedioPago()).header("Authorization", comprador.token()))
                .andExpect(status().isNotFound());
        assertEquals(0, sql.queryForObject("select count(*) from pedidos where id_cliente=?", Integer.class, comprador.cliente()));
        assertEquals(5, productos.findById(activo.getIdProducto()).orElseThrow().getStockActual());
    }


    @Test
    void misPedidosUnificaTodosLosEstadosYConservaImportesYDireccionHistoricos() throws Exception {
        Comprador comprador = registrarYEntrar();
        Comprador otro = registrarYEntrar();
        String ruta = "/api/cliente/pedidos";
        mvc.perform(get(ruta).header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

        var fecha = java.time.LocalDateTime.of(2025, 5, 10, 10, 0);
        int primero = pedidoDeConsulta(comprador, "PENDIENTE_APROBACION", fecha.minusDays(1), false, "ONLINE");
        mvc.perform(get(ruta).header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idPedido").value(primero));

        var ids = new java.util.ArrayList<Integer>();
        ids.add(primero);
        String[] estados = {"PENDIENTE_APROBACION", "CONFIRMADO", "EN_PREPARACION", "LISTO_PARA_RETIRAR",
                "LISTO_PARA_ENVIAR", "ENVIADO", "ENTREGADO", "CANCELADO"};
        for (int i = 1; i < estados.length; i++) {
            ids.add(pedidoDeConsulta(comprador, estados[i], fecha, i >= 4 && i <= 6, "ONLINE"));
        }
        int entregado = ids.get(6);
        int ajeno = pedidoDeConsulta(otro, "ENTREGADO", fecha.plusDays(1), true, "ONLINE");
        int local = pedidoDeConsulta(comprador, "ENTREGADO", fecha.plusDays(1), false, "LOCAL");

        var producto = producto(EstadoProducto.ACTIVO, true, false);
        sql.update("""
                insert into detalle_pedido(id_pedido,id_producto,cantidad,precio_unitario,descuento_aplicado,subtotal)
                values(?,?,2,100,20,180)
                """, entregado, producto.getIdProducto());
        producto.setPrecioVenta(new BigDecimal("99999.50"));
        productos.saveAndFlush(producto);

        var listado = mvc.perform(get(ruta).param("idCliente", String.valueOf(otro.cliente()))
                        .header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(estados.length));
        for (int pos = 0; pos < estados.length; pos++) {
            int i = estados.length - 1 - pos;
            listado.andExpect(jsonPath("$[" + pos + "].idPedido").value(ids.get(i)))
                    .andExpect(jsonPath("$[" + pos + "].estadoPedido").value(estados[i]));
        }
        listado.andExpect(jsonPath("$[1].estadoPago").value("PAGADO"))
                .andExpect(jsonPath("$[1].medioEntrega").value("ENVIO"))
                .andExpect(jsonPath("$[7].medioEntrega").value("RETIRO_LOCAL"));

        mvc.perform(get(ruta + "/" + entregado).header("Authorization", comprador.token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.direccionEnvio").value("Domicilio historico 123"))
                .andExpect(jsonPath("$.medioPago").value("Efectivo"))
                .andExpect(jsonPath("$.total").value(180))
                .andExpect(jsonPath("$.descuentoOferta").value(20))
                .andExpect(jsonPath("$.productos[0].idProducto").value(producto.getIdProducto()))
                .andExpect(jsonPath("$.productos[0].nombre").value(producto.getNombre()))
                .andExpect(jsonPath("$.productos[0].cantidad").value(2))
                .andExpect(jsonPath("$.productos[0].precioUnitario").value(100))
                .andExpect(jsonPath("$.productos[0].subtotal").value(180));

        for (int id : new int[]{ajeno, local, 0, -1, Integer.MAX_VALUE}) {
            mvc.perform(get(ruta + "/" + id).header("Authorization", comprador.token()))
                    .andExpect(status().isNotFound());
        }
        mvc.perform(get(ruta + "/no-es-un-id").header("Authorization", comprador.token()))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/cliente/historial-compras").header("Authorization", comprador.token()))
                .andExpect(status().isNotFound());
    }

    @Test
    void misPedidosProtegeListadoYDetalleYRespetaLosPermisosDeOtrosRoles() throws Exception {
        Comprador comprador = registrarYEntrar();
        var mapper = new gestion_comercial.security.JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(mapper, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(mapper, "jwtExpiration", -1000L);
        var cliente = usuarios.findByEmailIgnoreCase(comprador.correo()).orElseThrow();
        String vencido = "Bearer " + mapper.generateToken(cliente);

        for (String ruta : new String[]{"/api/cliente/pedidos", "/api/cliente/pedidos/1"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
            mvc.perform(get(ruta).header("Authorization", vencido)).andExpect(status().isUnauthorized());
        }
        for (String rol : new String[]{"admin", "vendedor"}) {
            var usuario = usuarios.findByEmailIgnoreCase(rol + "@gestion.local").orElseThrow();
            String token = "Bearer " + jwt.generateToken(usuario);
            mvc.perform(get("/api/cliente/pedidos").header("Authorization", token))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/vendedor/pedidos/pendientes").header("Authorization", token))
                    .andExpect(status().isOk());
            if (rol.equals("admin")) {
                mvc.perform(get("/api/admin/ventas").header("Authorization", token))
                        .andExpect(status().isOk());
            }
        }
    }


    @Test
    void consultaVendedorSeparaPendientesYLeeImportesYReservasPersistidos() throws Exception {
        Comprador comprador = registrarYEntrar();
        var fecha = java.time.LocalDateTime.of(2025, 5, 10, 10, 0);
        String[] estados = {"PENDIENTE_APROBACION", "CONFIRMADO", "EN_PREPARACION", "LISTO_PARA_RETIRAR",
                "LISTO_PARA_ENVIAR", "ENVIADO", "ENTREGADO", "CANCELADO"};
        var ids = new java.util.ArrayList<Integer>();
        for (String estado : estados) {
            ids.add(pedidoDeConsulta(comprador, estado, fecha, true, "ONLINE"));
        }
        int pendiente = ids.getFirst();
        int local = pedidoDeConsulta(comprador, "ENTREGADO", fecha, false, "LOCAL");
        var pr = producto(EstadoProducto.ACTIVO, true, false);
        int linea = sql.queryForObject("""
                insert into detalle_pedido(id_pedido,id_producto,cantidad,precio_unitario,descuento_aplicado,subtotal)
                values(?,?,2,100,20,180) returning id_detalle_pedido
                """, Integer.class, pendiente, pr.getIdProducto());
        sql.update("insert into reservas_stock(id_detalle_pedido,cantidad,estado) values(?,2,'ACTIVA')", linea);
        sql.update("update pedidos set descuento_mayorista=10, descuento_cliente=5, total=165 where id_pedido=?", pendiente);
        pr.setPrecioVenta(new BigDecimal("123456"));
        pr.setStockActual(0);
        productos.saveAndFlush(pr);

        String ruta = "/api/vendedor/pedidos";
        String filtro = sql.queryForObject("select numero_pedido from pedidos where id_pedido=?", String.class, pendiente);
        String vendedor = "Bearer " + jwt.generateToken(usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow());
        String admin = "Bearer " + jwt.generateToken(usuarios.findByEmailIgnoreCase("admin@gestion.local").orElseThrow());

        for (String token : new String[]{vendedor, admin}) {

            var bandeja = json.readTree(mvc.perform(get(ruta + "/pendientes").header("Authorization", token))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            var idsVisibles = new java.util.HashSet<Integer>();
            bandeja.forEach(item -> {
                assertEquals("PENDIENTE_APROBACION", item.path("estadoPedido").asText());
                idsVisibles.add(item.path("idPedido").asInt());
            });
            assertTrue(idsVisibles.contains(pendiente));
            assertFalse(idsVisibles.contains(local));
            assertTrue(ids.stream().skip(1).noneMatch(idsVisibles::contains));

            mvc.perform(get(ruta + "/pendientes").param("busqueda", filtro).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].idPedido").value(pendiente))
                    .andExpect(jsonPath("$[0].estadoPedido").value("PENDIENTE_APROBACION"));
            mvc.perform(get(ruta + "/pendientes").param("busqueda", "Pedido sin coincidencias " + UUID.randomUUID())
                            .header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get(ruta + "/pendientes").param("estadoPedido", "CANCELADO").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            mvc.perform(get(ruta + "/pendientes").param("estadoPedido", "ENTREGADO").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
            for (int i = 0; i < ids.size(); i++) {
                mvc.perform(get(ruta + "/" + ids.get(i)).header("Authorization", token))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.estadoPedido").value(estados[i]));
            }
            for (int id : new int[]{local, Integer.MAX_VALUE}) {
                mvc.perform(get(ruta + "/" + id).header("Authorization", token)).andExpect(status().isNotFound());
            }
        }

        mvc.perform(get(ruta + "/" + pendiente).header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.direccionEnvio").value("Domicilio historico 123"))
                .andExpect(jsonPath("$.total").value(165)).andExpect(jsonPath("$.descuentoOferta").value(20))
                .andExpect(jsonPath("$.descuentoMayorista").value(10)).andExpect(jsonPath("$.descuentoCliente").value(5))
                .andExpect(jsonPath("$.productos[0].cantidad").value(2))
                .andExpect(jsonPath("$.productos[0].precioUnitario").value(100))
                .andExpect(jsonPath("$.productos[0].subtotal").value(180))
                .andExpect(jsonPath("$.productos[0].stockDisponible").value(0))
                .andExpect(jsonPath("$.productos[0].cantidadReserva").value(2))
                .andExpect(jsonPath("$.productos[0].estadoReserva").value("ACTIVA"))
                .andExpect(jsonPath("$.productos[0].stockSuficiente").value(true));

        var vencido = new gestion_comercial.security.JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtExpiration", -1000L);
        var usuarioVendedor = usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow();
        for (String path : new String[]{ruta + "/pendientes", ruta + "/" + pendiente}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer " + vencido.generateToken(usuarioVendedor)))
                    .andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", comprador.token())).andExpect(status().isForbidden());
        }
    }

    private int pedidoDeConsulta(Comprador comprador, String estado, java.time.LocalDateTime fecha,
                                 boolean envio, String tipoVenta) {
        Integer vendedor = tipoVenta.equals("LOCAL")
                ? usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow().getIdUsuario()
                : null;
        return sql.queryForObject("""
                insert into pedidos(numero_pedido,id_cliente,id_medio_pago,tipo_venta,estado_pedido,estado_pago,
                    medio_entrega,localidad_envio,direccion_envio,fecha_creacion,fecha_actualizacion,
                    subtotal,descuento_oferta,total,id_vendedor_responsable)
                values(?,?,?,?,?,?,?,?,?,?,?,200,20,180,?) returning id_pedido
                """, Integer.class, "QA-" + UUID.randomUUID().toString().substring(0, 12),
                comprador.cliente(), medio("Efectivo"), tipoVenta, estado,
                estado.equals("ENTREGADO") ? "PAGADO" : "PENDIENTE",
                envio ? "ENVIO" : "RETIRO_LOCAL", envio ? "VILLA_MARIA" : null,
                envio ? "Domicilio historico 123" : null, fecha, fecha, vendedor);
    }

    private void rechazar(Comprador comprador, String cuerpo, int estado) throws Exception {
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token()).contentType("application/json").content(cuerpo))
                .andExpect(status().is(estado));
    }

    private Producto producto(EstadoProducto estado, boolean online, boolean oferta) {
        var producto = new Producto();
        producto.setNombre("QA " + UUID.randomUUID());
        producto.setEstado(estado);
        producto.setPublicadoOnline(online);
        producto.setStockActual(5);
        producto.setPrecioVenta(new BigDecimal("20000.00"));
        producto.setCantidadMinimaMayorista(2);
        producto.setPorcentajeDescuentoMayorista(new BigDecimal("20"));
        producto.setEnOferta(oferta);
        if (oferta) producto.setPorcentajeDescuentoOferta(new BigDecimal("10"));
        return productos.saveAndFlush(producto);
    }

    private int medio(String nombre) {
        return medios.findAll().stream().filter(m -> nombre.equals(m.getNombre())).findFirst().orElseThrow().getIdMedioPago();
    }

    private record Comprador(int cliente, String correo, String token) {}

    private Comprador registrarYEntrar() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        String clave = "clave ficticia de prueba";
        String respuesta = mvc.perform(post("/api/auth/registro").contentType("application/json").content("""
                {"nombre":"Ana","apellido":"Paz","email":"%s","password":"%s","confirmacionPassword":"%s"}
                """.formatted(email, clave, clave))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertTrue(encoder.matches(clave, usuarios.findByEmailIgnoreCase(email).orElseThrow().getPasswordHash()));
        String login = mvc.perform(post("/api/auth/login").contentType("application/json").content("""
                {"email":"%s","password":"%s"}
                """.formatted(email, clave))).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        int cliente = json.readTree(respuesta).path("IdCliente").asInt();
        assertTrue(cliente > 0);
        return new Comprador(cliente, email, "Bearer " + json.readTree(login).path("token").asText());
    }

    private int direccion(Comprador comprador) throws Exception {
        String respuesta = mvc.perform(post("/api/cliente/direcciones-envio").header("Authorization", comprador.token())
                .contentType("application/json").content("""
                {"calle":"San Martin","numero":"100","pisoDepartamento":"2A","localidad":"VILLA_MARIA"}
                """)).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(respuesta).path("idDireccionEnvio").asInt();
    }

    private String cuerpo(int producto, int cantidad, int pago, String entrega, Integer direccion, UUID clave) {
        return """
                {"claveConfirmacion":"%s","productos":[{"idProducto":%d,"cantidad":%d,"precioUnitario":1}],
                "idMedioPago":%d,"medioEntrega":"%s","idDireccionEnvio":%s,"idCliente":99999,"estadoPago":"PAGADO","total":1}
                """.formatted(clave, producto, cantidad, pago, entrega, direccion);
    }
}
