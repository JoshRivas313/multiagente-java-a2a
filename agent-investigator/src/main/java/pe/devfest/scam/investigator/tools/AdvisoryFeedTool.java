package pe.devfest.scam.investigator.tools;

import java.util.Optional;

import pe.devfest.scam.investigator.model.AdvisoryEntry;
import pe.devfest.scam.investigator.service.AdvisoryFeedPort;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/** Segunda fuente autorizada: solo se consulta cuando el auditor la solicita (o en rondas posteriores). */
@Component
public class AdvisoryFeedTool {

    private final AdvisoryFeedPort feed;
    private final ToolRunner runner;

    @Autowired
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
