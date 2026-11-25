package pe.devfest.scam.core.verification.tools;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.verification.model.DomainAnalyzer;
import pe.devfest.scam.core.verification.model.HostAnalysis;

/** Inspeccion lexica de un enlace. No abre conexiones: nunca se navega a un enlace sospechoso. */
@ApplicationScoped
public class DomainInspectionTool {

    private final ToolRunner runner;

    @Inject
    public DomainInspectionTool(ToolRunner runner) {
        this.runner = runner;
    }

    public ToolResult<HostAnalysis> inspect(String urlOrDomain) {
        return runner.run("DomainInspectionTool", urlOrDomain, () -> DomainAnalyzer.analyze(urlOrDomain),
                h -> h.indicators().isEmpty() ? "Sin indicadores lexicales" : h.indicators().size() + " indicador(es) lexical(es)");
    }
}
