package pe.devfest.scam.core.investigation.service.impl;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import pe.devfest.scam.core.casefile.model.CaseFile;
import pe.devfest.scam.core.casefile.model.CaseStatus;
import pe.devfest.scam.core.casefile.service.CaseFileService;
import pe.devfest.scam.core.common.model.DomainException;
import pe.devfest.scam.core.evidence.model.Evidence;
import pe.devfest.scam.core.evidence.service.EvidenceService;
import pe.devfest.scam.core.investigation.model.SoloAnalysis;
import pe.devfest.scam.core.investigation.service.SoloAnalysisService;
import pe.devfest.scam.core.investigation.service.SoloModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

@Component
public class SoloAnalysisServiceImpl implements SoloAnalysisService {

    private final CaseFileService cases;
    private final EvidenceService evidence;
    private final SoloModel model;
    private final Clock clock;
    private final Map<String, SoloAnalysis> last = new ConcurrentHashMap<>();
    private final Set<String> running = ConcurrentHashMap.newKeySet();

    @Autowired
    public SoloAnalysisServiceImpl(CaseFileService cases, EvidenceService evidence, SoloModel model, Clock clock) {
        this.cases = cases;
        this.evidence = evidence;
        this.model = model;
        this.clock = clock;
    }

    @Override
    public boolean isRunning(String caseId) {
        return running.contains(caseId);
    }

    @Override
    public SoloAnalysis run(String caseId) {
        CaseFile file = cases.get(caseId);                                   // 404 si no existe
        if (file.status() == CaseStatus.INVESTIGATING) {
            // Dos consumidores de CPU a la vez falsearian los tiempos de ambos: la comparacion exige un modelo libre.
            throw DomainException.conflict("Hay una investigación en curso. Espera a que termine para comparar con una IA sola.");
        }
        List<Evidence> items = evidence.list(caseId);
        if (items.isEmpty()) {
            throw DomainException.invalid("Agrega una evidencia al caso antes de analizarla con una IA sola.");
        }
        if (!running.add(caseId)) {
            throw DomainException.conflict("Ya hay un análisis de una IA sola en curso para este caso.");
        }
        try {
            EvidenceService.AnalysisInput input;
            String evidenceName;
            if (items.size() > 1 && items.stream().map(evidence::prepareAnalysis).allMatch(i -> i.image() == null)) {
                // Varias evidencias de texto: Gemma sola las ve TODAS juntas (si no, la comparacion con el equipo no seria entre iguales).
                StringBuilder all = new StringBuilder();
                for (int i = 0; i < items.size(); i++) {
                    all.append("--- Evidencia ").append(i + 1).append(" (").append(items.get(i).originalName()).append(") ---\n")
                            .append(evidence.prepareAnalysis(items.get(i)).text()).append("\n\n");
                }
                input = new EvidenceService.AnalysisInput(all.toString(), null, null);
                evidenceName = items.stream().map(Evidence::originalName).collect(java.util.stream.Collectors.joining(", "));
            } else {
                Evidence target = items.get(items.size() - 1);
                input = evidence.prepareAnalysis(target);
                evidenceName = target.originalName();
            }
            Instant start = clock.instant();
            SoloModel.Answer answer = model.ask(input, evidenceName);
            Instant end = clock.instant();
            SoloAnalysis result = new SoloAnalysis(caseId, evidenceName, answer.model(), answer.risk(), answer.summary(),
                    answer.reasons(), answer.actions(), Duration.between(start, end).toMillis(), end);
            last.put(caseId, result);
            return result;
        } finally {
            running.remove(caseId);
        }
    }

    @Override
    public Optional<SoloAnalysis> last(String caseId) {
        cases.get(caseId);
        return Optional.ofNullable(last.get(caseId));
    }
}
