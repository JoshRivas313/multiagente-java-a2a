package pe.devfest.scam.investigator.ai.impl;

import java.util.Optional;
import java.util.Set;


import com.fasterxml.jackson.databind.JsonNode;

import pe.devfest.scam.contracts.Json;
import pe.devfest.scam.investigator.model.InvestigatorPrompt;
import pe.devfest.scam.investigator.service.ReActPlannerPort;
import pe.devfest.scam.react.ReactLoop;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;

/** Gemma (Ollama, think=false) elige la siguiente accion del ciclo ReAct. Solo se acepta una accion de la lista cerrada. */
@Component
public class OllamaReActPlanner implements ReActPlannerPort {

    private static final Logger LOG = LoggerFactory.getLogger(OllamaReActPlanner.class);
    private static final Set<String> ACTIONS = Set.of(InvestigatorPrompt.INSPECT, InvestigatorPrompt.REGISTRY, InvestigatorPrompt.ADVISORY,
            ReactLoop.FINISH);

    private final ChatClient chat;

    public OllamaReActPlanner(@Qualifier("fastJson") ChatClient chat) {
        this.chat = chat;
    }

    @Override
    public Optional<ReactLoop.Decision> decide(String prompt) {
        try {
            String raw = chat.prompt().user(prompt).call().content();
            return parse(raw);
        } catch (RuntimeException e) {
            LOG.warn("El modelo no pudo decidir la siguiente accion ReAct ({})", e.getMessage());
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
