package pe.devfest.scam.auditor.service.impl;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import org.eclipse.microprofile.config.inject.ConfigProperty;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.auditor.model.AuditPolicy;
import pe.devfest.scam.auditor.model.AuditorPrompt;
import pe.devfest.scam.auditor.model.NarrativeGuard;
import pe.devfest.scam.auditor.service.AssessmentModelPort;
import pe.devfest.scam.auditor.service.AuditUseCase;
import pe.devfest.scam.auditor.service.ReActPlannerPort;
import pe.devfest.scam.auditor.service.StepListener;
import pe.devfest.scam.auditor.tools.AuditToolbox;
import pe.devfest.scam.auditor.contract.AgentIds;
import pe.devfest.scam.auditor.contract.AuditRequest;
import pe.devfest.scam.auditor.contract.AuditResponse;
import pe.devfest.scam.auditor.contract.FindingDto;
import pe.devfest.scam.auditor.contract.ReactStep;
import pe.devfest.scam.auditor.react.ReactLoop;

/**
 * Auditor con ciclo ReAct: Gemma decide que comprobacion ejecutar y que verificaciones adicionales solicitar; Java ejecuta las
 * reglas reales. Las comprobaciones obligatorias que el modelo omita las completa Java (paso GUARD). El veredicto, el riesgo y
 * las solicitudes finales salen siempre de {@link AuditPolicy}.
 */
@ApplicationScoped
public class AuditService implements AuditUseCase {

    private final AssessmentModelPort model;
    private final ReActPlannerPort planner;
    private final Clock clock;
    private final int maxSteps;

    @Inject
    public AuditService(AssessmentModelPort model, ReActPlannerPort planner, Clock clock,
            @ConfigProperty(name = "agent.react.max-steps", defaultValue = "6") int maxSteps) {
        this.model = model;
        this.planner = planner;
        this.clock = clock;
        this.maxSteps = maxSteps;
    }

    @Override
    public AuditResponse audit(AuditRequest request, StepListener listener) {
        if (request.findings() == null || request.findings().isEmpty()) {
            throw new IllegalArgumentException("No hay hallazgos que auditar");
        }
        AuditToolbox box = new AuditToolbox(request);
        List<ReactStep> steps = new java.util.ArrayList<>();
        java.util.function.Consumer<ReactStep> sink = step -> {
            steps.add(step);
            listener.onStep(step);
        };
        ReactLoop.run(AgentIds.AUDITOR, maxSteps,
                history -> planner.decide(AuditorPrompt.build(request.findings(), history, maxSteps - history.size())),
                box::execute, clock, sink);

        // Comprobaciones obligatorias que el modelo no pidio: las completa Java y quedan marcadas como GUARD.
        if (!box.contradictionsDone()) {
            sink.accept(ReactLoop.perform(AgentIds.AUDITOR, steps.size() + 1, "Completar la comprobacion obligatoria de contradicciones",
                    AuditorPrompt.CONTRADICTIONS, "", ReactStep.ORIGIN_GUARD, box::execute, clock));
        }
        if (!box.coverageDone()) {
            sink.accept(ReactLoop.perform(AgentIds.AUDITOR, steps.size() + 1, "Completar la comprobacion obligatoria de cobertura de fuentes",
                    AuditorPrompt.COVERAGE, "", ReactStep.ORIGIN_GUARD, box::execute, clock));
        }
        for (String alias : box.pendingRequestAliases()) {
            sink.accept(ReactLoop.perform(AgentIds.AUDITOR, steps.size() + 1, "Solicitar la verificacion adicional que exigen las reglas",
                    AuditorPrompt.REQUEST, alias, ReactStep.ORIGIN_GUARD, box::execute, clock));
        }

        AuditPolicy.Outcome o = AuditPolicy.evaluate(request);
        String facts = facts(request, o);
        Optional<String> narrative = model.write(facts);
        String assessment = narrative.filter(t -> NarrativeGuard.acceptable(t, facts)).map(String::trim)
                .orElseGet(() -> deterministic(o));
        return new AuditResponse(request.caseId(), request.round(), o.verdict(), o.overallRisk(), o.contradictions(),
                o.requests(), assessment, o.limitations(), AuditPolicy.IDENTITY);
    }

    private static String facts(AuditRequest request, AuditPolicy.Outcome o) {
        StringBuilder sb = new StringBuilder();
        sb.append("VEREDICTO: ").append(o.verdict()).append("\nRIESGO GLOBAL: ").append(o.overallRisk()).append('\n');
        for (FindingDto f : request.findings()) {
            sb.append("- ").append(f.claim()).append(" => ").append(f.status()).append(" / riesgo ").append(f.risk())
                    .append(" (sujeto ").append(f.subject()).append(")\n");
        }
        o.contradictions().forEach(c -> sb.append("CONTRADICCION: ").append(c.description()).append('\n'));
        o.requests().forEach(r -> sb.append("SOLICITUD DE VERIFICACION: ").append(r.reason()).append('\n'));
        return sb.toString();
    }

    private static String deterministic(AuditPolicy.Outcome o) {
        String base = switch (o.verdict()) {
            case ACCEPTED -> "Las conclusiones estan sustentadas por las fuentes consultadas.";
            case NEEDS_MORE_EVIDENCE -> "La auditoria rechaza la conclusion actual por evidencia insuficiente o contradictoria y solicita "
                    + o.requests().size() + " verificacion(es) adicional(es).";
            case INCONCLUSIVE -> "La evidencia disponible no permite una conclusion firme; el caso queda como no concluyente.";
        };
        return base + " Riesgo global estimado: " + o.overallRisk() + ".";
    }
}
