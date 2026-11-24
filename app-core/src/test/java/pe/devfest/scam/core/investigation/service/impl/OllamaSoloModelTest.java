package pe.devfest.scam.core.investigation.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.fasterxml.jackson.databind.ObjectMapper;

import pe.devfest.scam.core.common.model.DomainException;

/** Interpretacion de la respuesta de Ollama: solo se acepta una evaluacion valida; nunca se inventa un resultado. */
class OllamaSoloModelTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private String ollama(String content) throws Exception {
        return mapper.writeValueAsString(Map.of("message", Map.of("content", content)));
    }

    @Test
    void acceptsAValidEvaluationAndBoundsTheLists() throws Exception {
        var answer = OllamaSoloModel.parse(mapper, ollama("{\"risk\":\"high\",\"summary\":\"Parece phishing\",\"reasons\":[\"a\",\"b\",\"c\",\"d\",\"e\"],\"actions\":[\"x\",\"\"]}"), "g");
        assertThat(answer.risk()).isEqualTo("HIGH");
        assertThat(answer.reasons()).hasSize(4);
        assertThat(answer.actions()).containsExactly("x");
        assertThat(answer.model()).isEqualTo("g");
    }

    @Test
    void rejectsAnythingThatIsNotAUsableEvaluation() throws Exception {
        for (String bad : new String[] {"{}", ollama("no es json"), ollama("{\"risk\":\"MAYBE\",\"summary\":\"x\"}"), ollama("{\"risk\":\"LOW\",\"summary\":\"\"}")}) {
            assertThatThrownBy(() -> OllamaSoloModel.parse(mapper, bad, "g")).isInstanceOf(DomainException.class);
        }
    }
}
