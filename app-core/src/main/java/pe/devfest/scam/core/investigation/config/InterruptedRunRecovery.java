package pe.devfest.scam.core.investigation.config;

import java.time.Clock;
import java.util.List;
import java.util.Map;


import pe.devfest.scam.contracts.RiskLevel;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.investigation.model.EventType;
import pe.devfest.scam.core.investigation.model.InvestigationStatus;
import pe.devfest.scam.core.investigation.repository.InvestigationRepository;
import pe.devfest.scam.core.investigation.service.EventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;

/** Al arrancar, las investigaciones que quedaron "en ejecucion" por un reinicio se cierran como fallidas (sin inventar resultados). */
@Component
public class InterruptedRunRecovery implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(InterruptedRunRecovery.class);
    private static final String MESSAGE = "La investigacion se interrumpio porque la aplicacion se reinicio. Vuelve a investigar.";

    private final InvestigationRepository investigations;
    private final CaseFileService cases;
    private final EventPublisher events;
    private final Clock clock;

    @Autowired
    public InterruptedRunRecovery(InvestigationRepository investigations, CaseFileService cases, EventPublisher events, Clock clock) {
        this.investigations = investigations;
        this.cases = cases;
        this.events = events;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        investigations.findRunning().forEach(inv -> {
            LOG.warn("Cerrando investigacion interrumpida {}", inv.id());
            investigations.save(inv.finish(InvestigationStatus.FAILED, null, RiskLevel.UNKNOWN, null, List.of(), List.of(),
                    List.of(MESSAGE), clock.instant()));
            cases.changeStatus(inv.caseId(), CaseStatus.FAILED, MESSAGE);
            events.publish(inv.caseId(), inv.id(), EventType.ERROR, inv.id(), "coordinator", MESSAGE, null);
            events.publish(inv.caseId(), inv.id(), EventType.INVESTIGATION_COMPLETED, inv.id(), "coordinator",
                    "Investigacion finalizada con estado FAILED.", Map.of("status", "FAILED"));
        });
    }
}
