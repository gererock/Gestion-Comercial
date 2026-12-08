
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
    @Autowired jakarta.persistence.EntityManager em;
    @Autowired org.springframework.context.ApplicationContext contexto;
    @Autowired gestion_comercial.security.JwtService jwt;

    @Test
    void registroLoginEnvioYRetiroPersistenLosImportesDeLaOfertaYReservanStock() throws Exception {
        sql.update("""
                update configuracion_comercio set monto_minimo_envio=25000,
                    permite_envio_villa_maria=true, permite_envio_villa_nueva=true
                """);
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
        sql.update("""
                update configuracion_comercio set monto_minimo_envio=25000,
                    permite_envio_villa_maria=true, permite_envio_villa_nueva=true
                """);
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

        String adminVencido = "Bearer " + mapper.generateToken(
                usuarios.findByEmailIgnoreCase("admin@gestion.local").orElseThrow());
        mvc.perform(post("/api/medios-pago").header("Authorization", adminVencido)
                        .contentType("application/json").content("{\"nombre\":\"Medio QA\"}"))
                .andExpect(status().isUnauthorized());
        for (String ruta : new String[]{"monto-minimo-envio", "localidades-envio"}) {
            mvc.perform(put("/api/configuracion-comercio/" + ruta).header("Authorization", adminVencido)
                            .contentType("application/json").content("{}"))
                    .andExpect(status().isUnauthorized());
        }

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
                assertFalse(java.util.Set.of("ENTREGADO", "CANCELADO").contains(item.path("estadoPedido").asText()));
                assertTrue(idsVisibles.add(item.path("idPedido").asInt()));
            });
            assertTrue(idsVisibles.containsAll(ids.subList(0, 6)));
            assertFalse(idsVisibles.contains(local));
            assertTrue(ids.stream().skip(6).noneMatch(idsVisibles::contains));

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
                if (i < 6) {
                    String numero = sql.queryForObject("select numero_pedido from pedidos where id_pedido=?", String.class, ids.get(i));
                    mvc.perform(get(ruta + "/pendientes").header("Authorization", token)
                                    .param("busqueda", numero).param("estadoPedido", estados[i])
                                    .param("medioEntrega", "ENVIO").param("estadoPago", "PENDIENTE"))
                            .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                            .andExpect(jsonPath("$[0].idPedido").value(ids.get(i)));
                }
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


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"RETIRO_LOCAL", "ENVIO"})
    void cicloVendedorConsumeReservaSinDescontarDosVecesYGestionaPago(String entrega) throws Exception {
        var comprador = registrarYEntrar();
        boolean envio = entrega.equals("ENVIO");
        Producto producto = producto(EstadoProducto.ACTIVO, true, false);
        producto.setStockActual(2);
        productos.saveAndFlush(producto);
        int id = confirmarParaGestion(comprador, producto, entrega, envio ? direccion(comprador) : null);
        // Persiste la reserva del checkout antes de preparar el importe legado por SQL.
        em.flush();
        sql.update("""
                update pedidos set descuento_mayorista=90, descuento_cliente=50, total=subtotal-140
                where id_pedido=?
                """, id);
        sql.update("""
                update detalle_pedido set descuento_aplicado=90, subtotal=precio_unitario*cantidad-90
                where id_pedido=?
                """, id);
        var importesLegados = importesPersistidos(id);
        em.clear();
        String vendedor = tokenOperador("vendedor");
        String admin = tokenOperador("admin");
        String ruta = "/api/vendedor/pedidos/" + id;

        mvc.perform(patch(ruta + "/aprobar")).andExpect(status().isUnauthorized());
        mvc.perform(patch(ruta + "/aprobar").header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
        mvc.perform(patch(ruta + "/aprobar").header("Authorization", comprador.token())).andExpect(status().isForbidden());
        var expirado = new gestion_comercial.security.JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(expirado, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(expirado, "jwtExpiration", -1000L);
        var operador = usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow();
        mvc.perform(patch(ruta + "/aprobar").header("Authorization", "Bearer " + expirado.generateToken(operador)))
                .andExpect(status().isUnauthorized());
        cambiar(ruta + "/estado", vendedor, "{\"estadoPedido\":\"CONFIRMADO\"}", 409);
        cambiar(ruta + "/aprobar", vendedor, null, 200)
                .andExpect(jsonPath("$.estadoPedido").value("CONFIRMADO"))
                .andExpect(jsonPath("$.fechaActualizacion").isNotEmpty());
        cambiar(ruta + "/aprobar", admin, null, 409);
        cambiar(ruta + "/cancelar", admin, null, 409);
        assertEquals("ACTIVA", estadoReservaGestion(id));
        assertEquals(importesLegados, importesPersistidos(id));
        verificarMisPedidos(comprador, id, "CONFIRMADO", "PENDIENTE");

        String[] pasos = envio ? new String[]{"EN_PREPARACION", "LISTO_PARA_ENVIAR", "ENVIADO", "ENTREGADO"}
                : new String[]{"EN_PREPARACION", "LISTO_PARA_RETIRAR", "ENTREGADO"};
        cambiar(ruta + "/estado", comprador.token(), "{\"estadoPedido\":\"EN_PREPARACION\"}", 403);
        cambiar(ruta + "/estado", vendedor, "{\"estadoPedido\":\"ENTREGADO\"}", 409);
        for (String paso : pasos) {
            var cuerpo = "{\"estadoPedido\":\"" + paso + "\"}";
            cambiar(ruta + "/estado", vendedor, cuerpo, 200).andExpect(jsonPath("$.estadoPedido").value(paso));
            cambiar(ruta + "/estado", vendedor, cuerpo, 409);
            if (paso.equals("EN_PREPARACION")) {
                cambiar(ruta + "/estado", vendedor,
                        "{\"estadoPedido\":\"" + (envio ? "LISTO_PARA_RETIRAR" : "LISTO_PARA_ENVIAR") + "\"}", 409);
            }
            verificarMisPedidos(comprador, id, paso, "PENDIENTE");
        }
        cambiar(ruta + "/cancelar", vendedor, null, 409);
        em.flush();
        assertEquals("CONSUMIDA", estadoReservaGestion(id));
        assertEquals(importesLegados, importesPersistidos(id));
        assertNotNull(sql.queryForObject("select r.fecha_cierre from reservas_stock r join detalle_pedido d "
                + "using(id_detalle_pedido) where d.id_pedido=?", java.sql.Timestamp.class, id));
        assertEquals(0, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, producto.getIdProducto()));
        assertEquals(1, sql.queryForObject("select count(*) from movimientos_stock where id_producto=?", Integer.class, producto.getIdProducto()));

        cambiar(ruta + "/pago", comprador.token(), "{\"estadoPago\":\"PAGADO\"}", 403);
        cambiar(ruta + "/pago", admin, "{}", 400);
        cambiar(ruta + "/pago", admin, "{\"estadoPago\":\"INVALIDO\"}", 400);
        cambiar(ruta + "/pago", admin, "{\"estadoPago\":\"PENDIENTE\",\"descripcionPago\":\"  Pago   en revision  \"}", 200)
                .andExpect(jsonPath("$.descripcionPago").value("Pago en revision"));
        cambiar(ruta + "/pago", admin, "{\"estadoPago\":\"PAGADO\"}", 200)
                .andExpect(jsonPath("$.estadoPago").value("PAGADO"))
                .andExpect(jsonPath("$.descripcionPago").isEmpty())
                .andExpect(jsonPath("$.medioPago").value(envio ? "Transferencia" : "Efectivo"));
        em.flush();
        var fecha = sql.queryForObject("select fecha_actualizacion from pedidos where id_pedido=?", java.sql.Timestamp.class, id);
        cambiar(ruta + "/pago", admin, "{\"estadoPago\":\"PAGADO\"}", 200);
        em.flush();
        assertEquals(fecha, sql.queryForObject("select fecha_actualizacion from pedidos where id_pedido=?", java.sql.Timestamp.class, id));
        verificarMisPedidos(comprador, id, "ENTREGADO", "PAGADO");
        assertEquals(importesLegados, importesPersistidos(id));
        cambiar(ruta + "/pago", vendedor, "{\"estadoPago\":\"PENDIENTE\"}", 200);
        verificarMisPedidos(comprador, id, "ENTREGADO", "PENDIENTE");
    }

    private Object importesPersistidos(int id) {
        return sql.queryForList("""
                select p.subtotal as bruto,p.total,p.descuento_oferta,p.descuento_mayorista,p.descuento_cliente,
                       d.precio_unitario,d.costo_unitario,d.descuento_aplicado,d.subtotal
                from pedidos p join detalle_pedido d using(id_pedido)
                where id_pedido=? order by d.id_detalle_pedido
                """, id);
    }

    @Test
    void decisionCompletaSoloLaReservaFaltanteYRechazaPedidosFueraDelFlujo() throws Exception {
        var comprador = registrarYEntrar();
        String operador = tokenOperador("vendedor");
        Producto producto = producto(EstadoProducto.ACTIVO, true, false);
        int id = confirmarParaGestion(comprador, producto, "RETIRO_LOCAL", null);
        String ruta = "/api/vendedor/pedidos/" + id;
        sql.update("update reservas_stock set cantidad=1 where id_detalle_pedido in "
                + "(select id_detalle_pedido from detalle_pedido where id_pedido=?)", id);
        sql.update("update productos set stock_actual=0 where id_producto=?", producto.getIdProducto());
        em.clear();
        cambiar(ruta + "/aprobar", operador, null, 409);
        assertEquals("PENDIENTE_APROBACION", sql.queryForObject("select estado_pedido from pedidos where id_pedido=?", String.class, id));
        sql.update("update productos set stock_actual=1 where id_producto=?", producto.getIdProducto());
        em.clear();
        cambiar(ruta + "/aprobar", operador, null, 200);
        em.flush();
        assertEquals(0, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, producto.getIdProducto()));
        assertEquals(2, sql.queryForObject("select r.cantidad from reservas_stock r join detalle_pedido d "
                + "using(id_detalle_pedido) where d.id_pedido=?", Integer.class, id));
        assertEquals(1, sql.queryForObject("select cantidad from movimientos_stock where id_producto=? "
                + "order by id_movimiento_stock desc limit 1", Integer.class, producto.getIdProducto()));

        for (EstadoProducto estado : new EstadoProducto[]{EstadoProducto.PAUSADO, EstadoProducto.DISCONTINUADO}) {
            Producto otro = producto(EstadoProducto.ACTIVO, true, false);
            int cancelable = confirmarParaGestion(comprador, otro, "RETIRO_LOCAL", null);
            otro.setEstado(estado);
            productos.saveAndFlush(otro);
            String url = "/api/vendedor/pedidos/" + cancelable;
            cambiar(url + "/aprobar", operador, null, 409);
            cambiar(url + "/cancelar", operador, null, 200).andExpect(jsonPath("$.estadoPedido").value("CANCELADO"));
            cambiar(url + "/cancelar", operador, null, 409);
            cambiar(url + "/aprobar", operador, null, 409);
            cambiar(url + "/estado", operador, "{\"estadoPedido\":\"ENTREGADO\"}", 409);
            cambiar(url + "/pago", operador, "{\"estadoPago\":\"PAGADO\"}", 409);
            cambiar(url + "/pago", operador, "{\"estadoPago\":\"PENDIENTE\",\"descripcionPago\":\"Cambio no permitido\"}", 409);
            mvc.perform(get(url + "/pago").header("Authorization", operador)).andExpect(status().isOk())
                    .andExpect(jsonPath("$.estadoPago").value("PENDIENTE"))
                    .andExpect(jsonPath("$.descripcionPago").isEmpty());
            em.flush();
            assertEquals("LIBERADA", estadoReservaGestion(cancelable));
            assertEquals(5, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, otro.getIdProducto()));
            assertEquals(1, sql.queryForObject("select count(*) from movimientos_stock where id_producto=? and tipo_movimiento='LIBERACION_RESERVA'",
                    Integer.class, otro.getIdProducto()));
            verificarMisPedidos(comprador, cancelable, "CANCELADO", "PENDIENTE");
        }

        int local = pedidoDeConsulta(comprador, "ENTREGADO", java.time.LocalDateTime.now(), false, "LOCAL");
        String inexistente = "/api/vendedor/pedidos/" + Integer.MAX_VALUE;
        for (String accion : new String[]{"/aprobar", "/cancelar", "/estado", "/pago"}) {
            String body = accion.equals("/estado") ? "{\"estadoPedido\":\"ENTREGADO\"}"
                    : accion.equals("/pago") ? "{\"estadoPago\":\"PAGADO\"}" : null;
            cambiar("/api/vendedor/pedidos/" + local + accion, operador, body, 409);
            cambiar(inexistente + accion, operador, body, 404);
        }
    }

    private int confirmarParaGestion(Comprador comprador, Producto producto, String entrega, Integer direccion) throws Exception {
        return json.readTree(mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json")
                        .content(cuerpo(producto.getIdProducto(), 2, medio(entrega.equals("ENVIO") ? "Transferencia" : "Efectivo"),
                                entrega, direccion, UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("idPedido").asInt();
    }

    private org.springframework.test.web.servlet.ResultActions cambiar(String ruta, String token, String datos, int codigo) throws Exception {
        var request = patch(ruta).header("Authorization", token);
        if (datos != null) request.contentType("application/json").content(datos);
        return mvc.perform(request).andExpect(status().is(codigo));
    }

    private String tokenOperador(String nombre) {
        return "Bearer " + jwt.generateToken(usuarios.findByEmailIgnoreCase(nombre + "@gestion.local").orElseThrow());
    }

    private String estadoReservaGestion(int id) {
        return sql.queryForObject("select r.estado from reservas_stock r join detalle_pedido d using(id_detalle_pedido) "
                + "where d.id_pedido=?", String.class, id);
    }

    private void verificarMisPedidos(Comprador comprador, int id, String estado, String pago) throws Exception {
        mvc.perform(get("/api/cliente/pedidos/" + id).header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estadoPedido").value(estado))
                .andExpect(jsonPath("$.estadoPago").value(pago));
    }


    @Test
    void consultaClientesDelVendedorConservaBusquedaYRestringeHistorialYDatosInternos() throws Exception {
        var comprador = registrarYEntrar();
        var otro = registrarYEntrar();
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        sql.update("""
                update clientes set nombre=?, apellido=?, dni=?, telefono=?, correo=?,
                razon_social='Fiscal QA', nota_interna='Nota privada QA', descuento_porcentaje=12.50
                where id_cliente=?
                """, "Marcela" + sufijo, "Acosta" + sufijo, "DNI" + sufijo, "Tel" + sufijo,
                "Busca" + sufijo + "@example.test", comprador.cliente());
        sql.update("update clientes set estado=false where id_cliente=?", otro.cliente());
        em.clear();
        int idPedido = pedidoDeConsulta(comprador, "ENTREGADO", java.time.LocalDateTime.now(), false, "ONLINE");
        var ruta = "/api/vendedor/clientes";
        var vendedor = tokenOperador("vendedor");
        var admin = tokenOperador("admin");
        for (String campo : new String[]{"MARCELA", "aCoStA", "dni", "TEL", "Busca"}) {
            mvc.perform(get(ruta).param("busqueda", campo + sufijo.substring(0, 6)).header("Authorization", vendedor))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].idCliente").value(comprador.cliente()))
                    .andExpect(jsonPath("$[0].estado").value(true))
                    .andExpect(jsonPath("$[0].descuentoPorcentaje").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$[0].razonSocial").doesNotHaveJsonPath())
                    .andExpect(jsonPath("$[0].notaInterna").doesNotHaveJsonPath());
        }
        mvc.perform(get(ruta).param("busqueda", "NoCoincide" + sufijo).header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(ruta + "/" + otro.cliente()).header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value(false))
                .andExpect(jsonPath("$.dni").isEmpty());
        String detalle = ruta + "/" + comprador.cliente();
        mvc.perform(get(detalle).header("Authorization", admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.razonSocial").value("Fiscal QA"))
                .andExpect(jsonPath("$.notaInterna").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.descuentoPorcentaje").doesNotHaveJsonPath());
        mvc.perform(get(ruta + "/" + Integer.MAX_VALUE).header("Authorization", vendedor))
                .andExpect(status().isNotFound());
        mvc.perform(put("/api/admin/clientes/" + comprador.cliente()).header("Authorization", vendedor)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        var expirado = new gestion_comercial.security.JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(expirado, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(expirado, "jwtExpiration", -1000L);
        String jwtVencido = "Bearer " + expirado.generateToken(
                usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow());
        for (String path : new String[]{ruta, detalle, detalle + "/historial", detalle + "/historial/" + idPedido}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", jwtVencido)).andExpect(status().isUnauthorized());
            mvc.perform(get(path).header("Authorization", comprador.token())).andExpect(status().isForbidden());
        }
        for (String path : new String[]{detalle + "/historial", detalle + "/historial/" + idPedido}) {
            mvc.perform(get(path).header("Authorization", vendedor)).andExpect(status().isForbidden());
            mvc.perform(get(path).header("Authorization", admin)).andExpect(status().isOk());
        }
        verificarMisPedidos(comprador, idPedido, "ENTREGADO", "PAGADO");
    }


    @Test
    void consultaInternaDeProductosRespetaFiltrosPermisosYStockLibreTrasReservar() throws Exception {
        var cliente = registrarYEntrar();
        String vendedor = tokenOperador("vendedor");
        String admin = tokenOperador("admin");
        String prefijo = "Consulta" + UUID.randomUUID().toString().substring(0, 8);
        int categoria = sql.queryForObject("insert into categorias(nombre) values(?) returning id_categoria", Integer.class, prefijo);
        int vacia = sql.queryForObject("insert into categorias(nombre) values(?) returning id_categoria", Integer.class, prefijo + " Vacia");
        int marca = sql.queryForObject("insert into marcas(nombre) values(?) returning id_marca", Integer.class, prefijo);
        int reservado = productoParaConsulta(prefijo + " Reservado", categoria, marca, 2, 1, "ACTIVO", true);
        int bajo = productoParaConsulta(prefijo + " Bajo", categoria, null, 1, 2, "ACTIVO", false);
        int igual = productoParaConsulta(prefijo + " Igual", categoria, null, 2, 2, "PAUSADO", false);
        int superior = productoParaConsulta(prefijo + " Superior", null, null, 4, 2, "DISCONTINUADO", false);
        int idPedido = confirmarParaGestion(cliente, productos.findById(reservado).orElseThrow(), "RETIRO_LOCAL", null);
        em.flush();
        assertEquals("ACTIVA", estadoReservaGestion(idPedido));
        assertEquals(1, sql.queryForObject("select count(*) from movimientos_stock where id_producto=?", Integer.class, reservado));

        String api = "/api/productos";
        for (String token : new String[]{vendedor, admin}) {
            mvc.perform(get(api).param("nombre", prefijo.toUpperCase()).header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(4));
            mvc.perform(get(api).param("nombre", prefijo.toLowerCase() + " reservado").header("Authorization", token))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].idProducto").value(reservado))
                    .andExpect(jsonPath("$[0].categoria").value(prefijo))
                    .andExpect(jsonPath("$[0].marca").value(prefijo))
                    .andExpect(jsonPath("$[0].precioVenta").value(20000))
                    .andExpect(jsonPath("$[0].porcentajeDescuentoOferta").value(10))
                    .andExpect(jsonPath("$[0].stockActual").value(0))
                    .andExpect(jsonPath("$[0].stockMinimo").value(1))
                    .andExpect(jsonPath("$[0].estadoStock").value("SIN_STOCK"));
            for (String estado : new String[]{"ACTIVO", "PAUSADO", "DISCONTINUADO"}) {
                mvc.perform(get(api).param("nombre", prefijo).param("estado", estado).header("Authorization", token))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(estado.equals("ACTIVO") ? 2 : 1))
                        .andExpect(jsonPath("$[0].estado").value(estado));
            }
        }
        for (int id : new int[]{bajo, igual, superior}) {
            String estadoStock = id == bajo ? "BAJO_STOCK" : id == igual ? "LIMITE_MINIMO" : "DISPONIBLE";
            mvc.perform(get(api).param("idProducto", String.valueOf(id)).header("Authorization", vendedor))
                    .andExpect(status().isOk()).andExpect(jsonPath("$[0].estadoStock").value(estadoStock))
                    .andExpect(jsonPath("$[0].marca").isEmpty());
        }
        mvc.perform(get(api).param("nombre", prefijo).param("idCategoria", String.valueOf(categoria))
                        .param("estado", "ACTIVO").param("bajoStock", "true").header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(api).param("idCategoria", String.valueOf(vacia)).header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(api).param("idMarca", String.valueOf(marca)).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(api).param("idProducto", String.valueOf(Integer.MAX_VALUE)).header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        for (String id : new String[]{"-1", "0", "incorrecto", "2147483648"}) {
            mvc.perform(get(api).param("idProducto", id).header("Authorization", vendedor))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/public/catalogo/productos/" + reservado)).andExpect(status().isOk())
                .andExpect(jsonPath("$.stockDisponible").value(0)).andExpect(jsonPath("$.disponible").value(false));
        mvc.perform(get("/api/vendedor/ventas-locales/productos").param("idProducto", String.valueOf(reservado))
                        .header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/vendedor/ventas-locales/productos").param("idProducto", String.valueOf(bajo))
                        .header("Authorization", vendedor))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].stockActual").value(1));

        mvc.perform(get(api)).andExpect(status().isUnauthorized());
        mvc.perform(get(api).header("Authorization", "Bearer invalido")).andExpect(status().isUnauthorized());
        mvc.perform(get(api).header("Authorization", cliente.token())).andExpect(status().isForbidden());
        var vencido = new gestion_comercial.security.JwtService();
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtSecret",
                contexto.getEnvironment().getRequiredProperty("app.jwt.secret"));
        org.springframework.test.util.ReflectionTestUtils.setField(vencido, "jwtExpiration", -1000L);
        var usuario = usuarios.findByEmailIgnoreCase("vendedor@gestion.local").orElseThrow();
        mvc.perform(get(api).header("Authorization", "Bearer " + vencido.generateToken(usuario)))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(api + "/" + bajo).header("Authorization", vendedor)
                        .contentType("application/json").content("{\"precioVenta\":1}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch(api + "/" + bajo + "/pausar").header("Authorization", vendedor))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/admin/stock/ajustes").header("Authorization", vendedor)
                        .contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    private int productoParaConsulta(String nombre, Integer categoria, Integer marca, int stock, int minimo, String estado, boolean oferta) {
        return sql.queryForObject("""
                insert into productos(nombre,id_categoria,id_marca,precio_venta,stock_actual,stock_minimo,estado,
                                      en_oferta,porcentaje_descuento_oferta)
                values(?,?,?,20000,?,?,?,?,?) returning id_producto
                """, Integer.class, nombre, categoria, marca, stock, minimo, estado, oferta, oferta ? 10 : null);
    }


    @Test
    void ventaLocalUsaSoloStockLibreYRechazaCantidadesInvalidasSinEscribir() throws Exception {
        var comprador = registrarYEntrar();
        var producto = producto(EstadoProducto.ACTIVO, true, false);
        producto.setStockActual(2);
        productos.saveAndFlush(producto);
        int pedidoOnline = confirmarParaGestion(comprador, producto, "RETIRO_LOCAL", null);
        int id = producto.getIdProducto();
        int pago = medio("Efectivo");
        String ruta = "/api/vendedor/ventas-locales";
        String vendedor = tokenOperador("vendedor");
        String payload = """
                {"items":[{"idProducto":%d,"cantidad":%s}],"idMedioPago":%d,"estadoPago":"PAGADO","claveOperacion":"%s"}
                """;
        for (String cantidad : new String[]{"0", "-1", "1.25", "null", "\"\""}) {
            mvc.perform(post(ruta).header("Authorization", vendedor).contentType("application/json")
                            .content(payload.formatted(id, cantidad, pago, UUID.randomUUID())))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post(ruta).header("Authorization", vendedor).contentType("application/json")
                        .content(payload.formatted(id, "1", pago, UUID.randomUUID())))
                .andExpect(status().isConflict());
        assertEquals("ACTIVA", estadoReservaGestion(pedidoOnline));
        assertEquals(0, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, id));
        assertEquals(1, sql.queryForObject("select count(*) from movimientos_stock where id_producto=?", Integer.class, id));
        assertEquals(0, sql.queryForObject("""
                select count(*) from detalle_pedido d join pedidos p using(id_pedido)
                where d.id_producto=? and p.tipo_venta='LOCAL'
                """, Integer.class, id));

        var otro = producto(EstadoProducto.ACTIVO, false, false);
        var cuerpo = """
                {"items":[{"idProducto":%d,"cantidad":2,"precioUnitario":1}],
                "subtotal":1,"total":1,"idMedioPago":%d,"estadoPago":"PAGADO","claveOperacion":"%s"}
                """.formatted(otro.getIdProducto(), pago, UUID.randomUUID());
        mvc.perform(post(ruta).header("Authorization", vendedor).contentType("application/json").content(cuerpo))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(40000))
                .andExpect(jsonPath("$.descuentoMayorista").value(0))
                .andExpect(jsonPath("$.items[0].precioUnitario").value(20000));
    }

    @Test
    void mediosDePagoAdminProtegenHistorialYConservanReintento() throws Exception {
        String ruta = "/api/medios-pago";
        String admin = tokenOperador("admin");
        String vendedor = tokenOperador("vendedor");
        var comprador = registrarYEntrar();
        String nombre = "Vale QA " + UUID.randomUUID();
        String cuerpoNombre = json.writeValueAsString(java.util.Map.of("nombre", nombre));
        for (String token : new String[]{vendedor, comprador.token()}) {
            mvc.perform(post(ruta).header("Authorization", token).contentType("application/json").content(cuerpoNombre))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(ruta).contentType("application/json").content(cuerpoNombre))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(ruta).header("Authorization", admin).contentType("application/json").content("{\"nombre\":\"   \"}"))
                .andExpect(status().isBadRequest());
        var creado = mvc.perform(post(ruta).header("Authorization", admin).contentType("application/json").content(cuerpoNombre))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.activo").value(true)).andReturn();
        int id = json.readTree(creado.getResponse().getContentAsString()).path("idMedioPago").asInt();
        for (String repetido : new String[]{nombre, nombre.toUpperCase(java.util.Locale.ROOT)}) {
            mvc.perform(post(ruta).header("Authorization", admin).contentType("application/json")
                            .content(json.writeValueAsString(java.util.Map.of("nombre", repetido))))
                    .andExpect(status().isConflict());
        }
        String nombreNuevo = nombre + " modificado";
        String nuevo = json.writeValueAsString(java.util.Map.of("nombre", nombreNuevo));
        mvc.perform(put(ruta + "/" + id).header("Authorization", admin).contentType("application/json").content(nuevo))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nombre").value(nombreNuevo));
        mvc.perform(patch(ruta + "/" + id + "/desactivar").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(false));
        mvc.perform(patch(ruta + "/" + id + "/activar").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.activo").value(true));
        mvc.perform(get(ruta + "/" + Integer.MAX_VALUE).header("Authorization", admin)).andExpect(status().isNotFound());

        var producto = producto(EstadoProducto.ACTIVO, true, false);
        int efectivo = medio("Efectivo"), transferencia = medio("Transferencia");
        String compra = cuerpo(producto.getIdProducto(), 1, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID());
        var guardado = mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(compra))
                .andExpect(status().isCreated()).andReturn();
        int pedido = json.readTree(guardado.getResponse().getContentAsString()).path("idPedido").asInt();
        mvc.perform(put(ruta + "/" + efectivo).header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"Efectivo modificado\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch(ruta + "/" + efectivo + "/desactivar").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(patch(ruta + "/" + transferencia + "/desactivar").header("Authorization", admin))
                .andExpect(status().isConflict());
        rechazar(comprador, cuerpo(producto.getIdProducto(), 1, efectivo, "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(compra))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.idPedido").value(pedido))
                .andExpect(jsonPath("$.total").value(20000)).andExpect(jsonPath("$.estadoPago").value("PENDIENTE"));
        assertEquals(efectivo, sql.queryForObject("select id_medio_pago from pedidos where id_pedido=?", Integer.class, pedido));
        assertEquals(1, sql.queryForObject("select count(*) from pedidos where id_cliente=?", Integer.class, comprador.cliente()));
    }

    @Test
    void configuracionEnviosValidaLosDosGuardadosYElCheckoutUsaElMinimoVigente() throws Exception {
        String base = "/api/configuracion-comercio/";
        String minima = base + "monto-minimo-envio";
        String localidades = base + "localidades-envio";
        String publica = "/api/public/configuracion-comercio/";
        String admin = tokenOperador("admin");
        var comprador = registrarYEntrar();
        var producto = producto(EstadoProducto.ACTIVO, true, false);
        int direccion = direccion(comprador);
        int efectivo = medio("Efectivo");

        for (String ruta : new String[]{minima, localidades}) {
            mvc.perform(get(ruta).header("Authorization", admin)).andExpect(status().isOk());
            for (String token : new String[]{tokenOperador("vendedor"), comprador.token()}) {
                mvc.perform(put(ruta).header("Authorization", token).contentType("application/json").content("{}"))
                        .andExpect(status().isForbidden());
            }
            mvc.perform(put(ruta).contentType("application/json").content("{}")).andExpect(status().isUnauthorized());
        }
        for (String invalido : new String[]{"null", "-1", "0.001", "10000000000", "\"no numérico\""}) {
            mvc.perform(put(minima).header("Authorization", admin).contentType("application/json")
                            .content("{\"montoMinimoEnvio\":" + invalido + "}"))
                    .andExpect(status().isBadRequest());
        }
        for (String valido : new String[]{"0", "123.45", "20000"}) {
            mvc.perform(put(minima).header("Authorization", admin).contentType("application/json")
                            .content("{\"montoMinimoEnvio\":" + valido + "}"))
                    .andExpect(status().isOk());
            mvc.perform(get(publica + "monto-minimo-envio")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.montoMinimoEnvio").value(Double.parseDouble(valido)));
        }
        for (boolean maria : new boolean[]{true, false}) {
            for (boolean nueva : new boolean[]{true, false}) {
                mvc.perform(put(localidades).header("Authorization", admin).contentType("application/json")
                                .content("{\"permiteEnvioVillaMaria\":" + maria + ",\"permiteEnvioVillaNueva\":" + nueva + "}"))
                        .andExpect(status().isOk());
                mvc.perform(get(publica + "envio")).andExpect(status().isOk())
                        .andExpect(jsonPath("$.permiteEnvioVillaMaria").value(maria))
                        .andExpect(jsonPath("$.permiteEnvioVillaNueva").value(nueva))
                        .andExpect(jsonPath("$.montoMinimoEnvio").value(20000));
            }
        }
        mvc.perform(put(localidades).header("Authorization", admin).contentType("application/json")
                        .content("{\"permiteEnvioVillaMaria\":\"Otra localidad\",\"permiteEnvioVillaNueva\":false}"))
                .andExpect(status().isBadRequest());

        int retiro = confirmarParaGestion(comprador, producto, "RETIRO_LOCAL", null);
        assertEquals("RETIRO_LOCAL", sql.queryForObject(
                "select medio_entrega from pedidos where id_pedido=?", String.class, retiro));
        String envio = cuerpo(producto.getIdProducto(), 1, efectivo, "ENVIO", direccion, UUID.randomUUID());
        rechazar(comprador, envio, 409);
        mvc.perform(put(localidades).header("Authorization", admin).contentType("application/json")
                        .content("{\"permiteEnvioVillaMaria\":true,\"permiteEnvioVillaNueva\":false}"))
                .andExpect(status().isOk());
        mvc.perform(put(minima).header("Authorization", admin).contentType("application/json")
                        .content("{\"montoMinimoEnvio\":20000.01}")).andExpect(status().isOk());
        rechazar(comprador, envio, 409);
        assertEquals(1, sql.queryForObject("select count(*) from pedidos where id_cliente=?", Integer.class, comprador.cliente()));
        assertEquals(3, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, producto.getIdProducto()));
        assertEquals(2, sql.queryForObject(
                "select sum(r.cantidad) from reservas_stock r join detalle_pedido d using(id_detalle_pedido) where d.id_producto=? and r.estado='ACTIVA'",
                Integer.class, producto.getIdProducto()));
        mvc.perform(put(minima).header("Authorization", admin).contentType("application/json")
                        .content("{\"montoMinimoEnvio\":20000}")).andExpect(status().isOk());
        var respuesta = mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(envio))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(20000)).andReturn();
        int id = json.readTree(respuesta.getResponse().getContentAsString()).path("idPedido").asInt();
        moverMinimo(admin, minima);
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(envio))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.idPedido").value(id));
        assertEquals("San Martin 100, 2A",
                sql.queryForObject("select direccion_envio from pedidos where id_pedido=?", String.class, id));
    }

    @Test
    void admiteRecuperarConfiguracionSinMediosOnlineYProtegeNombreDeGastoHistorico() throws Exception {
        String admin = tokenOperador("admin");
        String ruta = "/api/medios-pago";
        sql.update("update medios_pago set activo=false where lower(btrim(nombre)) in ('efectivo','transferencia','transferencia bancaria')");
        var comprador = registrarYEntrar();
        mvc.perform(get("/api/cliente/medios-pago").header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        String nombre = "Histórico QA " + UUID.randomUUID();
        var medio = medios.saveAndFlush(new MedioPago(null, nombre, true));
        int categoria = sql.queryForObject("""
                insert into categorias_gasto(nombre,activa) values (?,false) returning id_categoria_gasto
                """, Integer.class, nombre);
        int usuario = usuarios.findByEmailIgnoreCase("admin@gestion.local").orElseThrow().getIdUsuario();
        sql.update("""
                insert into gastos(id_categoria_gasto,id_usuario,id_medio_pago,descripcion,monto,fecha,clave_operacion)
                values (?,?,?,'Gasto ficticio previo',15.25,current_date,?)
                """, categoria, usuario, medio.getIdMedioPago(), UUID.randomUUID().toString());
        mvc.perform(put(ruta + "/" + medio.getIdMedioPago()).header("Authorization", admin)
                        .contentType("application/json").content("{\"nombre\":\"Cambio rechazado\"}"))
                .andExpect(status().isConflict());
        mvc.perform(patch(ruta + "/" + medio.getIdMedioPago() + "/desactivar").header("Authorization", admin))
                .andExpect(status().isOk());
        assertEquals(nombre, sql.queryForObject("""
                select m.nombre from gastos g join medios_pago m using (id_medio_pago)
                where g.id_categoria_gasto=? and g.monto=15.25
                """, String.class, categoria));
        int efectivo = medio("Efectivo");
        mvc.perform(patch(ruta + "/" + efectivo + "/activar").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cliente/medios-pago").header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].nombre").value("Efectivo"));
        mvc.perform(patch(ruta + "/" + efectivo + "/desactivar").header("Authorization", admin))
                .andExpect(status().isConflict());
        var bancaria = mvc.perform(post(ruta).header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"Transferencia bancaria\"}"))
                .andExpect(status().isCreated()).andReturn();
        int banco = json.readTree(bancaria.getResponse().getContentAsString()).path("idMedioPago").asInt();
        mvc.perform(patch(ruta + "/" + efectivo + "/desactivar").header("Authorization", admin))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cliente/medios-pago").header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].nombre").value("Transferencia bancaria"));
        mvc.perform(put(ruta + "/" + banco).header("Authorization", admin).contentType("application/json")
                        .content("{\"nombre\":\"Vale bancario QA\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void checkoutEvaluaOfertaYLocalidadDeLaDireccionConConfiguracionVigente() throws Exception {
        var comprador = registrarYEntrar();
        var producto = producto(EstadoProducto.ACTIVO, true, true);
        var efectivo = medio("Efectivo");
        sql.update("""
                update configuracion_comercio set permite_envio_villa_maria=true, permite_envio_villa_nueva=true
                """);
        var maria = direccion(comprador);
        String nuevaDatos = """
                {"calle":"Los Álamos","numero":"50","localidad":"VILLA_NUEVA"}
                """;
        var creada = mvc.perform(post("/api/cliente/direcciones-envio").header("Authorization", comprador.token())
                        .contentType("application/json").content(nuevaDatos))
                .andExpect(status().isCreated()).andReturn();
        var nueva = json.readTree(creada.getResponse().getContentAsString()).path("idDireccionEnvio").asInt();
        em.flush();
        em.clear();
        sql.update("""
                update configuracion_comercio set monto_minimo_envio=18000.01,
                    permite_envio_villa_maria=false, permite_envio_villa_nueva=true
                """);
        var envioNueva = cuerpo(producto.getIdProducto(), 1, efectivo, "ENVIO", nueva, UUID.randomUUID());
        rechazar(comprador, envioNueva, 409);
        em.clear();
        sql.update("update configuracion_comercio set monto_minimo_envio=0");
        rechazar(comprador, cuerpo(producto.getIdProducto(), 1, efectivo, "ENVIO", maria, UUID.randomUUID()), 409);
        assertEquals(0, sql.queryForObject("select count(*) from pedidos where id_cliente=?", Integer.class, comprador.cliente()));
        assertEquals(5, sql.queryForObject("select stock_actual from productos where id_producto=?", Integer.class, producto.getIdProducto()));
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json").content(envioNueva))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(18000));
        em.flush();
        em.clear();
        sql.update("""
                update configuracion_comercio set monto_minimo_envio=17999.99,
                    permite_envio_villa_maria=true, permite_envio_villa_nueva=false
                """);
        rechazar(comprador, cuerpo(producto.getIdProducto(), 1, efectivo, "ENVIO", nueva, UUID.randomUUID()), 409);
        mvc.perform(post("/api/cliente/pedidos").header("Authorization", comprador.token())
                        .contentType("application/json")
                        .content(cuerpo(producto.getIdProducto(), 1, efectivo, "ENVIO", maria, UUID.randomUUID())))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.total").value(18000));
    }

    private void moverMinimo(String admin, String minima) throws Exception {
        mvc.perform(put(minima).header("Authorization", admin).contentType("application/json")
                        .content("{\"montoMinimoEnvio\":99999}")).andExpect(status().isOk());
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
