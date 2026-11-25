package pe.devfest.scam.core.investigation.service;

import java.util.List;
import java.util.function.Consumer;

import pe.devfest.scam.core.investigation.model.InvestigationEvent;

public interface EventStream {

    /** Suscripcion a los eventos en vivo de un caso; {@link #close()} la cancela. */
    interface Subscription extends AutoCloseable {
        @Override
        void close();
    }

    /**
     * Eventos en vivo del caso (flujo caliente: no repite historial). Cada evento publicado despues de suscribirse llega al
     * {@code listener}, en el orden de publicacion y de uno en uno.
     */
    Subscription subscribe(String caseId, Consumer<InvestigationEvent> listener);

    List<InvestigationEvent> history(String caseId);
}
