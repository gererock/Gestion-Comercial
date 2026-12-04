package gestion_comercial.exception;

public class MedioPagoConflictoException extends RuntimeException {
    public MedioPagoConflictoException(String mensaje) {
        super(mensaje);
    }
}
