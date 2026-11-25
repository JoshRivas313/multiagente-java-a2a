# Spike: agente A2A con Spring Boot + Spring AI + Gemma

Agente mínimo para comprobar la viabilidad de migrar los agentes de Rastro a Spring AI. No forma parte del build raíz.

**Pila:** Spring Boot 4.1.1, Spring AI 2.0.1 (`spring-ai-starter-model-ollama`), `spring-ai-a2a-server-autoconfigure` 0.3.0 (SDK de A2A 0.3.3.Final, la misma generación del protocolo que usa Core con el SDK 0.3.4).

**Resultados medidos (2026-11-25):**
- Compila y arranca en ~7 s. Gemma (`gemma4:e2b`) por Ollama en CPU responde en 1,4–1,6 s con `disableThinking()` y `numPredict(400)` (en Spring AI 2.0.1 `defaultOptions` recibe el *builder*).
- La Agent Card sale en `/.well-known/agent-card.json` (protocolo 0.3.0, `streaming: true`).
- **El starter solo implementa `message/send`** (bloqueante); no hay `message/stream`. Como los agentes de Rastro publican sus pasos ReAct en vivo, `A2aJsonRpcController` implementa JSON-RPC con streaming SSE sobre el `RequestHandler` del SDK (independiente del framework). El formato en el cable es el mismo que el de los agentes Quarkus.
- Interoperabilidad: el `A2aAgentGateway` real de Core (SDK 0.3.4) lee la Agent Card y recibe `SUBMITTED → WORKING → WORKING (paso ReAct) → COMPLETED`.
- El starter 0.4.0 (SDK 1.4.0, otro grupo de Maven) tampoco trae streaming; se descartó para no cambiar de generación del protocolo.

Ejecutar: `mvn -DskipTests package && java -jar target/spike-spring-agent-0.0.1.jar` (puerto 8091; requiere Ollama en :11435).
