# Arquitectura

Módulos, capas, reglas y decisiones de diseño. El recorrido de una investigación está en [FLUJOS.md](FLUJOS.md) y los datos en [BASE_DE_DATOS.md](BASE_DE_DATOS.md).

## Contenido

- [Módulos Maven](#módulos-maven)
- [Estructura del repositorio](#estructura-del-repositorio)
- [Capas por funcionalidad (puertos y adaptadores)](#capas-por-funcionalidad-puertos-y-adaptadores)
- [Reglas de arquitectura](#reglas-de-arquitectura)
- [Decisiones y desviaciones](#decisiones-y-desviaciones)
- [Versiones](#versiones)

## Módulos Maven

| Módulo | Responsabilidad | Depende de |
|---|---|---|
| `shared-contracts` | Records JSON de los mensajes entre Core, Lumen y Nexo (`VisualRequest/Response`, `InvestigationRequest/Response`, `FindingDto`…), `Json`, `ReactLoop`. **Sin framework.** | Jackson |
| `agent-visual` | **Lumen**: servicio Spring Boot + Spring AI con servidor A2A. Gemma multimodal extrae afirmaciones; Java las valida (`ExtractionSanitizer`). | `shared-contracts` |
| `agent-investigator` | **Nexo**: servicio Spring Boot + Spring AI con servidor A2A. Bucle ReAct: Gemma elige la herramienta Java, Java verifica con `FindingPolicy`. | `shared-contracts` |
| `agent-auditor` | **Argos**: servicio Spring Boot + Spring AI con servidor A2A. Reglas de auditoría → contradicciones y solicitudes de verificación. Tiene sus propios tipos de contrato. | — (no depende de `shared-contracts`) |
| `a2a-spring-support` | Endpoint JSON-RPC de A2A **con streaming SSE** para los agentes Spring (el starter `spring-ai-a2a` solo trae `message/send`), autoconfigurado sobre el `RequestHandler` del SDK. | SDK A2A |
| `app-core` | API REST, SSE, coordinador, **cliente A2A de los tres agentes**, SQLite, frontend estático. | contratos |
| `frontend-build` | Tailwind compilado (`npm run build`). | — |

Cada agente es **un proceso aparte** (Lumen :8081, Nexo :8082, Argos :8083) que publica su Agent Card
(`/.well-known/agent-card.json`) y atiende JSON‑RPC con streaming. Core los descubre y los invoca por A2A; no contiene su lógica.

Core y Argos **no comparten código**: su contrato es el JSON versionado de [`contracts/audit/v1`](../contracts/audit/v1/README.md),
que también cumple un tercer auditor en Python (`demo/auditor-alternativo`, en la etiqueta `equipo-spring-ai`). Lumen y Nexo sí
comparten `shared-contracts` con Core: son independientes como procesos, no como contrato.

## Estructura del repositorio

```
multiagente-java-a2a/
├── pom.xml                 BOM y versiones
├── shared-contracts/       records JSON de Core (sin framework) y ReactLoop
├── agent-visual/           Lumen: extracción con Gemma multimodal + servidor A2A (:8081)
├── agent-investigator/     Nexo: investigación ReAct con herramientas Java + servidor A2A (:8082)
├── agent-auditor/          Argos: reglas de auditoría + servidor A2A (:8083), con sus propios tipos de contrato
├── app-core/               API REST, SSE, coordinador, cliente A2A, SQLite, frontend (:8080)
├── contracts/audit/v1/     contrato JSON entre Core y Argos
├── evaluacion/             medición: línea base, comparación de tres niveles, independencia de Argos
├── frontend-build/         Tailwind (npm run build)
├── scripts/                start-all, stop-all, e2e-demo
├── docs/                   documentación por temas
└── docker-compose.yml
```

## Capas por funcionalidad (puertos y adaptadores)

```
casefile/  evidence/  investigation/  report/   (funcionalidades)   common/  config/
   ├── controller/        endpoints Spring MVC  (*Controller)
   ├── dto/               entrada/salida HTTP
   ├── model/             dominio puro (sin frameworks)
   ├── service/           interfaces: casos de uso y puertos (AgentGateway, EventPublisher, PdfContentExtractor…)
   │   └── impl/          implementaciones de servicios
   ├── a2a/               adaptador del protocolo (A2aAgentGateway) — único lugar que importa io.a2a
   ├── repository/        puertos de persistencia
   │   ├── impl/          adaptadores JPA / sistema de archivos
   │   └── entity/        entidades JPA (único lugar con jakarta.persistence)
   └── config/            configuración y cableado Spring
```

Solo se crean las capas que una funcionalidad necesita (p. ej. `casefile` no tiene `a2a`; `report` no tiene `repository`).

Cada agente (`agent-visual`, `agent-investigator`, `agent-auditor`) conserva una estructura pequeña: `model` (reglas puras), `service`
(caso de uso + puertos: `EvidenceModelPort`, `SummaryModelPort`, `OfficialRegistryPort`, `AdvisoryFeedPort`…), `service/impl`, `ai/impl`
(adaptadores Spring AI `ChatClient` → Gemma), `tools` (herramientas Java), `a2a` (Agent Card + `AgentExecutor`) y `config`; Argos añade `contract`
(sus tipos del contrato `audit/v1`). `investigation` en Core solo depende del puerto `AgentGateway`.

### Puertos y adaptadores principales

| Puerto (interfaz) | Adaptador | Notas |
|---|---|---|
| `AgentGateway` (app-core) | `A2aAgentGateway` | descubre a los tres agentes por Agent Card, cliente JSON‑RPC con streaming, traduce estados de tarea |
| `EventPublisher` / `EventStream` | `EventPublisherImpl` | persiste cada evento y lo difunde por SSE (suscripciones propias + `SseEmitter`) |
| `*Repository` | `Jpa*Repository` | SQLite vía Hibernate ORM; el dominio no conoce las entidades |
| `EvidenceFileStore` | `FileSystemEvidenceFileStore` | solo acepta nombres generados por el servidor |
| `PdfContentExtractor` | `PdfBoxContentExtractor` | texto o, si no hay, primera página renderizada |
| `EvidenceModelPort` (visual) | `OllamaEvidenceModel` | `ChatClient` de Spring AI, imagen como `Media`, formato JSON (`format=json`) |
| `SummaryModelPort` / `AssessmentModelPort` | `OllamaSummaryModel` / `OllamaAssessmentModel` | Gemma solo **redacta** |
| `OfficialRegistryPort` / `AdvisoryFeedPort` | `JsonOfficialRegistry` / `JsonAdvisoryFeed` | fuentes autorizadas locales (ficticias) |

## Reglas de arquitectura

| # | Regla |
|---|---|
| 1 | `model` no depende de frameworks, controladores, persistencia ni adaptadores |
| 2 | `service` solo tiene interfaces (excepto `service/impl`) |
| 3 | Implementaciones de casos de uso y puertos en `impl` (o `a2a`) |
| 4 | Controladores sin repositorios, JPA ni modelos de IA |
| 5 | Los agentes acceden a modelos y fuentes solo por interfaces; ninguna clase de verificación usa clientes HTTP (nunca se navega a un enlace sospechoso) |
| 6 | A2A no contamina dominio/servicios |
| 7 | Entidades JPA solo en `repository/entity` |
| 8 | Endpoints `*Controller` |
| 9 | `Clock` inyectado (nada de `Instant.now()`) |
| 10 | Sin ciclos entre funcionalidades |
| 11 | Dependencias hacia abstracciones (capas; nadie referencia `impl`) |

## Decisiones y desviaciones

1. **Versiones.** Todo el sistema usa Spring Boot 4.1.1 y Spring AI 2.0.1. Core usa el SDK A2A 0.3.4 y los agentes el 0.3.3.Final que trae el starter `spring-ai-a2a`: misma generación del protocolo (0.3.0); Core consume a los tres agentes con su cliente real (verificado con pruebas y e2e). La línea 1.0.0.Alpha* del SDK se descartó.
2. **Panache no se usa.** Se usa Hibernate ORM + `EntityManager` detrás de puertos: los repositorios exponen nombres de dominio y Panache
   (activo o repositorio base) filtraría su API (`find`, `persist`) a esos puertos.
3. **Flyway y SQLite.** Flyway aplica `db/migration` al arrancar, antes de que JPA se inicialice (`spring-boot-starter-flyway`). `DatabaseConfig` crea la carpeta del archivo `.db` (SQLite no crea directorios) y limita Hikari a **una conexión** con `transaction_mode=IMMEDIATE`, porque SQLite admite un solo escritor.
4. **ReAct con guardas.** Gemma (`OllamaReActPlanner`, puerto `ReActPlannerPort`, `think=false`) elige la siguiente herramienta; el motor
   (`ReactLoop`) la ejecuta con las herramientas Java reales (`InvestigationToolbox`, `AuditToolbox`) y devuelve la observación. Guardas:
   argumentos solo numéricos, lista cerrada de acciones, máximo de pasos, corte de repeticiones, fuente no autorizada rechazada por Java y
   verificaciones obligatorias completadas por Java (paso `GUARD`). Los estados y el veredicto los siguen decidiendo `FindingPolicy` y
   `AuditPolicy`, de modo que un texto hostil en una evidencia no puede cambiar un resultado. Si el modelo no responde, el agente degrada a
   solo-`GUARD` (los hallazgos son los mismos, sin decisiones del modelo).
5. **Afirmaciones derivadas por reglas.** El agente visual ya no acepta las "claims" del modelo (en las primeras pruebas duplicaba o
   inventaba tipos); las deriva de campos validados (URLs presentes en el texto, remitentes con forma válida) y de reglas.
6. **Solicitud de nuevas verificaciones.** El auditor las devuelve en su resultado y el coordinador las delega por A2A al investigador.
   Es el mismo patrón "auditor → coordinador → investigador" y evita ciclos A2A entre agentes.
7. **Segunda fuente bajo demanda.** Con `fuentes=basicas` el boletín de alertas solo se consulta cuando el auditor lo pide (o en
   rondas ≥2); eso hace reproducible el rechazo del auditor de la demo sin simularlo: la regla es "una conclusión de riesgo sobre
   una sola categoría de fuente no se acepta". El perfil por defecto (`todas`) lo consulta desde la ronda 1; la medición mostró que
   ambos perfiles llegan al mismo riesgo final y que `basicas` cuesta más inferencias, pero es el que hace visible la colaboración
   Nexo ↔ Argos (contradicciones detectadas y resueltas en la ronda 2).
8. **`think: false` y tope de tokens.** Spring AI lo expone en `OllamaChatOptions` (`disableThinking()`, `numPredict`): los tres agentes lo aplican en `ModelConfig`/`VisualConfig`/`InvestigatorConfig`.

9. **Streaming A2A en Spring.** El starter `spring-ai-a2a` (0.3.0 y 0.4.0) solo implementa `message/send`; los agentes publican sus pasos ReAct en vivo, así que `a2a-spring-support` añade el endpoint `/rpc` con `message/stream` (SSE) sobre el `RequestHandler` del SDK. La Agent Card anuncia esa URL.
10. **Una sola pila.** Core y los tres agentes son Spring Boot. Los agentes no heredan del pom raíz y Core tampoco: el raíz es un agregador con las versiones de `shared-contracts` (Java puro). Core se migró de Quarkus conservando la API y el frontend; se comparó llamada por llamada contra el Core anterior.
11. **Jackson.** Spring Boot 4 usa Jackson 3 en la capa web; el SDK de A2A y `shared-contracts` usan Jackson 2. Por eso `OllamaSoloModel` usa el mapper de Jackson 2 del contrato (`Json.mapper()`) en vez de inyectar un `ObjectMapper`.
12. **Cargador de clases del SDK de A2A.** El SDK localiza su cliente HTTP con `ServiceLoader`; en el jar ejecutable de Spring Boot el hilo asíncrono del *common pool* no ve las librerías anidadas, así que `A2aAgentGateway.fetchCard` propaga el cargador de clases del llamador.

## Versiones

| Componente | Versión | Nota |
|---|---|---|
| Java | 21 (`release 21`; probado con JDK 22) | |
| Spring Boot (Core y agentes) | **4.1.1** | cada módulo declara el parent de Spring Boot; el pom raíz es solo un agregador |
| Spring AI (`spring-ai-starter-model-ollama`) | **2.0.1** | Gemma por Ollama con `ChatClient`; `think=false` (`disableThinking()`) y tope de tokens (`numPredict`) |
| Spring AI A2A (`spring-ai-a2a-server-autoconfigure`) | **0.3.0** (SDK A2A 0.3.3.Final) | solo implementa `message/send`; el streaming SSE lo aporta `a2a-spring-support` |
| A2A Java SDK (`io.github.a2asdk`) | **0.3.4** en Core, **0.3.3.Final** en los agentes (protocolo A2A 0.3.0) | La línea 1.0.0.Alpha* es pre-release y no se usó |
| SQLite | `sqlite-jdbc` + `hibernate-community-dialects` (versiones gestionadas por Spring Boot), Hikari con 1 conexión | |
| Migraciones | Flyway (al arrancar, antes de JPA) | |
| PDF | Apache PDFBox 3.0.8 | |
| Frontend | Tailwind CSS 3.4.17 (compilado) | sin CDN en ejecución |
| Modelo | `gemma4:e2b` (multimodal) vía Ollama 0.40.x | `gemma4:e4b` también sirve (`-Model gemma4:e4b`) |

---

[Volver al README](../README.md)
