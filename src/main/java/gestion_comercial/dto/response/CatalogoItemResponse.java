package gestion_comercial.dto.response;

import java.math.BigDecimal;


public record CatalogoItemResponse(

        Integer idProducto,

        String nombre,

        String imagenUrl,

        BigDecimal precio,

        Boolean disponible,

        Integer stockDisponible,

        BigDecimal precioOriginal,

        BigDecimal porcentajeDescuentoOferta

) {
}
