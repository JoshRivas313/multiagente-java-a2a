package pe.devfest.scam.core.investigation.service.impl;

import java.time.Clock;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.service.EventPublisher;
import pe.devfest.scam.core.investigation.service.EventStream;

/** Persiste cada evento y lo difunde a los clientes SSE suscritos. */
@Component
public class EventPublisherImpl implements EventPublisher, EventStream {

    private static final Logger LOG = LoggerFactory.getLogger(EventPublisherImpl.class);

    private record Listener(String caseId, Consumer<InvestigationEvent> consumer) {
    }

    private final InvestigationEventRepository repository;
    private final Clock clock;
    private final List<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Object broadcastLock = new Object();

    @Autowired
    public EventPublisherImpl(InvestigationEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public InvestigationEvent publish(String caseId, String investigationId, EventType type, String correlationId, String agent,
            String message, Object payload) {
        InvestigationEvent saved = repository.save(new InvestigationEvent(null, caseId, investigationId, type, correlationId, agent,
                message, payload == null ? null : Json.write(payload), clock.instant()));
        // Una sola difusion a la vez: cada suscriptor recibe los eventos en el orden en que se publicaron.
        synchronized (broadcastLock) {
            for (Listener l : listeners) {
                if (l.caseId().equals(caseId)) {
                    try {
                        l.consumer().accept(saved);
                    } catch (RuntimeException e) {
                        LOG.debug("Un suscriptor SSE no pudo recibir el evento {} ({})", saved.id(), e.getMessage());
                    }
                }
            }
        }
        return saved;
    }

    @Override
    public Subscription subscribe(String caseId, Consumer<InvestigationEvent> listener) {
        Listener l = new Listener(caseId, listener);
        listeners.add(l);
        return () -> listeners.remove(l);
    }

    @Override
    public List<InvestigationEvent> history(String caseId) {
        return repository.findByCase(caseId);
    }
}
