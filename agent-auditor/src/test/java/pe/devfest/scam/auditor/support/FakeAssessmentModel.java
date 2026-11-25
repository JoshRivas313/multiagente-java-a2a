package pe.devfest.scam.auditor.support;

import java.util.Optional;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;
import pe.devfest.scam.auditor.service.AssessmentModelPort;

/** Sustituye a Gemma solo en las pruebas; permite comprobar el guardia de narrativa. */
@Component
@Primary
public class FakeAssessmentModel implements AssessmentModelPort {

    public volatile Optional<String> answer = Optional.empty();
    public volatile String lastFacts;

    @Override
    public Optional<String> write(String factsText) {
        lastFacts = factsText;
        return answer;
    }
}
