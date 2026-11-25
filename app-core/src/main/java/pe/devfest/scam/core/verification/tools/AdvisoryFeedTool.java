package pe.devfest.scam.core.verification.tools;

import java.util.Optional;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.core.verification.model.AdvisoryEntry;
import pe.devfest.scam.core.verification.service.AdvisoryFeedPort;

/** Segunda fuente autorizada: solo se consulta cuando el auditor la solicita (o en rondas posteriores). */
@ApplicationScoped
public class AdvisoryFeedTool {

    private final AdvisoryFeedPort feed;
    private final ToolRunner runner;

    @Inject
    public AdvisoryFeedTool(AdvisoryFeedPort feed, ToolRunner runner) {
        this.feed = feed;
        this.runner = runner;
    }

    public ToolResult<Optional<AdvisoryEntry>> lookup(String registrableDomain) {
        return runner.run("AdvisoryFeedTool.lookup", registrableDomain, () -> feed.findDomain(registrableDomain),
                o -> o.map(a -> "Alerta " + a.id() + " encontrada").orElse("Sin alertas para el dominio"));
    }

    public String sourceName() {
        return feed.sourceName();
    }
}
