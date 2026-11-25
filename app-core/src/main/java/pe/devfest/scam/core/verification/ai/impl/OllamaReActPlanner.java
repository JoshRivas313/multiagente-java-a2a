package pe.devfest.scam.core.verification.ai.impl;

import java.util.Optional;
import java.util.Set;

import org.jboss.logging.Logger;

import com.fasterxml.jackson.databind.JsonNode;

import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.request.ResponseFormat;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.core.config.FastModel;
import pe.devfest.scam.core.verification.model.InvestigatorPrompt;
import pe.devfest.scam.core.verification.service.ReActPlannerPort;
import pe.devfest.scam.react.ReactLoop;

/** Gemma (Ollama, think=false) elige la siguiente accion del ciclo ReAct. Solo se acepta una accion de la lista cerrada. */
@ApplicationScoped
public class OllamaReActPlanner implements ReActPlannerPort {

    private static final Logger LOG = Logger.getLogger(OllamaReActPlanner.class);
    private static final Set<String> ACTIONS = Set.of(InvestigatorPrompt.INSPECT, InvestigatorPrompt.REGISTRY, InvestigatorPrompt.ADVISORY,
            ReactLoop.FINISH);

    private final ChatModel model;

    @Inject
    public OllamaReActPlanner(@FastModel ChatModel model) {
        this.model = model;
    }

    @Override
    public Optional<ReactLoop.Decision> decide(String prompt) {
        try {
            String raw = model.chat(ChatRequest.builder().messages(UserMessage.from(prompt)).responseFormat(ResponseFormat.JSON).build())
                    .aiMessage().text();
            return parse(raw);
        } catch (RuntimeException e) {
            LOG.warnf("El modelo no pudo decidir la siguiente accion ReAct (%s)", e.getMessage());
            return Optional.empty();
        }
    }

    static Optional<ReactLoop.Decision> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        int start = raw.indexOf('{');
        int end = raw.lastIndexOf('}');
        if (start < 0 || end <= start) {
            return Optional.empty();
        }
        try {
            JsonNode n = Json.mapper().readTree(raw.substring(start, end + 1));
            String action = n.path("accion").asText("").trim().toLowerCase();
            if (!ACTIONS.contains(action)) {
                return Optional.empty();
            }
            return Optional.of(new ReactLoop.Decision(clip(n.path("objetivo").asText(""), 160), action, n.path("claim").asText("").trim(),
                    clip(n.path("resumen").asText(""), 600)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static String clip(String s, int max) {
        String t = s.replaceAll("[\\p{Cntrl}]", " ").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
