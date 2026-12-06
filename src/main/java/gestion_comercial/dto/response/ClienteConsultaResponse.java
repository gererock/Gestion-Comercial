package gestion_comercial.dto.response;

import java.time.LocalDateTime;


public record ClienteConsultaResponse(

        Integer idCliente,

        String nombre,

        String apellido,

        String dni,

        String telefono,

        String correo,

        Boolean estado,

        String razonSocial,

        LocalDateTime fechaAlta,

        Integer idUsuario,

        String nombreUsuario,

        String apellidoUsuario,

        String emailUsuario

) {
}
