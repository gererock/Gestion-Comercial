package gestion_comercial.service.impl;

import gestion_comercial.entity.EstadoUsuario;
import gestion_comercial.entity.Usuario;
import gestion_comercial.repository.RolRepository;
import gestion_comercial.repository.UsuarioRepository;
import gestion_comercial.security.JwtService;
import gestion_comercial.support.TestDatabaseGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@ContextConfiguration(initializers = TestDatabaseGuard.class)
@Transactional
class ReporteGeneralHttpTest {
    private static final String REPORTE = "/api/admin/reporte-general";
    private static final String HISTORIAL = "/api/admin/ventas";
    private static final LocalDate DIA = LocalDate.of(2081, 12, 31);

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate sql;
    @Autowired UsuarioRepository usuarios;
    @Autowired RolRepository roles;
    @Autowired JwtService jwt;
    private String admin;

    @BeforeEach
    void contexto() {
        admin = token("ADMINISTRADOR");
    }

    @Test
    void ventasPorModalidadYPagoCompartenElConjuntoDeOperacionesValidas() throws Exception {
        pedido(DIA.atStartOfDay(), "ONLINE", "ENTREGADO", "PAGADO", "81.25");
        pedido(DIA.atTime(20, 5), "LOCAL", "ENTREGADO", "PENDIENTE", "30.30");
        pedido(DIA.plusDays(1).atStartOfDay().minusNanos(1000), "ONLINE", "EN_PREPARACION", "PENDIENTE", "5.01");
        pedido(DIA.atTime(16, 0), "ONLINE", "CANCELADO", "PAGADO", "700.00");
        pedido(DIA.atTime(17, 0), "ONLINE", "PENDIENTE_APROBACION", "PAGADO", "900.00");
        pedido(DIA.plusDays(1).atStartOfDay(), "ONLINE", "CONFIRMADO", "PAGADO", "1000.00");
        reporte(DIA)
                .andExpect(jsonPath("$.ventas.cantidadVentasRealizadas").value(3))
                .andExpect(jsonPath("$.ventas.montoTotalVendido").value(116.56))
                .andExpect(jsonPath("$.ventas.cantidadVentasPagadas").value(1))
                .andExpect(jsonPath("$.ventas.montoVentasPagadas").value(81.25))
                .andExpect(jsonPath("$.ventas.montoVentasPendientes").value(35.31))
                .andExpect(jsonPath("$.ventas.cantidadVentasOnline").value(2))
                .andExpect(jsonPath("$.ventas.montoOnline").value(86.26))
                .andExpect(jsonPath("$.ventas.cantidadVentasLocales").value(1))
                .andExpect(jsonPath("$.ventas.montoLocal").value(30.30))
                .andExpect(jsonPath("$.ventas.operacionesEntregadas").value(2));
        reporte(DIA.plusDays(1))
                .andExpect(jsonPath("$.ventas.cantidadVentasRealizadas").value(1))
                .andExpect(jsonPath("$.ventas.cantidadVentasLocales").value(0))
                .andExpect(jsonPath("$.ventas.montoLocal").value(0))
                .andExpect(jsonPath("$.ventas.montoTotalVendido").value(1000));
        reporte(DIA.plusDays(2))
                .andExpect(jsonPath("$.ventas.cantidadVentasRealizadas").value(0))
                .andExpect(jsonPath("$.ventas.montoVentasPagadas").value(0))
                .andExpect(jsonPath("$.ventas.montoVentasPendientes").value(0));
    }

    @Test
    void situacionActualNoDependeDelRangoYSeActualizaConEstadosYPagos() throws Exception {
        long pendientes = contar("ONLINE", "PENDIENTE_APROBACION");
        long enCurso = sql.queryForObject("""
                select count(*) from pedidos where tipo_venta='ONLINE'
                and estado_pedido in ('CONFIRMADO','EN_PREPARACION','LISTO_PARA_RETIRAR','LISTO_PARA_ENVIAR','ENVIADO')
                """, Long.class);
        long bajos = contarStock("stock_actual>0 and stock_actual<stock_minimo");
        long agotados = contarStock("stock_actual=0");
        long limite = contarStock("stock_actual>0 and stock_actual=stock_minimo");
        int id = pedido(DIA.atTime(9, 0), "ONLINE", "PENDIENTE_APROBACION", "PENDIENTE", "12.50");
        producto(1, 2, "ACTIVO");
        producto(0, 0, "ACTIVO");
        producto(2, 2, "ACTIVO");
        producto(0, 4, "PAUSADO");

        reporte(DIA).andExpect(jsonPath("$.ventas.cantidadVentasRealizadas").value(0))
                .andExpect(jsonPath("$.situacion.pedidosPendientesAprobacion").value(pendientes + 1))
                .andExpect(jsonPath("$.situacion.productosBajoStock").value(bajos + 1))
                .andExpect(jsonPath("$.situacion.productosSinStock").value(agotados + 1))
                .andExpect(jsonPath("$.situacion.productosLimiteMinimo").value(limite + 1));
        sql.update("update pedidos set estado_pedido='CONFIRMADO' where id_pedido=?", id);
        reporte(DIA).andExpect(jsonPath("$.ventas.montoVentasPendientes").value(12.50))
                .andExpect(jsonPath("$.situacion.pedidosPendientesAprobacion").value(pendientes))
                .andExpect(jsonPath("$.situacion.pedidosOnlineEnCurso").value(enCurso + 1));

        // El pago se actualiza al día siguiente; el ingreso se atribuye a la fecha de creación.
        sql.update("update pedidos set estado_pago='PAGADO', fecha_actualizacion=? where id_pedido=?",
                DIA.plusDays(1).atTime(12, 0), id);
        reporte(DIA).andExpect(jsonPath("$.ventas.montoVentasPagadas").value(12.50));
        reporte(DIA.plusDays(1)).andExpect(jsonPath("$.ventas.montoVentasPagadas").value(0))
                .andExpect(jsonPath("$.situacion.pedidosOnlineEnCurso").value(enCurso + 1));
        sql.update("update pedidos set estado_pedido='CANCELADO' where id_pedido=?", id);
        reporte(DIA).andExpect(jsonPath("$.ventas.cantidadVentasRealizadas").value(0))
                .andExpect(jsonPath("$.situacion.pedidosOnlineEnCurso").value(enCurso));
        mvc.perform(get(HISTORIAL).param("fecha", DIA.toString()).param("estadoPedido", "CANCELADO")
                .header("Authorization", admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].idPedido").value(id));
    }

    @Test
    void historialCombinaEstadoFechaYTipoYConservaLaDireccionHistorica() throws Exception {
        int online = pedido(DIA.atTime(8, 0), "ONLINE", "ENTREGADO", "PAGADO", "10.15");
        pedido(DIA.atTime(9, 0), "LOCAL", "ENTREGADO", "PAGADO", "14.20");
        pedido(DIA.atTime(10, 0), "ONLINE", "PENDIENTE_APROBACION", "PENDIENTE", "40.00");
        sql.update("""
                update pedidos set direccion_envio='Calle histórica 123', localidad_envio='VILLA_MARIA',
                medio_entrega='ENVIO', descripcion_pago='Transferencia anotada' where id_pedido=?
                """, online);
        mvc.perform(get(HISTORIAL).param("fecha", DIA.toString()).param("tipoVenta", "ONLINE")
                        .param("estadoPedido", "ENTREGADO").param("montoMaximo", "10.15").header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].idPedido").value(online));
        mvc.perform(get(HISTORIAL).param("fecha", DIA.toString()).param("estadoPedido", "ENTREGADO")
                        .header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(get(HISTORIAL).param("estadoPedido", "NO_EXISTE").header("Authorization", admin))
                .andExpect(status().isBadRequest());
        mvc.perform(get(HISTORIAL + "/{id}", online).header("Authorization", admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.direccionEnvio").value("Calle histórica 123"))
                .andExpect(jsonPath("$.localidadEnvio").value("VILLA_MARIA"))
                .andExpect(jsonPath("$.descripcionPago").value("Transferencia anotada"));
    }

    @Test
    void seguridadDeReportesYAccesosRetirados() throws Exception {
        for (String ruta : new String[]{REPORTE, HISTORIAL, "/api/admin/productos-mas-vendidos"}) {
            mvc.perform(get(ruta)).andExpect(status().isUnauthorized());
            for (String rol : new String[]{"VENDEDOR", "CLIENTE"}) {
                mvc.perform(get(ruta).header("Authorization", token(rol))).andExpect(status().isForbidden());
            }
        }
        for (String ruta : new String[]{"/api/admin/ticket-promedio", "/api/admin/clientes-frecuentes"}) {
            mvc.perform(get(ruta).header("Authorization", admin)).andExpect(status().isForbidden());
        }
        for (String rol : new String[]{admin, token("VENDEDOR")}) {
            mvc.perform(get("/api/vendedor/pedidos/pendientes").header("Authorization", rol))
                    .andExpect(status().isOk());
        }
        mvc.perform(get(REPORTE).header("Authorization", admin).param("periodo", "RANGO"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(REPORTE).header("Authorization", admin).param("periodo", "SEMANA")
                .param("desde", DIA.toString())).andExpect(status().isBadRequest());
    }

    private ResultActions reporte(LocalDate dia) throws Exception {
        return mvc.perform(get(REPORTE).header("Authorization", admin).param("periodo", "RANGO")
                        .param("desde", dia.toString()).param("hasta", dia.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.fechaHasta").value(dia.toString()));
    }

    private int pedido(LocalDateTime fecha, String tipo, String estado, String pago, String importe) {
        Integer cliente = tipo.equals("ONLINE") ? sql.queryForObject("""
                insert into clientes(nombre) values ('QA reporte') returning id_cliente
                """, Integer.class) : null;
        return sql.queryForObject("""
                insert into pedidos(numero_pedido, id_cliente, id_medio_pago, tipo_venta, estado_pedido,
                    estado_pago, medio_entrega, fecha_creacion, fecha_actualizacion, subtotal, total)
                values (?, ?, (select min(id_medio_pago) from medios_pago), ?, ?, ?, 'RETIRO_LOCAL', ?, ?, ?::numeric, ?::numeric)
                returning id_pedido
                """, Integer.class, "QA-" + UUID.randomUUID().toString().substring(0, 20),
                cliente, tipo, estado, pago, fecha, fecha, importe, importe);
    }

    private void producto(int disponible, int minimo, String estado) {
        sql.update("insert into productos(nombre,precio_venta,stock_actual,stock_minimo,estado) values (?,1,?,?,?)",
                "QA situación", disponible, minimo, estado);
    }

    private long contar(String tipo, String estado) {
        return sql.queryForObject("select count(*) from pedidos where tipo_venta=? and estado_pedido=?",
                Long.class, tipo, estado);
    }

    private long contarStock(String condicion) {
        return sql.queryForObject("select count(*) from productos where estado='ACTIVO' and " + condicion, Long.class);
    }

    private String token(String rol) {
        var usuario = new Usuario();
        usuario.setNombre("Reporte QA");
        usuario.setEmail(UUID.randomUUID() + "@example.test");
        usuario.setPasswordHash("fixture");
        usuario.setEstado(EstadoUsuario.ACTIVO);
        usuario.setFechaAlta(LocalDateTime.now());
        usuario.setRol(roles.findByNombre(rol).orElseThrow());
        return "Bearer " + jwt.generateToken(usuarios.saveAndFlush(usuario));
    }
}
