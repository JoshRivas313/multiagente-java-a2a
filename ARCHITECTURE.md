# Arquitectura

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

Core y Argos **no comparten código**: su contrato es el JSON versionado de [`contracts/audit/v1`](contracts/audit/v1/README.md),
que prueban los dos lados (`AuditContractTest`) y un tercer auditor en Python (`demo/auditor-alternativo`, en la rama `equipo-spring-ai`). Lumen y Nexo sí
comparten `shared-contracts` con Core: son independientes como procesos, no como contrato.

## Flujo (secuencia real)

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    participant F as Frontend (JS)
    participant C as Rastro Core (coordinador)
    participant L as Lumen (A2A)
    participant N as Nexo (A2A)
    participant A as Argos (A2A)
    U->>F: sube evidencia / "Iniciar investigación"
    F->>C: POST /api/cases/{id}/investigations?auditoria=&fuentes= (202)
    F-->>C: GET /events (SSE)
    C->>L: A2A message/stream (evidencia; Gemma multimodal extrae)
    L-->>C: Task SUBMITTED → WORKING → COMPLETED + afirmaciones, enlaces, remitentes
    C-->>F: SSE: TASK_CREATED, A2A_DELEGATION, TASK_UPDATE, PARTIAL_RESULT
    loop ronda 1..3
        C->>N: A2A message/stream (afirmaciones; Gemma elige herramientas Java; Java verifica)
        N-->>C: pasos ReAct en vivo + hallazgos (estado, riesgo, fuentes, verificaciones)
        C-->>F: SSE: TOOL_CALL…, FINDING…
        opt auditoria=true
            C->>A: A2A message/stream (hallazgos vigentes + afirmaciones)
            A-->>C: Task SUBMITTED → WORKING → COMPLETED + artefacto JSON (veredicto, contradicciones, solicitudes, auditor)
            alt NEEDS_MORE_EVIDENCE y ronda < 3
                C-->>F: SSE: A2A_DELEGATION, CONTRADICTION / REINVESTIGATION_REQUESTED
            else ACCEPTED / INCONCLUSIVE
                C-->>F: SSE: AUDIT_COMPLETED
            end
        end
    end
    C->>C: consolidar y persistir (Investigation, Findings, Tasks, Events)
    C-->>F: SSE: INVESTIGATION_COMPLETED
    F->>C: GET /api/cases/{id}/report
```

**Transporte de cada llamada.** Las tres delegaciones son A2A reales (evento `A2A_DELEGATION`, ids de tarea y de contexto A2A) y
el Inspector A2A muestra las tres. El campo `transport` de los eventos y de `/api/agents` se conserva: la variante integrada
(rama `evolucion/monolito-a2a`) registraba `LOCAL_CALL` para las llamadas internas, y las ejecuciones de esa rama se siguen
mostrando correctamente. Las anteriores a esa evolución no registran el transporte y se tratan como A2A.

**Opciones de ejecución.** `auditoria=false` ejecuta solo Lumen y Nexo (resultado `COMPLETED` que declara «sin auditoría
independiente»); `fuentes=todas|basicas` decide si el boletín de alertas se consulta desde la ronda 1 o solo si el auditor lo pide.

El coordinador es **lógica Java determinista** (`InvestigationCoordinatorImpl`): decide delegaciones, límites de rondas,
reintentos (auditor no disponible: 1 + 2 intentos con *backoff*), resultados parciales y estado final. No usa el modelo.

Estados finales: `COMPLETED`; `PARTIAL` (algún agente falló pero hay hallazgos; p. ej. auditor caído → sin veredicto);
`FAILED` (sin hallazgos). En ningún caso se rellena un resultado que un agente no produjo.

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

## Reglas de arquitectura (`ArchitectureRulesTest`, ArchUnit)

| # | Regla | Prueba |
|---|---|---|
| 1 | `model` no depende de frameworks, controladores, persistencia ni adaptadores | `model_hasNoFrameworkOrAdapterDependencies` |
| 2 | `service` solo tiene interfaces (excepto `service/impl`) | `service_containsOnlyInterfaces` |
| 3 | Implementaciones de casos de uso y puertos en `impl` (o `a2a`) | `implementationsOfPortsLiveInImplPackages` |
| 4 | Controladores sin repositorios, JPA ni modelos de IA | `controllers_doNotTouchPersistenceOrAi` |
| 5 | Los agentes acceden a modelos y fuentes solo por interfaces; ninguna clase de verificación usa clientes HTTP (nunca se navega a un enlace sospechoso) | `AgentArchitectureTest` (×3) |
| 6 | A2A no contamina dominio/servicios | `a2aIsConfinedToItsAdapter` |
| 7 | Entidades JPA solo en `repository/entity` | `jpaEntitiesOnlyInRepositoryEntity` |
| 8 | Endpoints `*Controller` | `restEndpointsFollowControllerConvention` |
| 9 | `Clock` inyectado (nada de `Instant.now()`) | `timeComesFromInjectedClock` |
| 10 | Sin ciclos entre funcionalidades | `noCyclesBetweenFeatures` |
| 11 | Dependencias hacia abstracciones (capas; nadie referencia `impl`) | `dependenciesPointTowardsAbstractions` |

Pruebas **centinela**: comprueban que se importaron >100 clases, que cada capa y cada funcionalidad tienen clases, que hay
exactamente 7 entidades, y que una regla que *debe* fallar falla (el motor detecta violaciones).
Adaptadas a Spring MVC y a la inyección de Spring (`@RestController`, `@Component`).

## Modelo de datos (SQLite, Flyway `V1__init.sql`)

```mermaid
erDiagram
    case_file ||--o{ evidence : tiene
    case_file ||--o{ investigation : ejecuta
    investigation ||--o{ agent_task : delega
    investigation ||--o{ finding : produce
    finding ||--o{ verification : "registra (llamadas a herramientas)"
    case_file ||--o{ investigation_event : traza
```

* Instantes como *epoch millis* (`INTEGER`) para evitar ambigüedades de SQLite.
* `finding.superseded`: una nueva verificación de la misma afirmación crea un hallazgo nuevo y marca el anterior; así se conserva el
  **historial** y se calcula "qué cambió y por qué" (`ChangeDetector`).
* `investigation_event` es el origen único de lo que el frontend ve por SSE y en el historial.
* Una única conexión JDBC (`max-size=1`) + `transaction_mode=IMMEDIATE` serializa el acceso: SQLite admite un solo escritor.
* Al arrancar, `InterruptedRunRecovery` cierra como `FAILED` las investigaciones que quedaron "en ejecución" por un reinicio.

## ReAct y observabilidad

```
Coordinador ──A2A message/stream──▶ Nexo
                                      ├─ ReActPlannerPort (Gemma): {objetivo, accion, claim}
                                      ├─ ReactLoop → InvestigationToolbox → DomainInspectionTool / OfficialRegistryTool / AdvisoryFeedTool
                                      └─ cada ReactStep ──A2A TaskStatusUpdate(WORKING, kind=react-step)──▶ Coordinador
Coordinador: TaskTracker.observe → evento TOOL_CALL (persistido) → SSE → etapa A2A e Inspector A2A
```

Los pasos A2A pueden llegar desordenados; cada `ReactStep` lleva su número `n` y la interfaz y las pruebas ordenan por él.

## Tiempo real

`GET /api/cases/{id}/events` (SSE). El primer elemento (`HEARTBEAT: connected`) se emite **después** de suscribirse al flujo vivo, así
el cliente no puede perder eventos (hay prueba de esa carrera). El cliente consulta además `/events/history` y deduplica por `id`.
Cada evento lleva `correlationId` (`{investigación}#r{ronda}-{investigate|audit}` o `#extract-{evidencia}`), también enviado
como metadato del mensaje A2A y del artefacto.

## Frontend

HTML5 + JavaScript nativo (módulos ES) servido por Core (Spring Boot, desde `META-INF/resources`). Tailwind compilado localmente con **variables CSS** (`--c-*`), por lo
que los dos temas comparten componentes (paletas pedidas: oscuro `#0B1220/#111D30/#182942/#60A5FA/#F1F6FF`, claro
`#F5F8FD/#FFFFFF/#EAF1FB/#2563EB/#15243B`). Tema: sistema → preferencia guardada (`localStorage`) → conmutador manual; `theme-init.js`
evita el parpadeo. Accesibilidad: salto al contenido, foco visible, objetivos ≥44 px, `aria-live` en la actividad, tablas con
`caption`, estados no solo por color (icono + texto), `prefers-reduced-motion`.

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
