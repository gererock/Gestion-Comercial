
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
        rechazar(comprador, cuerpo(activo.getIdProducto(), 1, otroMedio.getIdMedioPago(), "RETIRO_LOCAL", null, UUID.randomUUID()), 409);
        mvc.perform(get("/api/cliente/medios-pago").header("Authorization", comprador.token()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get("/api/cliente/medios-pago/" + otroMedio.getIdMedioPago()).header("Authorization", comprador.token()))
                .andExpect(status().isNotFound());
        assertEquals(0, sql.queryForObject("select count(*) from pedidos where id_cliente=?", Integer.class, comprador.cliente()));
        assertEquals(5, productos.findById(activo.getIdProducto()).orElseThrow().getStockActual());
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

    private record Comprador(int cliente, String token) {}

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
        return new Comprador(cliente, "Bearer " + json.readTree(login).path("token").asText());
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

