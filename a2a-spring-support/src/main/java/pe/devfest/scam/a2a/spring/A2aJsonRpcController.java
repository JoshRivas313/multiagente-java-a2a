package pe.devfest.scam.a2a.spring;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Flow;
import java.util.concurrent.atomic.AtomicLong;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import io.a2a.server.ServerCallContext;
import io.a2a.server.auth.UnauthenticatedUser;
import io.a2a.server.requesthandlers.RequestHandler;
import io.a2a.spec.EventKind;
import io.a2a.spec.JSONRPCError;
import io.a2a.spec.NonStreamingJSONRPCRequest;
import io.a2a.spec.SendMessageRequest;
import io.a2a.spec.SendMessageResponse;
import io.a2a.spec.SendStreamingMessageRequest;
import io.a2a.spec.SendStreamingMessageResponse;
import io.a2a.spec.StreamingEventKind;
import io.a2a.spec.StreamingJSONRPCRequest;
import io.a2a.util.Utils;

/**
 * Endpoint JSON-RPC de A2A con streaming SSE sobre el RequestHandler del SDK (independiente del framework).
 * El starter spring-ai-a2a solo implementa message/send; los agentes de Rastro publican sus pasos en vivo, asi que necesitan message/stream.
 */
@RestController
@RequestMapping("/rpc")
public class A2aJsonRpcController {

    private static final ObjectMapper MAPPER = Utils.OBJECT_MAPPER;

    private final RequestHandler handler;

    public A2aJsonRpcController(RequestHandler handler) {
        this.handler = handler;
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public Object rpc(@RequestBody String body) throws IOException {
        JsonNode root = MAPPER.readTree(body);
        String method = root.path("method").asText();
        ServerCallContext ctx = new ServerCallContext(UnauthenticatedUser.INSTANCE, Map.of(), Set.of());
        try {
            if (SendStreamingMessageRequest.METHOD.equals(method)) {
                StreamingJSONRPCRequest<?> req = MAPPER.readValue(body, StreamingJSONRPCRequest.class);
                return stream((SendStreamingMessageRequest) req, ctx);
            }
            if (SendMessageRequest.METHOD.equals(method)) {
                SendMessageRequest req = (SendMessageRequest) MAPPER.readValue(body, NonStreamingJSONRPCRequest.class);
                EventKind result = handler.onMessageSend(req.getParams(), ctx);
                return json(new SendMessageResponse(req.getId(), result));
            }
        } catch (JSONRPCError e) {
            return json(new SendMessageResponse(root.path("id").asText(), e));
        }
        return ResponseEntity.badRequest().body("{\"jsonrpc\":\"2.0\",\"error\":{\"code\":-32601,\"message\":\"Method not found: " + method + "\"}}");
    }

    private SseEmitter stream(SendStreamingMessageRequest req, ServerCallContext ctx) {
        SseEmitter emitter = new SseEmitter(0L);
        AtomicLong seq = new AtomicLong();
        Flow.Publisher<StreamingEventKind> publisher = handler.onMessageSendStream(req.getParams(), ctx);
        publisher.subscribe(new Flow.Subscriber<>() {
            @Override
            public void onSubscribe(Flow.Subscription s) {
                s.request(Long.MAX_VALUE);
            }

            @Override
            public void onNext(StreamingEventKind event) {
                try {
                    String data = MAPPER.writeValueAsString(new SendStreamingMessageResponse(req.getId(), event));
                    emitter.send(SseEmitter.event().data(data).id(Long.toString(seq.incrementAndGet())));
                } catch (IOException e) {
                    emitter.completeWithError(e);
                }
            }

            @Override
            public void onError(Throwable t) {
                emitter.completeWithError(t);
            }

            @Override
            public void onComplete() {
                emitter.complete();
            }
        });
        return emitter;
    }

    private ResponseEntity<String> json(Object response) throws IOException {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(MAPPER.writeValueAsString(response));
    }
}
