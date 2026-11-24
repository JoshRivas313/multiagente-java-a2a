package pe.devfest.scam.core.config;

import io.quarkus.vertx.http.runtime.filters.Filters;
import io.vertx.core.MultiMap;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;

/**
 * Cabeceras de seguridad para TODA respuesta (REST y archivos estaticos). Cada endpoint puede fijar su propia
 * cabecera (p. ej. la vista previa de evidencias usa un CSP mas estricto): solo se aplica el valor por defecto si falta.
 */
@ApplicationScoped
public class SecurityHeaders {

    static final String CSP = "default-src 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; script-src 'self'; "
            + "connect-src 'self'; object-src 'none'; frame-ancestors 'none'; base-uri 'self'";

    void register(@Observes Filters filters) {
        filters.register(rc -> {
            rc.addHeadersEndHandler(v -> {
                MultiMap h = rc.response().headers();
                putIfAbsent(h, "Content-Security-Policy", CSP);
                putIfAbsent(h, "X-Content-Type-Options", "nosniff");
                putIfAbsent(h, "Referrer-Policy", "no-referrer");
                putIfAbsent(h, "X-Frame-Options", "DENY");
            });
            rc.next();
        }, 100);
    }

    private static void putIfAbsent(MultiMap headers, String name, String value) {
        if (!headers.contains(name)) {
            headers.set(name, value);
        }
    }
}
