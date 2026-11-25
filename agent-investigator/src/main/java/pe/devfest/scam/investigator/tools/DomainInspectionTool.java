package pe.devfest.scam.investigator.tools;

import pe.devfest.scam.investigator.model.DomainAnalyzer;
import pe.devfest.scam.investigator.model.HostAnalysis;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Inspeccion lexica de un enlace. No abre conexiones: nunca se navega a un enlace sospechoso. */
@Component
public class DomainInspectionTool {

    private final ToolRunner runner;

    @Autowired
    public DomainInspectionTool(ToolRunner runner) {
        this.runner = runner;
    }

    public ToolResult<HostAnalysis> inspect(String urlOrDomain) {
        return runner.run("DomainInspectionTool", urlOrDomain, () -> DomainAnalyzer.analyze(urlOrDomain),
                h -> h.indicators().isEmpty() ? "Sin indicadores lexicales" : h.indicators().size() + " indicador(es) lexical(es)");
    }
}
