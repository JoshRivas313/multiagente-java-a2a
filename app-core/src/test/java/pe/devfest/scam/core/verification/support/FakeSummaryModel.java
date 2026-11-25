package pe.devfest.scam.core.verification.support;

import java.util.Optional;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;
import pe.devfest.scam.core.verification.service.SummaryModelPort;

/** Sustituye a Gemma solo en las pruebas; permite comprobar que el texto del modelo pasa (o no) por el guardia. */
@Alternative
@Priority(1)
@Singleton
public class FakeSummaryModel implements SummaryModelPort {

    public volatile Optional<String> answer = Optional.empty();
    public volatile String lastFacts;

    @Override
    public Optional<String> summarize(String factsText) {
        lastFacts = factsText;
        return answer;
    }
}
