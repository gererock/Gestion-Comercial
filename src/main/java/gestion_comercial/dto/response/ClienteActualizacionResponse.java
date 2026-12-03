package gestion_comercial.dto.response;

import java.time.LocalDateTime;

public record ClienteActualizacionResponse(
        Integer idCliente,
        String nombre,
        String apellido,
        String dni,
        String telefono,
        String correo,
        Boolean estado,
        String razonSocial,
        LocalDateTime fechaAlta,
        String mensaje
) {
}
