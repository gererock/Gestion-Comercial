package gestion_comercial.service.impl;

import gestion_comercial.dto.request.EstadoPagoPedidoRequest;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.EstadoPedido;
import gestion_comercial.entity.MedioPago;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.exception.EstadoPagoPedidoInvalidoException;
import gestion_comercial.repository.PedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PedidoPagoServiceTest {
    private final PedidoRepository pedidos = mock(PedidoRepository.class);
    private final PedidoPagoService servicio = new PedidoPagoService(pedidos);

    @Test
    void rechazaConsultaYActualizacionSinMedioDePago() {
        Pedido pedido = pedidoEn(EstadoPedido.CONFIRMADO);
        pedido.setMedioPago(null);
        when(pedidos.findById(1)).thenReturn(Optional.of(pedido));

        assertThrows(EstadoPagoPedidoInvalidoException.class, () -> servicio.consultar(1));
        assertThrows(EstadoPagoPedidoInvalidoException.class,
                () -> servicio.actualizar(1, new EstadoPagoPedidoRequest(EstadoPago.PAGADO, null)));
        assertEquals(EstadoPago.PENDIENTE, pedido.getEstadoPago());
        assertNull(pedido.getFechaActualizacion());
    }

    @ParameterizedTest
    @EnumSource(EstadoPago.class)
    void canceladoConservaSuPagoHistorico(EstadoPago intento) {
        Pedido pedido = pedidoEn(EstadoPedido.CANCELADO);
        when(pedidos.findById(1)).thenReturn(Optional.of(pedido));

        assertThrows(EstadoPagoPedidoInvalidoException.class,
                () -> servicio.actualizar(1, new EstadoPagoPedidoRequest(intento, "Cambio")));

        assertEquals(EstadoPago.PENDIENTE, servicio.consultar(1).estadoPago());
        assertEquals("Pago original", pedido.getDescripcionPago());
        assertNull(pedido.getFechaActualizacion());
    }

    @Test
    void entregadoPendientePuedeCobrarse() {
        Pedido pedido = pedidoEn(EstadoPedido.ENTREGADO);

        assertEquals(EstadoPago.PAGADO,
                servicio.actualizar(1, new EstadoPagoPedidoRequest(EstadoPago.PAGADO, null)).estadoPago());
        assertEquals(EstadoPedido.ENTREGADO, pedido.getEstadoPedido());
        assertNull(pedido.getDescripcionPago());
    }

    private Pedido pedidoEn(EstadoPedido estado) {
        Pedido pedido = new Pedido();
        pedido.setTipoVenta(TipoVenta.ONLINE);
        pedido.setEstadoPedido(estado);
        pedido.setEstadoPago(EstadoPago.PENDIENTE);
        pedido.setDescripcionPago("Pago original");
        pedido.setMedioPago(new MedioPago());
        when(pedidos.buscarPorIdParaDecision(1)).thenReturn(Optional.of(pedido));
        return pedido;
    }
}
