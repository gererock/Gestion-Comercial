package gestion_comercial.service.impl;

import gestion_comercial.dto.request.EstadoPagoPedidoRequest;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.exception.EstadoPagoPedidoInvalidoException;
import gestion_comercial.repository.PedidoRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PedidoPagoServiceTest {
    @Test
    void rechazaConsultaYActualizacionSinMedioDePago() {
        var repository = mock(PedidoRepository.class);
        var service = new PedidoPagoService(repository);
        var pedido = new Pedido();
        pedido.setTipoVenta(TipoVenta.ONLINE);
        pedido.setEstadoPago(EstadoPago.PENDIENTE);
        when(repository.findById(1)).thenReturn(Optional.of(pedido));
        when(repository.buscarPorIdParaDecision(1)).thenReturn(Optional.of(pedido));

        assertThrows(EstadoPagoPedidoInvalidoException.class, () -> service.consultar(1));
        assertThrows(EstadoPagoPedidoInvalidoException.class,
                () -> service.actualizar(1, new EstadoPagoPedidoRequest(EstadoPago.PAGADO, null)));
        assertEquals(EstadoPago.PENDIENTE, pedido.getEstadoPago());
        assertNull(pedido.getFechaActualizacion());
    }
}
