package pe.devfest.scam.a2a.spring;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.context.annotation.Bean;

import io.a2a.server.requesthandlers.RequestHandler;

/** Registra el endpoint JSON-RPC con streaming sobre el RequestHandler que construye el starter de Spring AI A2A. */
@AutoConfiguration
public class A2aStreamingAutoConfiguration {

    @Bean
    A2aJsonRpcController a2aJsonRpcController(RequestHandler handler) {
        return new A2aJsonRpcController(handler);
    }
}
