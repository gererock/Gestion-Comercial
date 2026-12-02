package gestion_comercial.service.impl;

import gestion_comercial.dto.response.PedidoPendienteResponse;
import gestion_comercial.entity.Cliente;
import gestion_comercial.entity.EstadoPago;
import gestion_comercial.entity.EstadoPedido;
import gestion_comercial.entity.MedioEntrega;
import gestion_comercial.entity.Pedido;
import gestion_comercial.entity.TipoVenta;
import gestion_comercial.exception.PedidoNoEncontradoException;
import gestion_comercial.repository.PedidoRepository;
import gestion_comercial.service.interfaces.IPedidoPendienteService;

import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import lombok.RequiredArgsConstructor;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class PedidoPendienteService implements IPedidoPendienteService {

    private static final List<EstadoPedido> ESTADOS_PENDIENTES = List.of(
            EstadoPedido.PENDIENTE_APROBACION,
            EstadoPedido.CONFIRMADO,
            EstadoPedido.EN_PREPARACION,
            EstadoPedido.LISTO_PARA_RETIRAR,
            EstadoPedido.LISTO_PARA_ENVIAR,
            EstadoPedido.ENVIADO
    );

    private final PedidoRepository pedidoRepository;

    @Override
    @Transactional(readOnly = true)
    public List<PedidoPendienteResponse> listarPendientes(
            String busqueda,
            EstadoPedido estadoPedido,
            MedioEntrega medioEntrega,
            EstadoPago estadoPago
    ) {

        Specification<Pedido> filtros = construirFiltros(
                busqueda,
                estadoPedido,
                medioEntrega,
                estadoPago
        );

        return pedidoRepository.findAll(
                        filtros,
                        Sort.by(
                                Sort.Order.desc("fechaCreacion"),
                                Sort.Order.desc("idPedido")
                        )
                )
                .stream()
                .map(this::convertirResponse)
                .toList();
    }

    private Specification<Pedido> construirFiltros(
            String busqueda,
            EstadoPedido estadoPedido,
            MedioEntrega medioEntrega,
            EstadoPago estadoPago
    ) {

        return (root, query, cb) -> {

            List<Predicate> filtros = new ArrayList<>();

            // Solamente pedidos realizados online.
            filtros.add(
                    cb.equal(
                            root.get("tipoVenta"),
                            TipoVenta.ONLINE
                    )
            );

            // Solamente pedidos asociados a un cliente.
            filtros.add(
                    root.get("cliente").isNotNull()
            );

            // Excluye ENTREGADO y CANCELADO.
            filtros.add(
                    root.get("estadoPedido").in(ESTADOS_PENDIENTES)
            );

            // Filtro por estado del pedido.
            if (estadoPedido != null) {

                filtros.add(
                        cb.equal(
                                root.get("estadoPedido"),
                                estadoPedido
                        )
                );
            }

            // Filtro por modalidad de entrega.
            if (medioEntrega != null) {

                filtros.add(
                        cb.equal(
                                root.get("medioEntrega"),
                                medioEntrega
                        )
                );
            }

            // Filtro por estado de pago.
            if (estadoPago != null) {

                filtros.add(
                        cb.equal(
                                root.get("estadoPago"),
                                estadoPago
                        )
                );
            }

            // Búsqueda por número de pedido o datos del cliente.
            if (busqueda != null && !busqueda.isBlank()) {

                String patron = "%"
                        + busqueda.strip().toLowerCase(Locale.ROOT)
                        + "%";

                Join<Pedido, Cliente> cliente =
                        root.join("cliente", JoinType.INNER);

                Expression<String> numeroPedido =
                        cb.lower(root.<String>get("numeroPedido"));

                Expression<String> razonSocial =
                        cb.lower(
                                cb.coalesce(
                                        cliente.<String>get("razonSocial"),
                                        ""
                                )
                        );

                Expression<String> nombre =
                        cb.lower(
                                cb.coalesce(
                                        cliente.<String>get("nombre"),
                                        ""
                                )
                        );

                Expression<String> apellido =
                        cb.lower(
                                cb.coalesce(
                                        cliente.<String>get("apellido"),
                                        ""
                                )
                        );

                Expression<String> nombreCompleto =
                        cb.lower(
                                cb.concat(
                                        cb.concat(
                                                cb.coalesce(
                                                        cliente.<String>get("nombre"),
                                                        ""
                                                ),
                                                " "
                                        ),
                                        cb.coalesce(
                                                cliente.<String>get("apellido"),
                                                ""
                                        )
                                )
                        );

                filtros.add(
                        cb.or(
                                cb.like(numeroPedido, patron),
                                cb.like(razonSocial, patron),
                                cb.like(nombre, patron),
                                cb.like(apellido, patron),
                                cb.like(nombreCompleto, patron)
                        )
                );
            }

            return cb.and(
                    filtros.toArray(new Predicate[0])
            );
        };
    }

    @Override
    @Transactional(readOnly = true)
    public PedidoPendienteResponse buscarPendiente(Integer idPedido) {

        if (idPedido == null || idPedido <= 0) {

            throw new PedidoNoEncontradoException(
                    "El pedido pendiente indicado no existe"
            );
        }

        Pedido pedido = pedidoRepository
                .findByIdPedidoAndTipoVentaAndClienteIsNotNull(
                        idPedido,
                        TipoVenta.ONLINE
                )
                .orElseThrow(
                        () -> new PedidoNoEncontradoException(
                                "El pedido pendiente indicado no existe"
                        )
                );

        if (!ESTADOS_PENDIENTES.contains(pedido.getEstadoPedido())) {

            throw new PedidoNoEncontradoException(
                    "El pedido pendiente indicado no existe"
            );
        }

        return convertirResponse(pedido);
    }

    private PedidoPendienteResponse convertirResponse(Pedido pedido) {

        Cliente cliente = pedido.getCliente();

        return new PedidoPendienteResponse(
                pedido.getIdPedido(),
                pedido.getNumeroPedido(),
                cliente.getIdCliente(),
                obtenerNombreCliente(cliente),
                pedido.getFechaCreacion(),
                pedido.getEstadoPedido(),
                pedido.getEstadoPago(),
                pedido.getMedioEntrega(),
                pedido.getLocalidadEnvio(),
                pedido.getDireccionEnvio(),
                pedido.getTotal()
        );
    }

    private String obtenerNombreCliente(Cliente cliente) {

        if (cliente.getRazonSocial() != null
                && !cliente.getRazonSocial().isBlank()) {

            return cliente.getRazonSocial().trim();
        }

        String nombre = cliente.getNombre() == null
                ? ""
                : cliente.getNombre().trim();

        String apellido = cliente.getApellido() == null
                ? ""
                : cliente.getApellido().trim();

        String nombreCompleto = (nombre + " " + apellido).trim();

        if (!nombreCompleto.isBlank()) {

            return nombreCompleto;
        }

        return "Cliente #" + cliente.getIdCliente();
    }
}