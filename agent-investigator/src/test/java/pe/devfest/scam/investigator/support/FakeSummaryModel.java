package pe.devfest.scam.investigator.support;

import java.util.Optional;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import pe.devfest.scam.investigator.service.SummaryModelPort;

/** Sustituye a Gemma solo en las pruebas; permite comprobar que el texto del modelo pasa (o no) por el guardia. */
@Component
@Primary
public class FakeSummaryModel implements SummaryModelPort {

    public volatile Optional<String> answer = Optional.empty();
    public volatile String lastFacts;

    @Override
    public Optional<String> summarize(String factsText) {
        lastFacts = factsText;
        return answer;
    }
}
