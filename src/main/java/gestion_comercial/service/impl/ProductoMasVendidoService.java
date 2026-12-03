package gestion_comercial.service.impl;

import gestion_comercial.dto.response.ProductoMasVendidoResponse;
import gestion_comercial.entity.DetallePedido;
import gestion_comercial.entity.PeriodoProductoVendido;
import gestion_comercial.entity.Producto;
import gestion_comercial.repository.DetallePedidoRepository;
import gestion_comercial.service.interfaces.IProductoMasVendidoService;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;


@Service
@RequiredArgsConstructor
public class ProductoMasVendidoService
        implements IProductoMasVendidoService {


    private final DetallePedidoRepository
            detallePedidoRepository;


    @Override
    @Transactional(readOnly = true)
    public List<ProductoMasVendidoResponse> consultarProductosMasVendidos(

            PeriodoProductoVendido periodo,

            LocalDate desde,

            LocalDate hasta

    ) {

        var rango = PeriodoReporte.resolver(periodo, desde, hasta);

        List<DetallePedido> detalles =
                detallePedidoRepository
                        .buscarDetallesVentasValidasPorPeriodo(
                                rango.inicio(),
                                rango.finExclusivo(),
                                VentasPeriodoService.ESTADOS_EXCLUIDOS
                        );


        Map<Integer, ProductoAcumulado> productosAcumulados =
                new HashMap<>();


        for (
                DetallePedido detalle
                :
                detalles
        ) {

            Producto producto =
                    detalle.getProducto();


            Integer idProducto =
                    producto.getIdProducto();


            ProductoAcumulado acumulado =
                    productosAcumulados
                            .computeIfAbsent(
                                    idProducto,
                                    id ->
                                            new ProductoAcumulado(
                                                    producto
                                            )
                            );


            acumulado.agregar(
                    detalle
            );
        }


        return productosAcumulados
                .values()
                .stream()
                .map(
                        this::convertirAResponse
                )
                .sorted(
                        Comparator
                                .comparingLong(
                                        ProductoMasVendidoResponse::cantidadVendida
                                )
                                .reversed()
                                .thenComparing(
                                        ProductoMasVendidoResponse::idProducto
                                )
                )
                .toList();
    }


    private ProductoMasVendidoResponse convertirAResponse(

            ProductoAcumulado acumulado

    ) {

        Producto producto =
                acumulado.producto;


        String categoria =
                producto.getCategoria()
                        != null

                        ? producto
                                .getCategoria()
                                .getNombre()

                        : null;


        String marca =
                producto.getMarca()
                        != null

                        ? producto
                                .getMarca()
                                .getNombre()

                        : null;


        return new ProductoMasVendidoResponse(

                producto.getIdProducto(),

                producto.getNombre(),

                categoria,

                marca,

                acumulado.cantidadVendida,

                acumulado.totalVendido
        );
    }


    private static class ProductoAcumulado {


        private final Producto producto;


        private long cantidadVendida;


        private BigDecimal totalVendido;


        private ProductoAcumulado(
                Producto producto
        ) {

            this.producto =
                    producto;


            this.cantidadVendida =
                    0;


            this.totalVendido =
                    BigDecimal.ZERO;
        }


        private void agregar(
                DetallePedido detalle
        ) {

            if (
                    detalle.getCantidad()
                    != null
            ) {

                cantidadVendida +=
                        detalle.getCantidad();
            }


            if (
                    detalle.getSubtotal()
                    != null
            ) {

                totalVendido =
                        totalVendido.add(
                                detalle.getSubtotal()
                        );
            }
        }
    }
}