package pe.devfest.scam.core.common.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import pe.devfest.scam.core.common.dto.ErrorResponse;
import pe.devfest.scam.core.common.model.DomainException;

/** Traduce errores de negocio y fallos inesperados en respuestas JSON comprensibles (sin trazas). */
@RestControllerAdvice
public class ApiExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(DomainException.class)
    ResponseEntity<ErrorResponse> domain(DomainException e) {
        return json(HttpStatusCode.valueOf(e.httpStatus()), new ErrorResponse("request_error", e.getMessage()));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    ResponseEntity<ErrorResponse> tooLarge(MaxUploadSizeExceededException e) {
        return json(HttpStatus.CONTENT_TOO_LARGE, new ErrorResponse("request_error", "El archivo supera el tamano permitido."));
    }

    /** Parametro con un tipo incorrecto (p. ej. limit=abc) o cuerpo JSON mal escrito: es un error del cliente, no del servidor. */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, HttpMessageNotReadableException.class})
    ResponseEntity<ErrorResponse> malformed(Exception e) {
        return json(HttpStatus.BAD_REQUEST, new ErrorResponse("request_error", "Solicitud no valida."));
    }

    @ExceptionHandler(Exception.class)
    ResponseEntity<ErrorResponse> unexpected(Exception e) throws Exception {
        if (e instanceof org.springframework.web.ErrorResponse web) {
            // 404, 405, 415, cuerpo mal formado... los decide el propio framework; solo se unifica el formato del cuerpo.
            return json(web.getStatusCode(), new ErrorResponse("request_error", "Solicitud no valida."));
        }
        LOG.error("Error inesperado procesando la solicitud", e);
        return json(HttpStatus.INTERNAL_SERVER_ERROR, new ErrorResponse("internal_error", "Ocurrio un error inesperado. Intenta de nuevo."));
    }

    private static ResponseEntity<ErrorResponse> json(HttpStatusCode status, ErrorResponse body) {
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }
}
