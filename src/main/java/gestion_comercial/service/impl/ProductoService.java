package gestion_comercial.service.impl;

import gestion_comercial.dto.request.ProductoCreateRequest;
import gestion_comercial.dto.request.ProductoUpdateRequest;
import gestion_comercial.dto.response.ProductoResponse;


import gestion_comercial.dto.response.ProductoConsultaResponse;

import gestion_comercial.mapper.ProductoConsultaMapper;

import java.util.List;

import gestion_comercial.entity.Categoria;
import gestion_comercial.entity.EstadoProducto;
import gestion_comercial.entity.Marca;
import gestion_comercial.entity.Producto;

import gestion_comercial.exception.CategoriaNoEncontradaException;
import gestion_comercial.exception.MarcaNoEncontradaException;
import gestion_comercial.exception.ProductoNoEncontradoException;

import gestion_comercial.mapper.ProductoMapper;

import gestion_comercial.repository.CategoriaRespository;
import gestion_comercial.repository.MarcaRespository;
import gestion_comercial.repository.ProductoRepository;

import gestion_comercial.service.interfaces.IProductoService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;


@Service
public class ProductoService
        implements IProductoService {

    private final ProductoRepository
            productoRepository;

    private final CategoriaRespository
            categoriaRepository;

    private final MarcaRespository
            marcaRepository;


    public ProductoService(
            ProductoRepository productoRepository,
            CategoriaRespository categoriaRepository,
            MarcaRespository marcaRepository
    ) {

        this.productoRepository =
                productoRepository;

        this.categoriaRepository =
                categoriaRepository;

        this.marcaRepository =
                marcaRepository;
    }


    // =========================================
    // CREAR PRODUCTO - US27
    // =========================================

    @Override
    @Transactional
    public ProductoResponse crear(
            ProductoCreateRequest request
    ) {
        if (request.idGrupoCatalogo() != null) {
            throw new IllegalArgumentException("La asignación de grupos de catálogo ya no está disponible");
        }

        validarMayorista(
                request.cantidadMinimaMayorista(),
                request.porcentajeDescuentoMayorista()
        );

        validarOferta(
                request.enOferta(),
                request.porcentajeDescuentoOferta()
        );


        Producto producto =
                ProductoMapper.toEntity(
                        request
                );


        producto.setNombre(
                request.nombre().trim()
        );


        producto.setDescripcion(
                limpiarDescripcion(
                        request.descripcion()
                )
        );


        asignarCategoria(
                producto,
                request.idCategoria()
        );


        asignarMarca(
                producto,
                request.idMarca()
        );


        Producto productoGuardado =
                productoRepository.saveAndFlush(
                        producto
                );


        return ProductoMapper.toResponse(
                productoGuardado
        );
    }


    // =========================================
    // OBTENER PRODUCTO POR ID - US28
    // =========================================

    @Override
    @Transactional(readOnly = true)
    public ProductoResponse obtenerPorId(
            Integer id
    ) {

        Producto producto =
                buscarProducto(
                        id
                );


        return ProductoMapper.toResponse(
                producto
        );
    }



        // =========================================
        // CONSULTAR PRODUCTOS Y STOCK - US23
        // =========================================

        @Override
        @Transactional(readOnly = true)
        public List<ProductoConsultaResponse> consultar(
                Integer idProducto,
                String nombre,
                Integer idCategoria,
                Integer idMarca,
                EstadoProducto estado,
                Boolean bajoStock
        ) {

        validarIdFiltro(
                idProducto,
                "El ID del producto"
        );


        validarIdFiltro(
                idCategoria,
                "El ID de la categoría"
        );


        validarIdFiltro(
                idMarca,
                "El ID de la marca"
        );


        String nombreBusqueda =
                normalizarNombreBusqueda(
                        nombre
                );

        String nombreParaConsulta =
        nombreBusqueda == null
                ? ""
                : nombreBusqueda;


        return productoRepository
                .consultar(

                        idProducto,

                        nombreParaConsulta,

                        idCategoria,

                        idMarca,

                        estado,

                        Boolean.TRUE.equals(
                                bajoStock
                        )
                )
                .stream()
                .map(
                        ProductoConsultaMapper::toResponse
                )
                .toList();
        }


    // =========================================
    // MODIFICAR PRODUCTO - US28 / US63
    // =========================================

    @Override
    @Transactional
    public ProductoResponse modificar(
            Integer id,
            ProductoUpdateRequest request
    ) {
        if (request.idGrupoCatalogo() != null) {
            throw new IllegalArgumentException("La asignación de grupos de catálogo ya no está disponible");
        }

        Producto producto =
                buscarProductoParaModificar(
                        id
                );


        validarMayorista(
                request.cantidadMinimaMayorista(),
                request.porcentajeDescuentoMayorista()
        );


        validarOferta(
                request.enOferta(),
                request.porcentajeDescuentoOferta()
        );


        producto.setNombre(
                request.nombre().trim()
        );


        producto.setDescripcion(
                limpiarDescripcion(
                        request.descripcion()
                )
        );


        if (producto.getCategoria() == null
                || !producto.getCategoria().getId().equals(request.idCategoria())) {
            producto.setCategoria(obtenerCategoria(request.idCategoria()));
        }


        if (producto.getMarca() == null
                || !producto.getMarca().getId().equals(request.idMarca())) {
            producto.setMarca(obtenerMarca(request.idMarca()));
        }


        producto.setPrecioCosto(
                request.precioCosto()
        );


        producto.setPrecioVenta(
                request.precioVenta()
        );


        if (
                request.stockMinimo()
                        != null
        ) {

            producto.setStockMinimo(
                    request.stockMinimo()
            );
        }


        producto.setCantidadMinimaMayorista(
                request.cantidadMinimaMayorista()
        );


        producto.setPorcentajeDescuentoMayorista(
                request.porcentajeDescuentoMayorista()
        );


        producto.setEnOferta(
                request.enOferta()
        );


        if (
                Boolean.TRUE.equals(
                        request.enOferta()
                )
        ) {

            producto.setPorcentajeDescuentoOferta(
                    request.porcentajeDescuentoOferta()
            );

        } else {

            producto.setPorcentajeDescuentoOferta(
                    null
            );
        }


        cambiarEstado(producto, request.estado());


        producto.setPublicadoOnline(
                request.publicadoOnline()
        );


        Producto productoGuardado =
                productoRepository.saveAndFlush(
                        producto
                );


        return ProductoMapper.toResponse(
                productoGuardado
        );
    }


    // =========================================
    // PAUSAR PRODUCTO - US29
    // =========================================

    @Override
    @Transactional
    public ProductoResponse pausar(
            Integer id
    ) {

        Producto producto =
                buscarProductoParaModificar(
                        id
                );


        if (
                producto.getEstado()
                        ==
                EstadoProducto.PAUSADO
        ) {

            throw new IllegalArgumentException(
                    "El producto ya se encuentra pausado"
            );
        }


        cambiarEstado(producto, EstadoProducto.PAUSADO);


        Producto productoGuardado =
                productoRepository.saveAndFlush(
                        producto
                );


        return ProductoMapper.toResponse(
                productoGuardado
        );
    }


    // =========================================
    // DISCONTINUAR PRODUCTO - US29
    // =========================================

    @Override
    @Transactional
    public ProductoResponse discontinuar(
            Integer id
    ) {

        Producto producto =
                buscarProductoParaModificar(
                        id
                );


        if (
                producto.getEstado()
                        ==
                EstadoProducto.DISCONTINUADO
        ) {

            throw new IllegalArgumentException(
                    "El producto ya se encuentra discontinuado"
            );
        }


        cambiarEstado(producto, EstadoProducto.DISCONTINUADO);


        Producto productoGuardado =
                productoRepository.saveAndFlush(
                        producto
                );


        return ProductoMapper.toResponse(
                productoGuardado
        );
    }


    // =========================================
    // PRODUCTO
    // =========================================

    private Producto buscarProducto(
            Integer id
    ) {

        return productoRepository
                .findById(
                        id
                )
                .orElseThrow(
                        () ->
                                new ProductoNoEncontradoException(
                                        "No existe un producto con este ID"
                                )
                );
    }


    // =========================================
    // MAYORISTA
    // =========================================

    private void validarMayorista(
            Integer cantidadMinima,
            java.math.BigDecimal porcentaje
    ) {

        boolean tieneCantidad =
                cantidadMinima != null;

        boolean tienePorcentaje =
                porcentaje != null;


        if (
                tieneCantidad
                        !=
                tienePorcentaje
        ) {

            throw new IllegalArgumentException(
                    "Para configurar descuento mayorista debe indicar cantidad mínima y porcentaje de descuento"
            );
        }
    }


    // =========================================
    // OFERTA
    // =========================================

    private void validarOferta(
            Boolean enOferta,
            java.math.BigDecimal porcentaje
    ) {

        boolean ofertaActiva =
                Boolean.TRUE.equals(
                        enOferta
                );


        boolean tienePorcentaje =
                porcentaje != null;


        if (
                ofertaActiva
                        &&
                !tienePorcentaje
        ) {

            throw new IllegalArgumentException(
                    "Debe indicar el porcentaje de descuento de la oferta"
            );
        }


        if (
                !ofertaActiva
                        &&
                tienePorcentaje
        ) {

            throw new IllegalArgumentException(
                    "No puede indicar un porcentaje de oferta si el producto no está en oferta"
            );
        }
    }


    // =========================================
    // CATEGORÍA
    // =========================================

    private void asignarCategoria(
            Producto producto,
            Integer idCategoria
    ) {

        if (idCategoria == null) {
            return;
        }


        producto.setCategoria(
                obtenerCategoria(
                        idCategoria
                )
        );
    }


    private Categoria obtenerCategoria(
            Integer idCategoria
    ) {

        if (idCategoria == null) {
            return null;
        }


        Categoria categoria =
                categoriaRepository
                        .findById(
                                idCategoria
                        )
                        .orElseThrow(
                                () ->
                                        new CategoriaNoEncontradaException(
                                                "No se encontró la categoría seleccionada"
                                        )
                        );


        if (
                !Boolean.TRUE.equals(
                        categoria.getActiva()
                )
        ) {

            throw new IllegalArgumentException(
                    "La categoría seleccionada está inactiva"
            );
        }


        return categoria;
    }


    // =========================================
    // MARCA
    // =========================================

    private void asignarMarca(
            Producto producto,
            Integer idMarca
    ) {

        if (idMarca == null) {
            return;
        }


        producto.setMarca(
                obtenerMarca(
                        idMarca
                )
        );
    }


    private Marca obtenerMarca(
            Integer idMarca
    ) {

        if (idMarca == null) {
            return null;
        }


        Marca marca =
                marcaRepository
                        .findById(
                                idMarca
                        )
                        .orElseThrow(
                                () ->
                                        new MarcaNoEncontradaException(
                                                "No se encontró la marca seleccionada"
                                        )
                        );


        if (
                !Boolean.TRUE.equals(
                        marca.getActiva()
                )
        ) {

            throw new IllegalArgumentException(
                    "La marca seleccionada está inactiva"
            );
        }


        return marca;
    }


    private Producto buscarProductoParaModificar(Integer id) {
        return productoRepository.buscarParaModificar(id)
                .orElseThrow(() -> new ProductoNoEncontradoException("No existe un producto con este ID"));
    }

    private void cambiarEstado(Producto producto, EstadoProducto destino) {
        if (producto.getEstado() == EstadoProducto.DISCONTINUADO && destino == EstadoProducto.PAUSADO) {
            throw new IllegalArgumentException("Un producto discontinuado no puede pausarse");
        }
        producto.setEstado(destino);
    }
    // =========================================
    // DESCRIPCIÓN
    // =========================================

    private String limpiarDescripcion(
            String descripcion
    ) {

        if (
                descripcion == null
                        ||
                descripcion.trim().isEmpty()
        ) {

            return null;
        }


        return descripcion.trim();
    }






        // =========================================
        // VALIDACIONES CONSULTA - US23
        // =========================================

        private void validarIdFiltro(
                Integer id,
                String nombreCampo
        ) {

        if (
                id != null
                        &&
                id <= 0
        ) {

                throw new IllegalArgumentException(
                        nombreCampo
                                + " debe ser un número entero mayor a cero"
                );
        }
        }


        private String normalizarNombreBusqueda(
                String nombre
        ) {

        if (nombre == null) {

                return null;
        }


        if (nombre.isEmpty()) {

                return null;
        }


        if (
                nombre.trim().isEmpty()
        ) {

                throw new IllegalArgumentException(
                        "El nombre de búsqueda no puede contener solo espacios"
                );
        }


        String nombreLimpio =
                nombre.trim();


        if (
                !nombreLimpio.matches(
                        ".*\\p{L}.*"
                )
        ) {

                throw new IllegalArgumentException(
                        "El nombre de búsqueda debe contener al menos una letra"
                );
        }


        return nombreLimpio;
        }
}