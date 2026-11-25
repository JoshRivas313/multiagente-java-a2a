package pe.devfest.scam.core.extraction.model;

public class ExtractionException extends RuntimeException {
    public ExtractionException(String message, Throwable cause) {
        super(message, cause);
    }

    public ExtractionException(String message) {
        super(message);
    }
}
