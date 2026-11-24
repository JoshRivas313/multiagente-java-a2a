package pe.devfest.scam.core.common.controller;

import org.jboss.logging.Logger;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import jakarta.ws.rs.ext.Provider;
import pe.devfest.scam.core.common.dto.ErrorResponse;
import pe.devfest.scam.core.common.model.DomainException;

/** Traduce errores de negocio y fallos inesperados en respuestas JSON comprensibles (sin trazas). */
public class ApiExceptionMappers {

    @Provider
    public static class DomainMapper implements ExceptionMapper<DomainException> {
        @Override
        public Response toResponse(DomainException e) {
            return Response.status(e.httpStatus()).type(MediaType.APPLICATION_JSON)
                    .entity(new ErrorResponse("request_error", e.getMessage())).build();
        }
    }

    @Provider
    public static class UnexpectedMapper implements ExceptionMapper<Throwable> {
        private static final Logger LOG = Logger.getLogger(UnexpectedMapper.class);

        @Override
        public Response toResponse(Throwable e) {
            if (e instanceof jakarta.ws.rs.WebApplicationException w) {
                return w.getResponse();
            }
            LOG.error("Error inesperado procesando la solicitud", e);
            return Response.serverError().type(MediaType.APPLICATION_JSON)
                    .entity(new ErrorResponse("internal_error", "Ocurrio un error inesperado. Intenta de nuevo.")).build();
        }
    }
}
