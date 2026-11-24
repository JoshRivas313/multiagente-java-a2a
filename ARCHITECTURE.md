# Arquitectura

## Módulos Maven

| Módulo | Responsabilidad | Depende de |
|---|---|---|
| `shared-contracts` | Records JSON de los mensajes A2A (`VisualRequest/Extraction`, `InvestigationRequest/Result`, `AuditRequest/Result`, `FindingDto`…), `Json`, `AgentIds`. **Sin framework.** | Jackson |
| `agent-visual` | Servicio Quarkus con servidor A2A. Gemma multimodal → texto/URLs/remitentes validados por Java. | contratos |
| `agent-investigator` | Servicio Quarkus con servidor A2A. Herramientas Java + fuentes autorizadas → hallazgos. | contratos |
| `agent-auditor` | Servicio Quarkus con servidor A2A. Reglas de auditoría → contradicciones y solicitudes de verificación. | contratos |
| `app-core` | API REST, SSE, coordinador, cliente A2A, SQLite, frontend estático. | contratos |
| `frontend-build` | Tailwind compilado + copia de Cytoscape a `app-core` (perfil Maven `-Pfrontend` o `npm run build`). | — |

Los agentes **no comparten código de negocio**: solo el módulo de contratos (el "idioma" A2A). Cada uno publica su Agent Card
(`/.well-known/agent-card.json`) y atiende JSON‑RPC con streaming.

## Flujo (secuencia real)

```mermaid
sequenceDiagram
    autonumber
    actor U as Usuario
    participant F as Frontend (JS)
    participant C as app-core (Coordinador)
    participant V as agent-visual (Gemma)
    participant I as agent-investigator
    participant A as agent-auditor
    U->>F: sube evidencia / "Iniciar investigación"
    F->>C: POST /api/cases/{id}/investigations (202)
    F-->>C: GET /events (SSE)
    C->>V: A2A message/stream (TextPart + FilePart)
    V-->>C: Task SUBMITTED → WORKING → COMPLETED + artefacto JSON
    C-->>F: SSE: TASK_CREATED, A2A_DELEGATION, TASK_UPDATE, PARTIAL_RESULT
    loop ronda 1..3
        C->>I: A2A (afirmaciones nuevas + contexto + fuentes pedidas)
        I-->>C: hallazgos (estado, riesgo, fuentes, verificaciones)
        C-->>F: SSE: FINDING…
        C->>A: A2A (hallazgos vigentes + afirmaciones)
        A-->>C: veredicto + contradicciones + solicitudes
        alt NEEDS_MORE_EVIDENCE y ronda < 3
            C-->>F: SSE: CONTRADICTION / REINVESTIGATION_REQUESTED
        else ACCEPTED / INCONCLUSIVE
            C-->>F: SSE: AUDIT_COMPLETED
        end
    end
    C->>C: consolidar y persistir (Investigation, Findings, Tasks, Events)
    C-->>F: SSE: INVESTIGATION_COMPLETED
    F->>C: GET /api/cases/{id}/report
```

El coordinador es **lógica Java determinista** (`InvestigationCoordinatorImpl`): decide delegaciones, límites de rondas,
reintentos (agente no disponible: 1 + 2 intentos con *backoff*), resultados parciales y estado final. No usa el modelo.

Estados finales: `COMPLETED`; `PARTIAL` (algún agente falló pero hay hallazgos; p. ej. auditor caído → sin veredicto);
`FAILED` (sin hallazgos). En ningún caso se rellena un resultado que un agente no produjo.

## Capas por funcionalidad (puertos y adaptadores)

```
casefile/  evidence/  investigation/  report/   (funcionalidades)   common/  config/
   ├── controller/        endpoints Jakarta REST  (*Controller)
   ├── dto/               entrada/salida HTTP
   ├── model/             dominio puro (sin frameworks)
   ├── service/           interfaces: casos de uso y puertos (AgentGateway, EventPublisher, PdfContentExtractor…)
   │   └── impl/          implementaciones de servicios
   ├── a2a/               adaptador del protocolo (A2aAgentGateway) — único lugar que importa io.a2a
   ├── repository/        puertos de persistencia
   │   ├── impl/          adaptadores JPA / sistema de archivos
   │   └── entity/        entidades JPA (único lugar con jakarta.persistence)
   └── config/            configuración y cableado CDI
```

Solo se crean las capas que una funcionalidad necesita (p. ej. `casefile` no tiene `a2a`; `report` no tiene `repository`).

Cada **agente** aplica lo mismo en pequeño: `model` (reglas puras), `service` (caso de uso + puertos `EvidenceModelPort`,
`SummaryModelPort`, `AssessmentModelPort`, `OfficialRegistryPort`, `AdvisoryFeedPort`), `service/impl`, `ai/impl`
(adaptadores LangChain4j → Gemma), `tools` (herramientas Java), `a2a` (Agent Card + `AgentExecutor`), `config`.

### Puertos y adaptadores principales

| Puerto (interfaz) | Adaptador | Notas |
|---|---|---|
| `AgentGateway` (app-core) | `A2aAgentGateway` | descubre por Agent Card, cliente JSON‑RPC con streaming, traduce estados de tarea |
| `EventPublisher` / `EventStream` | `EventPublisherImpl` | persiste cada evento y lo difunde por SSE (`BroadcastProcessor`) |
| `*Repository` | `Jpa*Repository` | SQLite vía Hibernate ORM; el dominio no conoce las entidades |
| `EvidenceFileStore` | `FileSystemEvidenceFileStore` | solo acepta nombres generados por el servidor |
| `PdfContentExtractor` | `PdfBoxContentExtractor` | texto o, si no hay, primera página renderizada |
| `EvidenceModelPort` (visual) | `OllamaEvidenceModel` | `ChatModel` de Quarkus LangChain4j, `ImageContent` base64, formato JSON |
| `SummaryModelPort` / `AssessmentModelPort` | `OllamaSummaryModel` / `OllamaAssessmentModel` | Gemma solo **redacta** |
| `OfficialRegistryPort` / `AdvisoryFeedPort` | `JsonOfficialRegistry` / `JsonAdvisoryFeed` | fuentes autorizadas locales (ficticias) |

## Reglas de arquitectura (`ArchitectureRulesTest`, ArchUnit)

| # | Regla | Prueba |
|---|---|---|
| 1 | `model` no depende de frameworks, controladores, persistencia ni adaptadores | `model_hasNoFrameworkOrAdapterDependencies` |
| 2 | `service` solo tiene interfaces (excepto `service/impl`) | `service_containsOnlyInterfaces` |
| 3 | Implementaciones de casos de uso y puertos en `impl` (o `a2a`) | `implementationsOfPortsLiveInImplPackages` |
| 4 | Controladores sin repositorios, JPA ni modelos de IA | `controllers_doNotTouchPersistenceOrAi` |
| 5 | Los agentes acceden a modelos y fuentes solo por interfaces | `AgentArchitectureTest` (×3) |
| 6 | A2A no contamina dominio/servicios | `a2aIsConfinedToItsAdapter` |
| 7 | Entidades JPA solo en `repository/entity` | `jpaEntitiesOnlyInRepositoryEntity` |
| 8 | Endpoints `*Controller` | `restEndpointsFollowControllerConvention` |
| 9 | `Clock` inyectado (nada de `Instant.now()`) | `timeComesFromInjectedClock` |
| 10 | Sin ciclos entre funcionalidades | `noCyclesBetweenFeatures` |
| 11 | Dependencias hacia abstracciones (capas; nadie referencia `impl`) | `dependenciesPointTowardsAbstractions` |

Pruebas **centinela**: comprueban que se importaron >100 clases, que cada capa y cada funcionalidad tienen clases, que hay
exactamente 7 entidades, y que una regla que *debe* fallar falla (el motor detecta violaciones).
Adaptadas a Jakarta REST y CDI (`@Path`, `@ApplicationScoped`), no a Spring.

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
Coordinador ──A2A message/stream──▶ Investigador
                                      ├─ ReActPlannerPort (Gemma): {objetivo, accion, claim}
                                      ├─ ReactLoop → InvestigationToolbox → DomainInspectionTool / OfficialRegistryTool / AdvisoryFeedTool
                                      └─ cada ReactStep ──A2A TaskStatusUpdate(WORKING, kind=react-step)──▶ Coordinador
Coordinador: TaskTracker.observe → evento TOOL_CALL (persistido) → SSE → etapa A2A y Detalles técnicos
```

Los pasos A2A pueden llegar desordenados; cada `ReactStep` lleva su número `n` y la interfaz y las pruebas ordenan por él.

## Tiempo real

`GET /api/cases/{id}/events` (SSE). El primer elemento (`HEARTBEAT: connected`) se emite **después** de suscribirse al flujo vivo, así
el cliente no puede perder eventos (hay prueba de esa carrera). El cliente consulta además `/events/history` y deduplica por `id`.
Cada evento lleva `correlationId` (`{investigación}#r{ronda}-{investigate|audit}` o `#extract-{evidencia}`), también enviado
como metadato del mensaje A2A y del artefacto.

## Frontend

HTML5 + JavaScript nativo (módulos ES) servido por Quarkus. Tailwind compilado localmente con **variables CSS** (`--c-*`), por lo
que los dos temas comparten componentes (paletas pedidas: oscuro `#0B1220/#111D30/#182942/#60A5FA/#F1F6FF`, claro
`#F5F8FD/#FFFFFF/#EAF1FB/#2563EB/#15243B`). Tema: sistema → preferencia guardada (`localStorage`) → conmutador manual; `theme-init.js`
evita el parpadeo. Accesibilidad: salto al contenido, foco visible, objetivos ≥44 px, `aria-live` en la actividad, tablas con
`caption`, estados no solo por color (icono + texto), `prefers-reduced-motion`.

## Decisiones y desviaciones

1. **Versiones.** A2A SDK 0.3.4 (último estable; 1.0.0.Alpha* descartado). `quarkus-langchain4j` 1.8.4 se publicó contra Quarkus 3.27.2 y
   el SDK A2A 0.3.4 se construyó contra Quarkus 3.28.2; se usa 3.28.5 y se verificó con compilación, pruebas y ejecución real.
2. **Panache no se usa.** Se usa Hibernate ORM + `EntityManager` detrás de puertos: los repositorios exponen nombres de dominio y Panache
   (activo o repositorio base) filtraría su API (`find`, `persist`) a esos puertos.
3. **Flyway programático.** no se probó la extensión `quarkus-flyway` con SQLite (no figura entre sus bases de datos documentadas); se aplica
   `Flyway.configure()` en el arranque (`DatabaseMigration`), tras crear la carpeta del archivo `.db`, y funciona.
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
7. **Segunda fuente bajo demanda.** El boletín de alertas solo se consulta cuando el auditor lo pide (o en rondas ≥2); eso hace
   reproducible el rechazo del auditor de la demo sin simularlo: la regla es "una conclusión de riesgo sobre una sola categoría de
   fuente no se acepta".
8. **`think: false`.** La extensión Ollama de Quarkus no lo expone, pero `langchain4j-ollama` (ya en el classpath) sí: planificador y narrativas usan `OllamaChatModel` con `think(false)` (calificador `@FastModel`). El agente visual aún usa la extensión.
