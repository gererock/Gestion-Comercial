package gestion_comercial.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.fasterxml.jackson.annotation.JsonAnySetter;


public record ClienteCreacionRequest(

       @NotBlank(
        message = "El nombre es obligatorio"
)
        @Size(
        max = 100,
        message = "El nombre no puede superar los 100 caracteres")
        @Pattern(
        regexp = "^$|^[\\p{L} ]+$",
        message = "El nombre solo puede contener letras y espacios")
        String nombre,


        @Size(
                max = 100,
                message = "El apellido no puede superar los 100 caracteres"
        )
        @Pattern(
                regexp = "^$|^(?=.*\\p{L})[\\p{L} ]+$",
                message = "El apellido solo puede contener letras y espacios"
        )
        String apellido,


        @Pattern(
                regexp = "^$|^[0-9]{7,8}$",
                message = "El DNI debe contener entre 7 y 8 números"
        )
        String dni,


        @Pattern(
                regexp = "^$|^[0-9]{8,15}$",
                message = "El teléfono debe contener entre 8 y 15 números"
        )
        String telefono,


        @Email(
                message = "El correo electrónico no tiene un formato válido"
        )
        @Pattern(
                regexp = "^$|^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$",
                message = "El correo electrónico no tiene un formato válido"
        )
        @Size(
                max = 120,
                message = "El correo no puede superar los 120 caracteres"
        )
        String correo,


        @Size(
                max = 150,
                message = "La razón social no puede superar los 150 caracteres"
        )
        @Pattern(
                regexp = "^$|^(?=.*[\\p{L}\\p{N}])[\\p{L}\\p{N} .,&'()/\\-]+$",
                message = "La razón social no tiene un formato válido"
        )
        String razonSocial,

        Boolean estado

) {
    @JsonAnySetter
    public void rechazarCampoDesconocido(String nombre, Object valor) {
        throw new IllegalArgumentException("El campo '" + nombre + "' no está permitido");
    }
}
