package pe.devfest.scam.core.investigation.service.impl;

import java.time.Clock;
import java.util.List;

import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.InvestigationEvent;
import pe.devfest.scam.core.investigation.repository.InvestigationEventRepository;
import pe.devfest.scam.core.investigation.service.EventPublisher;
import pe.devfest.scam.core.investigation.service.EventStream;

/** Persiste cada evento y lo difunde a los clientes SSE suscritos. */
@ApplicationScoped
public class EventPublisherImpl implements EventPublisher, EventStream {

    private final InvestigationEventRepository repository;
    private final Clock clock;
    private final BroadcastProcessor<InvestigationEvent> processor = BroadcastProcessor.create();

    @Inject
    public EventPublisherImpl(InvestigationEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public InvestigationEvent publish(String caseId, String investigationId, EventType type, String correlationId, String agent,
            String message, Object payload) {
        InvestigationEvent saved = repository.save(new InvestigationEvent(null, caseId, investigationId, type, correlationId, agent,
                message, payload == null ? null : Json.write(payload), clock.instant()));
        synchronized (processor) {
            processor.onNext(saved);
        }
        return saved;
    }

    @Override
    public Multi<InvestigationEvent> stream(String caseId) {
        return processor.select().where(e -> e.caseId().equals(caseId));
    }

    @Override
    public List<InvestigationEvent> history(String caseId) {
        return repository.findByCase(caseId);
    }
}
