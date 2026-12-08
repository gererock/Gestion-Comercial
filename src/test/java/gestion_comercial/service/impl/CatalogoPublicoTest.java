package gestion_comercial.service.impl;

import gestion_comercial.controller.CatalogoPublicoController;
import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.GrupoCatalogo;
import gestion_comercial.entity.Producto;
import gestion_comercial.exception.ProductoNoEncontradoException;
import gestion_comercial.repository.CategoriaRespository;
import gestion_comercial.repository.ImagenProductoRepository;
import gestion_comercial.repository.ProductoRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogoPublicoTest {

    private final ProductoRepository productos = mock(ProductoRepository.class);
    private final ImagenProductoRepository imagenes = mock(ImagenProductoRepository.class);
    private final CategoriaRespository categorias = mock(CategoriaRespository.class);
    private final CatalogoPublicoService servicio = new CatalogoPublicoService(productos, imagenes, categorias);
    private final CatalogoPublicoController controlador = new CatalogoPublicoController(servicio);

    @Test
    void devuelvePorSeparadoProductosDelMismoGrupoConSuPrecioYStock() throws Exception {
        var grupo = new GrupoCatalogo();
        grupo.setActivo(true);
        var grande = producto(2, "Vaso grande", "240.00", 0);
        var chico = producto(1, "Vaso chico", "180.00", 4);
        chico.setEnOferta(true);
        chico.setPorcentajeDescuentoOferta(new BigDecimal("12.50"));
        grande.setGrupoCatalogo(grupo);
        chico.setGrupoCatalogo(grupo);
        when(productos.buscarPublicablesParaCatalogoFiltrado(EstadoProducto.ACTIVO, "vaso", 3))
                .thenReturn(List.of(grande, chico));

        MockMvcBuilders.standaloneSetup(controlador).build()
                .perform(get("/api/public/catalogo").param("nombre", " vaso ").param("idCategoria", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].idProducto").value(1))
                .andExpect(jsonPath("$[0].precio").value(157.50))
                .andExpect(jsonPath("$[0].precioOriginal").value(180.0))
                .andExpect(jsonPath("$[0].porcentajeDescuentoOferta").value(12.5))
                .andExpect(jsonPath("$[0].stockDisponible").value(4))
                .andExpect(jsonPath("$[0].disponible").value(true))
                .andExpect(jsonPath("$[1].idProducto").value(2))
                .andExpect(jsonPath("$[1].precio").value(240.0))
                .andExpect(jsonPath("$[1].precioOriginal").doesNotExist())
                .andExpect(jsonPath("$[1].porcentajeDescuentoOferta").doesNotExist())
                .andExpect(jsonPath("$[1].stockDisponible").value(0))
                .andExpect(jsonPath("$[1].disponible").value(false))
                .andExpect(jsonPath("$[0].idGrupoCatalogo").doesNotExist());
    }

    @Test
    void admiteBusquedaCategoriaYListadoSinFiltros() {
        controlador.listar("Vaso", null);
        controlador.listar(null, 3);
        controlador.listar(null, null);
        verify(productos).buscarPublicablesParaCatalogoFiltrado(EstadoProducto.ACTIVO, "Vaso", null);
        verify(productos).buscarPublicablesParaCatalogoFiltrado(EstadoProducto.ACTIVO, "", 3);
        verify(productos).buscarPublicablesParaCatalogoFiltrado(EstadoProducto.ACTIVO, "", null);
    }

    @Test
    void detalleMantieneIdentificadorPrecioYStockParaElCarrito() throws Exception {
        var vaso = producto(1, "Vaso chico", "180.00", 4);
        vaso.setDescripcion("Capacidad de 200 ml");
        when(productos.buscarDetallePublico(1, EstadoProducto.ACTIVO)).thenReturn(Optional.of(vaso));

        MockMvcBuilders.standaloneSetup(controlador).build()
                .perform(get("/api/public/catalogo/productos/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.idProducto").value(1))
                .andExpect(jsonPath("$.descripcion").value("Capacidad de 200 ml"))
                .andExpect(jsonPath("$.precioVenta").value(180.0))
                .andExpect(jsonPath("$.stockDisponible").value(4))
                .andExpect(jsonPath("$.imagenes").isArray())
                .andExpect(jsonPath("$.idGrupoCatalogo").doesNotExist());

        assertThrows(ProductoNoEncontradoException.class, () -> servicio.obtenerDetalle(99));
    }

    private Producto producto(int id, String nombre, String precio, int stock) {
        var producto = new Producto();
        producto.setIdProducto(id);
        producto.setNombre(nombre);
        producto.setPrecioVenta(new BigDecimal(precio));
        producto.setStockActual(stock);
        return producto;
    }
}
