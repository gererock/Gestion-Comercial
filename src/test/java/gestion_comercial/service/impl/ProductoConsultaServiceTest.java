package gestion_comercial.service.impl;

import gestion_comercial.entity.Producto;
import gestion_comercial.mapper.ProductoConsultaMapper;
import gestion_comercial.repository.CategoriaRespository;
import gestion_comercial.repository.GrupoCatalogoRepository;
import gestion_comercial.repository.MarcaRespository;
import gestion_comercial.repository.ProductoRepository;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProductoConsultaServiceTest {
    @Test
    void listadoSinProductosDevuelveUnaListaVacia() {
        var repositorio = mock(ProductoRepository.class);
        var servicio = new ProductoService(repositorio, mock(CategoriaRespository.class),
                mock(MarcaRespository.class), mock(GrupoCatalogoRepository.class));
        when(repositorio.consultar(null, "", null, null, null, false)).thenReturn(List.of());

        assertEquals(List.of(), servicio.consultar(null, null, null, null, null, null));
    }

    @Test
    void informaLaOfertaActivaSinReemplazarElPrecioDeLista() {
        var producto = new Producto();
        producto.setStockActual(2);
        producto.setStockMinimo(2);
        producto.setPrecioVenta(new BigDecimal("200.00"));
        producto.setPorcentajeDescuentoOferta(new BigDecimal("10"));
        producto.setEnOferta(false);

        assertNull(ProductoConsultaMapper.toResponse(producto).porcentajeDescuentoOferta());
        producto.setEnOferta(true);
        var consulta = ProductoConsultaMapper.toResponse(producto);
        assertEquals(new BigDecimal("200.00"), consulta.precioVenta());
        assertEquals(new BigDecimal("10"), consulta.porcentajeDescuentoOferta());
    }
}
