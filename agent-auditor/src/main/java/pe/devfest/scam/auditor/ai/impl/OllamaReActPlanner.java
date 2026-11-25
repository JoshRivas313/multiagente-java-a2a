package pe.devfest.scam.auditor.ai.impl;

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
import pe.devfest.scam.auditor.config.FastModel;
import pe.devfest.scam.auditor.model.AuditorPrompt;
import pe.devfest.scam.auditor.service.ReActPlannerPort;
import pe.devfest.scam.auditor.contract.Json;
import pe.devfest.scam.auditor.react.ReactLoop;

/** Gemma (Ollama, think=false) elige la siguiente accion del auditor. Solo se acepta una accion de la lista cerrada. */
@ApplicationScoped
public class OllamaReActPlanner implements ReActPlannerPort {

    private static final Logger LOG = Logger.getLogger(OllamaReActPlanner.class);
    private static final Set<String> ACTIONS = Set.of(AuditorPrompt.CONTRADICTIONS, AuditorPrompt.COVERAGE, AuditorPrompt.REQUEST, ReactLoop.FINISH);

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
                    clip(n.path("resumen").asText(""), 400)));
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    private static String clip(String s, int max) {
        String t = s.replaceAll("[\\p{Cntrl}]", " ").trim();
        return t.length() > max ? t.substring(0, max) : t;
    }
}
