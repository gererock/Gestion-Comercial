package gestion_comercial.service.impl;

import gestion_comercial.dto.response.CatalogoFiltroOpcionResponse;
import gestion_comercial.dto.response.CatalogoFiltrosResponse;
import gestion_comercial.dto.response.CatalogoImagenResponse;
import gestion_comercial.dto.response.CatalogoItemResponse;
import gestion_comercial.dto.response.CatalogoProductoDetalleResponse;

import gestion_comercial.entity.Categoria;
import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.ImagenProducto;
import gestion_comercial.entity.Producto;

import gestion_comercial.exception.ProductoNoEncontradoException;

import gestion_comercial.repository.CategoriaRespository;
import gestion_comercial.repository.ImagenProductoRepository;
import gestion_comercial.repository.ProductoRepository;

import gestion_comercial.service.interfaces.ICatalogoPublicoService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class CatalogoPublicoService
                implements ICatalogoPublicoService {

        private final ProductoRepository productoRepository;

        private final ImagenProductoRepository imagenProductoRepository;

        private final CategoriaRespository categoriaRespository;

        public CatalogoPublicoService(
                        ProductoRepository productoRepository,
                        ImagenProductoRepository imagenProductoRepository,
                        CategoriaRespository categoriaRespository) {

                this.productoRepository = productoRepository;

                this.imagenProductoRepository = imagenProductoRepository;

                this.categoriaRespository = categoriaRespository;
        }

        // =========================================
        // CATÁLOGO PÚBLICO CON FILTROS - US03
        // =========================================

        @Override
        @Transactional(readOnly = true)
        public List<CatalogoItemResponse> listar(
                        String nombre,
                        Integer idCategoria) {

                String nombreNormalizado = normalizarNombreBusqueda(nombre);
                List<Producto> productos = productoRepository.buscarPublicablesParaCatalogoFiltrado(
                                EstadoProducto.ACTIVO, nombreNormalizado, idCategoria);
                Map<Integer, String> imagenesPrincipales = obtenerImagenesPrincipales(productos);

                return productos.stream()
                                .map(producto -> crearItemProducto(producto, imagenesPrincipales))
                                .sorted(Comparator.comparing(CatalogoItemResponse::nombre, String.CASE_INSENSITIVE_ORDER))
                                .toList();
        }

        // =========================================
        // FILTROS DISPONIBLES - US03
        // =========================================

        @Override
        @Transactional(readOnly = true)
        public CatalogoFiltrosResponse obtenerFiltros() {

                List<CatalogoFiltroOpcionResponse> categorias = categoriaRespository
                                .findByActiva(
                                                true)
                                .stream()
                                .sorted(
                                                Comparator.comparing(
                                                                Categoria::getNombre,
                                                                String.CASE_INSENSITIVE_ORDER))
                                .map(
                                                categoria -> new CatalogoFiltroOpcionResponse(

                                                                categoria.getId(),

                                                                categoria.getNombre()))
                                .toList();

                return new CatalogoFiltrosResponse(categorias);
        }

        // =========================================
        // DETALLE PÚBLICO DEL PRODUCTO - US04
        // =========================================

        @Override
        @Transactional(readOnly = true)
        public CatalogoProductoDetalleResponse obtenerDetalle(
                        Integer idProducto) {

                if (idProducto == null
                                ||
                                idProducto <= 0) {

                        throw new ProductoNoEncontradoException(
                                        "El producto no existe o no está disponible");
                }

                Producto producto = productoRepository
                                .buscarDetallePublico(

                                                idProducto,

                                                EstadoProducto.ACTIVO)
                                .orElseThrow(
                                                () -> new ProductoNoEncontradoException(
                                                                "El producto no existe o no está disponible"));

                List<CatalogoImagenResponse> imagenes = imagenProductoRepository
                                .findByProducto_IdProductoOrderByOrdenAscIdImagenAsc(
                                                idProducto)
                                .stream()
                                .sorted(
                                                Comparator
                                                                .comparing(
                                                                                ImagenProducto::getPrincipal,
                                                                                Comparator.nullsLast(
                                                                                                Comparator.reverseOrder()))
                                                                .thenComparing(
                                                                                ImagenProducto::getOrden,
                                                                                Comparator.nullsLast(
                                                                                                Comparator.naturalOrder()))
                                                                .thenComparing(
                                                                                ImagenProducto::getIdImagen))
                                .map(
                                                imagen -> new CatalogoImagenResponse(

                                                                imagen.getUrlImagen(),

                                                                imagen.getPrincipal(),

                                                                imagen.getOrden()))
                                .toList();

                boolean disponible = producto.getStockActual() != null
                                &&
                                producto.getStockActual() > 0;

                BigDecimal precioOferta = PrecioPedidoCalculator.precioOfertaOnline(producto);
                boolean enOferta = precioOferta != null;

                return new CatalogoProductoDetalleResponse(

                                producto.getIdProducto(),

                                producto.getNombre(),

                                producto.getDescripcion(),

                                producto.getPrecioVenta(),

                                disponible,

                                producto.getStockActual(),

                                enOferta,

                                enOferta
                                                ? producto.getPorcentajeDescuentoOferta()
                                                : null,

                                precioOferta,

                                producto.getCategoria() != null
                                                ? producto.getCategoria().getId()
                                                : null,

                                producto.getCategoria() != null
                                                ? producto.getCategoria().getNombre()
                                                : null,

                                producto.getMarca() != null
                                                ? producto.getMarca().getId()
                                                : null,

                                producto.getMarca() != null
                                                ? producto.getMarca().getNombre()
                                                : null,

                                imagenes);
        }

        // =========================================
        // VALIDAR BÚSQUEDA - US03
        // =========================================

        private String normalizarNombreBusqueda(
                        String nombre) {

                String nombreNormalizado = nombre == null ? "" : nombre.trim();

                if (nombreNormalizado.isEmpty()) {

                        return nombreNormalizado;
                }

                if (nombreNormalizado.length() > 120) {

                        throw new IllegalArgumentException(
                                        "La búsqueda no puede superar los 120 caracteres");
                }

                if (!nombreNormalizado.matches(
                                ".*[\\p{L}\\p{N}].*")) {

                        throw new IllegalArgumentException(
                                        "La búsqueda debe contener al menos una letra o un número");
                }

                return nombreNormalizado;
        }

        // =========================================
        // PRODUCTO INDIVIDUAL
        // =========================================

        private CatalogoItemResponse crearItemProducto(
                        Producto producto,
                        Map<Integer, String> imagenesPrincipales) {

                String imagenUrl = imagenesPrincipales.get(
                                producto.getIdProducto());

                boolean disponible = producto.getStockActual() != null
                                &&
                                producto.getStockActual() > 0;

                BigDecimal precioOferta = PrecioPedidoCalculator.precioOfertaOnline(producto);
                BigDecimal precio = precioOferta == null ? producto.getPrecioVenta() : precioOferta;

                return new CatalogoItemResponse(
                                producto.getIdProducto(), producto.getNombre(), imagenUrl,
                                precio, disponible, producto.getStockActual(),
                                precioOferta == null ? null : producto.getPrecioVenta(),
                                precioOferta == null ? null : producto.getPorcentajeDescuentoOferta());
        }

        // =========================================
        // IMÁGENES PRINCIPALES
        // =========================================

        private Map<Integer, String> obtenerImagenesPrincipales(
                        List<Producto> productos) {

                List<Integer> idsProductos = productos
                                .stream()
                                .map(
                                                Producto::getIdProducto)
                                .toList();

                if (idsProductos.isEmpty()) {

                        return Map.of();
                }

                List<ImagenProducto> imagenes = imagenProductoRepository
                                .buscarPrincipalesPorProductos(
                                                idsProductos);

                Map<Integer, String> resultado = new LinkedHashMap<>();

                for (ImagenProducto imagen : imagenes) {

                        resultado.put(
                                        imagen
                                                        .getProducto()
                                                        .getIdProducto(),

                                        imagen.getUrlImagen());
                }

                return resultado;
        }
}
