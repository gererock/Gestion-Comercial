package gestion_comercial.service.impl;

import gestion_comercial.dto.request.EstadoPagoPedidoRequest;
import gestion_comercial.dto.response.EstadoPagoPedidoResponse;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.EstadoPedido;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.exception.EstadoPagoPedidoInvalidoException;
import gestion_comercial.exception.PedidoNoEncontradoException;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.service.interfaces.IPedidoPagoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PedidoPagoService implements IPedidoPagoService {
    private final PedidoRepository pedidoRepository;

    @Override
    @Transactional(readOnly = true)
    public EstadoPagoPedidoResponse consultar(Integer idPedido) {
        return convertirResponse(validarPedido(pedidoRepository.findById(validarId(idPedido)).orElseThrow(
                () -> new PedidoNoEncontradoException("El pedido indicado no existe"))));
    }

    @Override
    @Transactional
    public EstadoPagoPedidoResponse actualizar(Integer idPedido, EstadoPagoPedidoRequest request) {
        Pedido pedido = validarPedido(pedidoRepository.buscarPorIdParaDecision(validarId(idPedido)).orElseThrow(
                () -> new PedidoNoEncontradoException("El pedido indicado no existe")));
        EstadoPago nuevoEstado = request.estadoPago();

        if (nuevoEstado == null) {
            throw new EstadoPagoPedidoInvalidoException("El estado de pago es obligatorio");
        }
        if (pedido.getEstadoPedido() == EstadoPedido.CANCELADO && nuevoEstado == EstadoPago.PAGADO) {
            throw new EstadoPagoPedidoInvalidoException("No se puede marcar como pagado un pedido cancelado");
        }

        String descripcion = nuevoEstado == EstadoPago.PENDIENTE
                ? normalizarDescripcion(request.descripcionPago()) : null;
        if (pedido.getEstadoPago() != nuevoEstado || !Objects.equals(pedido.getDescripcionPago(), descripcion)) {
            pedido.setEstadoPago(nuevoEstado);
            pedido.setDescripcionPago(descripcion);
            pedido.setFechaActualizacion(LocalDateTime.now());
        }
        return convertirResponse(pedido);
    }

    private Integer validarId(Integer idPedido) {
        if (idPedido == null || idPedido <= 0) {
            throw new PedidoNoEncontradoException("El pedido indicado no existe");
        }
        return idPedido;
    }

    private Pedido validarPedido(Pedido pedido) {
        if (pedido.getTipoVenta() != TipoVenta.ONLINE) {
            throw new EstadoPagoPedidoInvalidoException("Esta funcionalidad solo permite gestionar pagos de pedidos online");
        }
        if (pedido.getMedioPago() == null) {
            throw new EstadoPagoPedidoInvalidoException("El pedido no tiene un medio de pago asociado");
        }
        return pedido;
    }

    private String normalizarDescripcion(String descripcion) {
        if (descripcion == null || descripcion.isBlank()) {
            return null;
        }

        String texto = descripcion.strip().replaceAll("\\s+", " ");
        if (texto.length() > 500) {
            throw new EstadoPagoPedidoInvalidoException("La descripción no puede superar los 500 caracteres");
        }
        if (!texto.matches(".*[\\p{L}\\p{N}].*")) {
            throw new EstadoPagoPedidoInvalidoException("La descripción del pago no es válida");
        }
        return texto;
    }

    private EstadoPagoPedidoResponse convertirResponse(Pedido pedido) {
        return new EstadoPagoPedidoResponse(
                pedido.getIdPedido(),
                pedido.getNumeroPedido(),
                pedido.getEstadoPedido(),
                pedido.getEstadoPago(),
                pedido.getDescripcionPago(),
                pedido.getMedioPago().getIdMedioPago(),
                pedido.getMedioPago().getNombre(),
                pedido.getFechaActualizacion());
    }
}
