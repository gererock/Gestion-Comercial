package gestion_comercial.service.impl;

import gestion_comercial.dto.response.PedidoDetalleClienteResponse;
import gestion_comercial.dto.response.PedidoDetalleProductoResponse;
import gestion_comercial.dto.response.PedidoDetalleResponse;
import gestion_comercial.entity.Cliente;
import gestion_comercial.entity.DetallePedido;
import gestion_comercial.entity.EstadoReservaStock;
import gestion_comercial.entity.ReservaStock;
import gestion_comercial.entity.MedioEntrega;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.Producto;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.exception.PedidoNoEncontradoException;
import gestion_comercial.repository.DetallePedidoRepository;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.repository.ReservaStockRepository;
import gestion_comercial.service.interfaces.IPedidoDetalleService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PedidoDetalleService implements IPedidoDetalleService {

    private final PedidoRepository pedidoRepository;
    private final DetallePedidoRepository detallePedidoRepository;
    private final ReservaStockRepository reservaStockRepository;

    @Override
    @Transactional(readOnly = true)
    public PedidoDetalleResponse buscarDetalle(Integer idPedido) {
        validarId(idPedido);

        Pedido pedido = pedidoRepository
                .findByIdPedidoAndTipoVentaAndClienteIsNotNull(
                        idPedido,
                        TipoVenta.ONLINE
                )
                .orElseThrow(() -> new PedidoNoEncontradoException(
                        "El pedido online indicado no existe"
                ));

        validarEntrega(pedido);

        Map<Integer, ReservaStock> reservas = reservaStockRepository.findByDetallePedido_Pedido_IdPedido(idPedido)
                .stream()
                .collect(Collectors.toMap(reserva -> reserva.getDetallePedido().getIdDetallePedido(), Function.identity()));

        List<PedidoDetalleProductoResponse> productos =
                detallePedidoRepository
                        .findByPedido_IdPedidoOrderByIdDetallePedidoAsc(idPedido)
                        .stream()
                        .map(detalle -> convertirProducto(detalle, reservas.get(detalle.getIdDetallePedido())))
                        .toList();

        return convertirPedido(pedido, productos);
    }

    private void validarId(Integer idPedido) {
        if (idPedido == null || idPedido <= 0) {
            throw new PedidoNoEncontradoException(
                    "El pedido online indicado no existe"
            );
        }
    }

    private void validarEntrega(Pedido pedido) {
        if (pedido.getMedioEntrega() == MedioEntrega.ENVIO
                && (pedido.getLocalidadEnvio() == null
                || pedido.getDireccionEnvio() == null
                || pedido.getDireccionEnvio().isBlank())) {
            throw new PedidoNoEncontradoException(
                    "El pedido online posee datos de envío incompletos"
            );
        }
    }

    private PedidoDetalleResponse convertirPedido(
            Pedido pedido,
            List<PedidoDetalleProductoResponse> productos
    ) {
        Cliente cliente = pedido.getCliente();

        PedidoDetalleClienteResponse clienteResponse =
                new PedidoDetalleClienteResponse(
                        cliente.getIdCliente(),
                        cliente.getNombre(),
                        cliente.getApellido(),
                        cliente.getRazonSocial(),
                        cliente.getDni(),
                        cliente.getCuit(),
                        cliente.getTelefono(),
                        cliente.getCorreo()
                );

        return new PedidoDetalleResponse(
                pedido.getIdPedido(),
                pedido.getNumeroPedido(),
                pedido.getFechaCreacion(),
                pedido.getFechaActualizacion(),
                pedido.getEstadoPedido(),
                pedido.getEstadoPago(),
                pedido.getMedioPago().getIdMedioPago(),
                pedido.getMedioPago().getNombre(),
                pedido.getMedioEntrega(),
                pedido.getLocalidadEnvio(),
                pedido.getDireccionEnvio(),
                clienteResponse,
                productos,
                pedido.getSubtotal(),
                pedido.getDescuentoCliente(),
                pedido.getDescuentoMayorista(),
                pedido.getDescuentoOferta(),
                pedido.getTotal(),
                pedido.getObservacionesCliente(),
                pedido.getObservacionesInternas()
        );
    }

    private PedidoDetalleProductoResponse convertirProducto(
            DetallePedido detalle, ReservaStock reserva
    ) {
        Producto producto = detalle.getProducto();
        int stockDisponible = producto.getStockActual() == null
                ? 0
                : producto.getStockActual();
        int cantidad = detalle.getCantidad() == null
                ? 0
                : detalle.getCantidad();

        int cantidadReserva = reserva == null ? 0 : reserva.getCantidad();
        EstadoReservaStock estadoReserva = reserva == null ? null : reserva.getEstado();
        int unidadesReservadas = estadoReserva == EstadoReservaStock.ACTIVA ? cantidadReserva : 0;

        return new PedidoDetalleProductoResponse(
                producto.getIdProducto(),
                producto.getNombre(),
                detalle.getCantidad(),
                detalle.getPrecioUnitario(),
                detalle.getDescuentoAplicado(),
                detalle.getSubtotal(),
                stockDisponible,
                cantidadReserva,
                estadoReserva,
                (long) stockDisponible + unidadesReservadas >= cantidad
        );
    }
}
