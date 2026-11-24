package pe.devfest.scam.auditor.support;

import java.util.Optional;

import jakarta.annotation.Priority;
import jakarta.enterprise.inject.Alternative;
import jakarta.inject.Singleton;
import pe.devfest.scam.auditor.service.AssessmentModelPort;

/** Sustituye a Gemma solo en las pruebas; permite comprobar el guardia de narrativa. */
@Alternative
@Priority(1)
@Singleton
public class FakeAssessmentModel implements AssessmentModelPort {

    public volatile Optional<String> answer = Optional.empty();
    public volatile String lastFacts;

    @Override
    public Optional<String> write(String factsText) {
        lastFacts = factsText;
        return answer;
    }
}
