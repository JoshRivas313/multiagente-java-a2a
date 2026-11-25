package pe.devfest.spike;

import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.a2a.server.agentexecution.AgentExecutor;
import io.a2a.server.agentexecution.RequestContext;
import io.a2a.server.events.EventQueue;
import io.a2a.server.tasks.TaskUpdater;
import io.a2a.spec.AgentCapabilities;
import io.a2a.spec.AgentCard;
import io.a2a.spec.AgentSkill;
import io.a2a.spec.JSONRPCError;
import io.a2a.spec.Part;
import io.a2a.spec.TaskState;
import io.a2a.spec.TextPart;
import io.a2a.spec.UnsupportedOperationError;

@Configuration
public class SpikeAgentConfig {

    /** Gemma por Ollama a traves de Spring AI: sin razonamiento previo (think=false) y con tope de tokens de salida. */
    @Bean
    ChatClient spikeChatClient(OllamaChatModel model, @Value("${spike.model:gemma4:e2b}") String modelName,
            @Value("${spike.max-tokens:400}") int maxTokens) {
        var options = OllamaChatOptions.builder().model(modelName).temperature(0.1).numPredict(maxTokens).disableThinking();
        return ChatClient.builder(model).defaultOptions(options).build();
    }

    @Bean
    AgentCard agentCard(@Value("${server.port:8080}") int port) {
        return new AgentCard.Builder()
                .name("Agente Spring AI (spike)")
                .description("Agente minimo: Spring Boot + Spring AI + Gemma, expuesto por A2A")
                .url("http://127.0.0.1:" + port + "/rpc")
                .version("0.0.1")
                .protocolVersion("0.3.0")
                .capabilities(new AgentCapabilities.Builder().streaming(true).build())
                .defaultInputModes(List.of("text"))
                .defaultOutputModes(List.of("text"))
                .skills(List.of(new AgentSkill.Builder().id("echo-gemma").name("Responder con Gemma")
                        .description("Responde en una frase a lo que se le envia").tags(List.of("spike")).build()))
                .build();
    }

    /** Mismo patron que los agentes de Rastro: SUBMITTED -> WORKING (con un paso en vivo) -> artefacto -> COMPLETED. */
    @Bean
    AgentExecutor agentExecutor(ChatClient chat) {
        return new AgentExecutor() {
            @Override
            public void execute(RequestContext context, EventQueue eventQueue) throws JSONRPCError {
                TaskUpdater updater = new TaskUpdater(context, eventQueue);
                if (context.getTask() == null) {
                    updater.submit();
                }
                updater.startWork();
                try {
                    String text = "";
                    for (Part<?> part : context.getMessage().getParts()) {
                        if (part instanceof TextPart t) {
                            text = t.getText();
                        }
                    }
                    updater.updateStatus(TaskState.WORKING, updater.newAgentMessage(List.of(new TextPart("{\"n\":1,\"tool\":\"gemma\"}")), Map.of("kind", "react-step")));
                    String answer = chat.prompt().user("Responde en una sola frase corta: " + text).call().content();
                    updater.addArtifact(List.of(new TextPart(answer)), "answer", "answer.txt", Map.of());
                    updater.complete();
                } catch (RuntimeException e) {
                    updater.fail(updater.newAgentMessage(List.of(new TextPart("Fallo: " + e.getMessage())), Map.of()));
                }
            }

            @Override
            public void cancel(RequestContext context, EventQueue eventQueue) throws JSONRPCError {
                throw new UnsupportedOperationError();
            }
        };
    }
}
