package pe.devfest.scam.core.common.model;

/** Error de negocio con un mensaje apto para mostrar al usuario. */
public class DomainException extends RuntimeException {

    private final int httpStatus;

    protected DomainException(String message, int httpStatus) {
        super(message);
        this.httpStatus = httpStatus;
    }

    public int httpStatus() {
        return httpStatus;
    }

    public static DomainException notFound(String message) {
        return new DomainException(message, 404);
    }

    public static DomainException invalid(String message) {
        return new DomainException(message, 400);
    }

    public static DomainException conflict(String message) {
        return new DomainException(message, 409);
    }

    public static DomainException tooLarge(String message) {
        return new DomainException(message, 413);
    }

    public static DomainException unsupported(String message) {
        return new DomainException(message, 415);
    }

    /** Un servicio del que depende la solicitud (p. ej. el modelo de lenguaje) no respondio o respondio algo inutilizable. */
    public static DomainException badGateway(String message) {
        return new DomainException(message, 502);
    }
}
