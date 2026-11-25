# Rastro — un equipo de tres agentes A2A (Lumen, Nexo y Argos) con Java y Gemma para investigar estafas digitales

Sistema en **Java 21** (agentes con **Spring Boot + Spring AI**, coordinador con Quarkus) para la demo técnica del DevFest Piura. Una persona sube una captura, un PDF o el texto de un
mensaje sospechoso y un **equipo de tres agentes independientes** lo analiza: **Lumen** extrae las afirmaciones con **Gemma** (local,
vía Ollama), **Nexo** las verifica contra fuentes autorizadas con herramientas Java y reglas deterministas, y **Argos** audita el
expediente. Cada agente es **un servicio aparte con su Agent Card**; **Rastro Core** los coordina por el **protocolo A2A real**. Una
interfaz web permite observar y verificar cada paso.

> No es un chatbot ni una simulación: todo lo que ves (eventos, hallazgos, contradicciones, cambios entre investigaciones)
> lo produce el flujo ejecutado y queda persistido en SQLite.

```
Usuario ─▶ Rastro Core :8080 (API REST + SSE + UI + SQLite; coordinador y cliente A2A)
              │  A2A (JSON-RPC + SSE, Agent Card)
              ├──▶ Lumen :8081  extracción: Gemma multimodal → afirmaciones        (agent-visual)
              ├──▶ Nexo  :8082  investigación: Gemma elige herramientas Java       (agent-investigator)
              └──▶ Argos :8083  auditoría: reglas deterministas + Gemma (redacta)  (agent-auditor, contrato propio)
              Ollama (gemma4:e2b) :11435
```

**Historia y decisiones.** La medición ([`evaluacion/`](evaluacion/README.md)) comparó este equipo de tres servicios con una
variante que integraba Lumen y Nexo en Core (rama `evolucion/monolito-a2a`): con las mismas evidencias dio los mismos resultados y
la misma latencia (el 93 % del tiempo es inferencia de Gemma; las herramientas Java tardan milisegundos). Esta rama conserva el
equipo de agentes independientes y suma lo aprendido: contrato propio de Argos ([`contracts/audit/v1`](contracts/audit/v1/README.md)),
opciones de ejecución (`auditoria`, `fuentes`), tope de tokens de Gemma, comparación de tres niveles y el arnés de evaluación.
La arquitectura original está en `main` y en la etiqueta `arquitectura-3-agentes`.

## ReAct + A2A (dos mecanismos distintos)

* **A2A = comunicación entre agentes independientes.** El coordinador delega la extracción a Lumen, la investigación a Nexo y la auditoría a Argos con mensajes A2A reales; cada tarea tiene su id, su Agent Card y su ciclo de vida.
* **ReAct = acciones internas de un agente** (Decidir → Ejecutar herramienta Java → Observar → Continuar o finalizar). Lo usan el **investigador** (`inspect_domain`, `check_registry`, `query_advisory`) y el **auditor** (`check_contradictions`, `check_source_coverage`, `request_verification`); el **visual** mantiene una extracción estructurada en una sola llamada.
* El motor es `ReactLoop` (sin framework; en `shared-contracts` para Nexo y una copia propia en `agent-auditor`): máximo de pasos (`agent.react.max-steps`: 10 investigador, 6 auditor), corta acciones repetidas y no puede ciclar. Los argumentos de las herramientas son **números de afirmación**, nunca texto libre del modelo (una evidencia hostil no puede dirigir una herramienta). El boletín de alertas (`query_advisory`) se consulta desde la ronda 1 con `investigation.sources=todas` (por defecto); con `basicas` solo cuando el auditor lo pide (compuerta de corroboración, el comportamiento de la arquitectura original).
* Cada paso (objetivo operativo, herramienta, observación, duración, origen `MODEL`/`GUARD`) se publica **en vivo como estado intermedio de la tarea A2A**, el coordinador lo persiste como evento `TOOL_CALL` y la interfaz lo muestra por SSE (etapa 3 y Inspector A2A). No se expone razonamiento privado del modelo.

## Interfaz: Inicio, investigación por etapas y, por caso, Inspector A2A y Comparar

* **Inicio:** presentación breve del equipo (los tres agentes A2A) con su disponibilidad, botón principal «Iniciar investigación» e investigaciones recientes. Cada caso muestra su riesgo cuando ya terminó. Puertos, endpoints y Agent Cards están en el Inspector A2A.
* **Investigación por etapas (única vista del caso):** Evidencia → Extracción → Investigación y auditoría → Resultado, con estados pendiente / en curso / completada y la etapa seleccionada resaltada. Etapa 1: una sola evidencia por investigación (formulario solo mientras no hay ninguna). Etapa 2: evidencia ampliada y elementos extraídos agrupados por categoría (enlaces y solicitudes de credenciales resaltados). Etapa 3 (colaboración A2A completa, incluida la auditoría de Argos y las nuevas rondas): los tres agentes + coordinador, la conversación con separador de ronda y «Hallazgos clave» con la contradicción principal; al seleccionar un agente se ven sus herramientas Java y pasos ReAct (Gemma decidió / Java completó).
* **Conversación entre agentes:** en las etapas 2 y 3 los agentes «hablan» (burbujas con avatar, indicador «escribiendo…» mientras trabajan). Las frases son plantillas deterministas (`visual/dialogue.js`) construidas con los eventos reales; no usan Gemma ni inventan datos. La etapa 5 añade «¿Qué pasó?» con un resumen por agente.
* **Una sola evidencia por investigación (regla de negocio):** el backend rechaza con 409 una segunda evidencia en el mismo caso; para cambiarla se elimina la actual y se sube otra. (`evidence.max-per-case` / `EVIDENCE_MAX_PER_CASE` lo sube solo para los experimentos de evaluación con varias evidencias relacionadas.) El formulario de carga solo aparece mientras el caso no tiene evidencia.
* **Eliminar:** cada evidencia (etapa 1) y cada investigación reciente (Inicio) tienen «Eliminar», con confirmación. API: `DELETE /api/cases/{id}` (caso con evidencias, archivos, hallazgos, tareas A2A, eventos e investigaciones) y `DELETE /api/cases/{id}/evidences/{eid}` (sus hallazgos dejan de ser vigentes). Se rechaza con 409 si hay una investigación en curso.
* **Inspector A2A** (`#/case/<id>/a2a`): cuenta la historia de cada tarea con datos reales: *el coordinador delega → el agente recibe → trabaja → devuelve el resultado*. Muestra la delegación (Coordinador → Agente con los personajes), el ciclo de vida A2A como línea de tiempo (SUBMITTED → WORKING → COMPLETED u otros estados reales), el resultado devuelto, las herramientas Java y el principio «Gemma propone, Java valida y ejecuta» (el origen `MODEL`/`GUARD` se muestra aparte del resultado del control Java: ejecutada, evitada, rechazada o completada por Java), los parámetros enviados, la Agent Card que expone app-core y la trazabilidad (ids con copiar, eventos originales). «Reproducir esta delegación» anima solo eventos reales, en orden, sin volver a llamar a ningún agente. La Agent Card original completa no se copia (vive en otro puerto); se enlaza.
* **Comparar** (`#/case/<id>/compare`): laboratorio con dos experimentos separados que no mezclan resultados. **01 · Equipo de agentes vs. una IA sola** (`POST /api/cases/{id}/solo-analysis` hace UNA llamada a Gemma con la evidencia, sin herramientas, fuentes ni auditoría; `GET` devuelve el último resultado, solo en memoria): dos paneles simétricos con evaluación, duración, auditoría y contadores, bajo una evidencia compartida, y —cuando ambos existen— una tabla «¿Qué cambió entre los enfoques?» sin ganador, que separa *Resultado* de *Capacidades por diseño* y no atribuye al número de agentes lo que pueden explicar las fuentes y herramientas. **02 · ¿Qué cambia entre ejecuciones?**: elige ejecución A y B y muestra fecha, duración, riesgo, hallazgos, herramientas, pasos propuestos por Gemma (`MODEL`), intervenciones de Java (`GUARD`) y repeticiones evitadas; distingue *misma evidencia* (variabilidad del modelo; la configuración no se registra por ejecución) de *evidencias distintas*. Con menos de dos ejecuciones terminadas, el experimento 02 no se muestra. Estados del experimento 01: sin ejecutar, en ejecución, completado, error y datos insuficientes. El experimento 01 no crea investigaciones ni cambia el caso, y se rechaza con 409 si hay una investigación en curso (dos consumidores de CPU falsearían los tiempos). Configuración: `solo-analysis.base-url` / `model-id` / `timeout-seconds` (por defecto `OLLAMA_BASE_URL` y `OLLAMA_MODEL`).
* **Estado real vs vista seleccionada:** se puede revisar una etapa anterior sin alterar la ejecución («Seguir en vivo» vuelve a la etapa real) y **repetir solo la animación** de los eventos ya registrados (no llama al modelo).
* **Navegación del caso en dos niveles:** nivel 1 (siempre) = nombre y estado real del caso + vistas *Recorrido · Inspector A2A · Comparar* (enlaces con `aria-current="page"`); nivel 2 (solo en Recorrido) = etapas *Evidencia · Extracción · Investigación y auditoría · Resultado* (`aria-current="step"`; completada y actual son indicadores distintos). La etapa elegida se conserva al cambiar de vista. Se eliminó la vista «Detalles técnicos»: el Inspector A2A cubre sus partes redundantes.
* Arquitectura del frontend: `visual/model.js` (capa pura eventos → estado y agrupaciones; `cd frontend-build && npm test`, 24 pruebas), `visual/components.js` (componentes compartidos), `visual/diagram.js`, `pages/stagepage.js` (estado y navegación), `pages/stages.js` (las etapas), `pages/casenav.js` (pestañas del caso), `pages/a2apage.js` (Inspector A2A), `pages/comparepage.js` (Comparar). Sin librerías nuevas. Respeta `prefers-reduced-motion`.
* Limitación: el backend no entrega coordenadas de extracción, por eso no se resaltan zonas de la imagen; los elementos extraídos se muestran agrupados junto a la evidencia.

## Qué incluye

| Requisito | Estado |
|---|---|
| Maven multimódulo (`shared-contracts`, `a2a-spring-support`, `agent-visual`, `agent-investigator`, `agent-auditor`, `app-core`, `frontend-build`) | ✅ |
| Spring Boot + Spring AI (Ollama) en los tres agentes, SDK oficial A2A para Java; Core en Quarkus | ✅ (versiones abajo) |
| Gemma multimodal real (imagen → JSON validado por Java) | ✅ verificado con `gemma4:e2b` |
| Argos: Agent Card y servidor A2A independiente con contrato JSON propio; Core: cliente A2A con streaming | ✅ verificado por HTTP real, caída, reconexión y sustitución (`evaluacion/fase-d.md`) |
| Auditor que rechaza una conclusión y coordinador que reinvestiga | ✅ test + e2e real |
| Evidencia contradictoria posterior → contradicción detectada → nueva verificación → "qué cambió y por qué" | ✅ e2e real |
| SQLite + migraciones Flyway versionadas (`V1__init.sql`) | ✅ |
| SSE con identificadores de correlación | ✅ |
| Tailwind compilado localmente, modo claro/oscuro persistente, accesible, responsive | ✅ |
| Reglas de arquitectura (ArchUnit) con pruebas centinela | ✅ |
| Agente caído → error controlado / resultado parcial, sin inventar resultados | ✅ test |

## Versiones y compatibilidad (verificadas en Maven Central, ver `pom.xml`)

| Componente | Versión | Nota |
|---|---|---|
| Java | 21 (`release 21`; probado con JDK 22) | |
| Spring Boot (agentes) | **4.1.1** | los agentes no heredan del pom raíz (que importa el BOM de Quarkus de Core) |
| Quarkus (Core) | **3.28.5** | A2A SDK 0.3.4 está construido contra 3.28.2 |
| Spring AI (`spring-ai-starter-model-ollama`) | **2.0.1** | Gemma por Ollama con `ChatClient`; `think=false` (`disableThinking()`) y tope de tokens (`numPredict`) |
| Spring AI A2A (`spring-ai-a2a-server-autoconfigure`) | **0.3.0** (SDK A2A 0.3.3.Final) | solo implementa `message/send`; el streaming SSE lo aporta `a2a-spring-support` |
| A2A Java SDK (`io.github.a2asdk`) | **0.3.4** en Core, **0.3.3.Final** en los agentes (protocolo A2A 0.3.0) | La línea 1.0.0.Alpha* es pre-release y no se usó |
| SQLite | `quarkus-jdbc-sqlite` 3.0.11 (Quarkiverse) + `hibernate-community-dialects` (gestionado por Quarkus) | |
| Migraciones | Flyway (programático al arrancar) | |
| PDF | Apache PDFBox 3.0.8 | |
| Frontend | Tailwind CSS 3.4.17 (compilado) | sin CDN en ejecución |
| Pruebas | JUnit 5, REST Assured, ArchUnit 1.4.1, AssertJ | |
| Modelo | `gemma4:e2b` (multimodal) vía Ollama 0.40.x | `gemma4:e4b` también sirve (`-Model gemma4:e4b`) |

Decisiones documentadas en [ARCHITECTURE.md](ARCHITECTURE.md#decisiones-y-desviaciones).

## Requisitos

* JDK 21 o superior, Maven 3.9+
* [Ollama](https://ollama.com) con el modelo: `ollama pull gemma4:e2b`
* Node 20+ **solo** si quieres regenerar el CSS (el CSS compilado ya está versionado)
* Windows/PowerShell para los scripts incluidos (hay comandos equivalentes abajo para otros sistemas)

## Instalación y ejecución

```powershell
# 1. Compilar todo (descarga dependencias la primera vez)
mvn -DskipTests package

# 2. Levantar Ollama (CPU, puerto 11435) + Argos (:8083) + Rastro Core (:8080)
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1

# 3. Abrir la interfaz
start http://127.0.0.1:8080
```

`start-all.ps1` arranca su **propia instancia de Ollama en CPU en el puerto 11435** (si no existe) para no interferir
con un Ollama que ya tengas en el 11434. En algunos equipos el backend CUDA de Ollama falla al cargar el modelo
(`CUDA error: device kernel image is invalid`); forzar CPU evita ese problema y hace la demo reproducible. Si tu GPU
funciona, usa `-SkipOllama` y `OLLAMA_BASE_URL=http://127.0.0.1:11434`.

Detener: `powershell -File scripts\stop-all.ps1` (añade `-IncludeOllama` para cerrar también el Ollama del 11435).

<details><summary>Equivalente manual (cualquier SO)</summary>

```bash
OLLAMA_HOST=127.0.0.1:11435 OLLAMA_NUM_GPU=0 OLLAMA_CONTEXT_LENGTH=8192 ollama serve &
export OLLAMA_BASE_URL=http://127.0.0.1:11435 OLLAMA_MODEL=gemma4:e2b
for a in agent-visual agent-investigator agent-auditor; do java -jar $a/target/$a-1.0.0-SNAPSHOT.jar & done   # Spring Boot (8081, 8082, 8083)
java -jar app-core/target/quarkus-app/quarkus-run.jar      # desde la raíz del repo (crea ./data)
```
</details>

También hay un `docker-compose.yml` (no probado: la máquina de desarrollo no tenía Docker).

## Demo reproducible (escenario del DevFest)

Las dos evidencias de ejemplo están en `demo/evidence/` (generadas con `demo/generate_demo_evidence.py`, datos ficticios) y
se ofrecen como botones en la interfaz; pasan por **la misma validación** que una carga real.

1. **Nueva investigación** → título → agrega **"SMS bancario sospechoso"** → **Iniciar investigación**.
2. En la actividad en vivo verás: tarea al agente visual (Gemma lee la captura) → delegación al investigador →
   hallazgos → delegación al auditor → **el auditor rechaza** (la conclusión de riesgo alto descansa en una sola
   categoría de fuente) → **nueva delegación** al investigador con la segunda fuente (boletín de alertas) → el enlace
   pasa de *Sospechoso* a *Refutado* → auditoría aprobada.
3. **Cambio inesperado:** agrega **"Comunicado que afirma ser oficial"** (un aviso alojado en el mismo dominio
   sospechoso que dice que ese enlace es el portal oficial) → **Volver a investigar con la nueva evidencia**.
4. El auditor detecta la **contradicción** (una evidencia afirma que el dominio es oficial; otro hallazgo lo refuta),
   pide una nueva verificación y el panel **"Qué cambió y por qué"** muestra qué hallazgos cambiaron de estado y el
   motivo. La contradicción queda marcada como *resuelta*.

Fuentes autorizadas (controladas y locales, **datos ficticios**): `app-core/src/main/resources/sources/`
(`official-registry.json`, `advisories.json`). Con `investigation.sources=basicas` el boletín solo se consulta cuando el auditor lo pide.

Tiempos con Gemma en CPU (`gemma4:e2b`, sin GPU): ver `evaluacion/` (mediana de la arquitectura original 73 s con 15 inferencias; el tiempo es ≈ 93 % inferencia de Gemma).

## Validación

```powershell
mvn test                                          # 176 pruebas, ~4 min (no necesita Ollama ni servicios levantados)
powershell -File scripts\e2e-demo.ps1             # e2e REAL con Gemma + A2A (requiere start-all.ps1), ~5 min
```

| Módulo | Qué prueban |
|---|---|
| `shared-contracts` | serialización de contratos A2A (fechas, enums, desconocidos) |
| `agent-auditor` | contradicciones, evidencia insuficiente, límite de rondas, **servidor A2A real**, arquitectura, **contrato `audit/v1`** y `ReactLoop` propio |
| `app-core` | `ArchitectureRulesTest` (11 reglas + centinelas), opciones de ejecución, contrato `audit/v1`, validación de archivos y path traversal, SQLite real, REST Assured, SSE, coordinador (rechazo del auditor → reinvestigación, reintentos, agente caído, parciales), gateway A2A contra agentes inexistentes |

Honestidad sobre las pruebas: en `app-core` el coordinador se prueba con un **doble de prueba** del puerto `AgentGateway`
(`ScriptedAgentGateway`, solo en `src/test`) para poder forzar fallos y rondas sin Gemma. **La integración real con
A2A y Gemma se demuestra** con las pruebas de servidor A2A de cada agente (cliente oficial del SDK por HTTP) y con
`scripts\e2e-demo.ps1`. Las pruebas de los agentes sustituyen a Gemma por un puerto falso; la inferencia real solo
se valida en el e2e.

## Configuración

| Variable | Por defecto | Uso |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://127.0.0.1:11435` | Ollama que usan los agentes |
| `OLLAMA_MODEL` | `gemma4:e2b` | modelo multimodal |
| `OLLAMA_TIMEOUT` | `600s` visual / `240s` resto | timeout de inferencia |
| `AGENT_AUDITOR_URL` | `http://127.0.0.1:8083` | descubrimiento A2A del auditor desde Core |
| `INVESTIGATION_AUDIT` | `true` | `false`: solo el investigador, sin auditor (también por ejecución: `POST /investigations?auditoria=false`) |
| `INVESTIGATION_SOURCES` | `todas` | `basicas`: el boletín solo si el auditor lo pide (por ejecución: `?fuentes=basicas`) |
| `EVIDENCE_MAX_PER_CASE` | `1` | más de una evidencia por caso (solo experimentos) |
| `AGENT_PUBLIC_URL` | `http://127.0.0.1:8083` | URL que publica la Agent Card de Argos |
| `SCAM_DB_FILE` | `data/devfest.db` | archivo SQLite |
| `SCAM_EVIDENCE_DIR` | `data/evidence` | evidencias subidas (fuera del directorio público) |

Parámetros de orquestación en `app-core/src/main/resources/application.properties` (`scam.orchestration.*`:
rondas máximas 3, reintentos 2) y límites (`scam.limits.*`: 8 MB por archivo, 20 000 caracteres de texto).

## Seguridad (resumen)

* Tipo real de archivo por **firma binaria** (PNG, JPEG, PDF, texto UTF‑8 sin controles); se ignora extensión y `Content-Type`.
* Límite de tamaño, nombres de archivo **generados por el servidor** (UUID), almacenamiento fuera de la carpeta pública, protección contra *path traversal* (nombre con formato estricto + ruta normalizada).
* Vista previa de evidencias con `Content-Security-Policy: sandbox`, `nosniff`; CSP en toda la app (`script-src 'self'`, sin `eval`; `style-src` admite estilos en línea porque Cytoscape los usa).
* Todo el contenido dinámico se escribe con `textContent` (nunca `innerHTML`): evidencias y respuestas de agentes son contenido no confiable.
* **SSRF / navegación:** el investigador **nunca abre conexiones** a los enlaces analizados; el análisis es léxico y contra fuentes locales. Destinos internos (`localhost`, rangos privados, `169.254.169.254`…) se marcan y jamás se consultan.
* El modelo propone, Java decide: URLs que el modelo "ve" y no están en el texto se descartan; las afirmaciones se derivan de campos validados y reglas; estados, riesgo, fuentes y veredicto **nunca** los fija el modelo; narrativas con dominios inventados se descartan (`SummaryGuard`, `NarrativeGuard`).
* Herramientas con límite de tiempo (3 s), reintentos y rondas acotados (ciclos entre agentes imposibles: máx. 3 rondas), logs sin datos sensibles (`LogSanitizer`).
* No se envía ningún archivo a proveedores externos: Gemma corre localmente.

## Limitaciones conocidas

* Gemma 4 es un modelo "thinking": en CPU eso multiplica la latencia de cada paso. Los tres agentes usan Spring AI con `disableThinking()` y un tope de tokens de salida (`agent.model.max-tokens`: 2048 para la extracción, 400 para el resto; una llamada sin tope llegó a durar 1 h 24 min).
* ReAct: Gemma elige la herramienta, pero **Java sigue decidiendo los estados** (confirmado/refutado/sospechoso, riesgo, veredicto) y completa las verificaciones obligatorias que el modelo omita (pasos marcados `GUARD`). Con `gemma4:e2b` el modelo a veces repite acciones o termina antes de tiempo; el motor lo corta y Java completa. Un modelo mayor (`gemma4:e4b`) debería necesitar menos `GUARD`.
* El auditor "solicita" nuevas verificaciones en su resultado y es el **coordinador** quien las delega al investigador por A2A (no hay llamada A2A auditor→investigador directa).
* Las fuentes autorizadas son locales y ficticias; un dominio que no figura en ellas se declara *no verificable*, nunca "seguro".
* El SDK A2A 0.3.x implementa el protocolo A2A 0.3.0 (pre-1.0); sin autenticación entre servicios (todo en `127.0.0.1`).
* `scripts/*.ps1` son para Windows; `docker-compose.yml` no fue probado.

## Estructura

```
devfest-multiagent/
├── pom.xml                 BOM y versiones
├── shared-contracts/       records JSON de Core (sin framework) y ReactLoop
├── agent-visual/           Lumen: extracción con Gemma multimodal + servidor A2A (:8081)
├── agent-investigator/     Nexo: investigación ReAct con herramientas Java + servidor A2A (:8082)
├── agent-auditor/          Argos: reglas de auditoría + servidor A2A (:8083), con sus propios tipos de contrato
├── app-core/               API REST, SSE, coordinador, cliente A2A, SQLite, frontend (:8080)
├── contracts/audit/v1/     contrato JSON entre Core y Argos (los prueban ambos lados)
├── demo/                   evidencias de ejemplo y el auditor alternativo en Python (prueba de sustitución)
├── evaluacion/             medición: línea base, comparación de tres niveles, independencia de Argos
├── frontend-build/         Tailwind (npm run build)
├── scripts/                start-all, stop-all, e2e-demo
└── docker-compose.yml
```

Regenerar el CSS del frontend (tras editar clases en `app-core/.../resources/META-INF/resources`):
`cd frontend-build && npm install && npm run build` (o `mvn -Pfrontend -pl frontend-build generate-resources`).

## Evolución y evaluación

Ver [`evaluacion/README.md`](evaluacion/README.md). Resumen de las fases, con sus resultados medidos:

| Fase | Qué se hizo | Documento |
|---|---|---|
| A | Línea base de la arquitectura original (etiqueta `arquitectura-3-agentes`) | `evaluacion/linea-base.md` |
| B | Variante con Lumen y Nexo integrados en Core (rama `evolucion/monolito-a2a`): mismos resultados y misma latencia que la original | `evaluacion/fase-b.md` |
| C | Argos con contrato propio y pruebas de contrato en ambos lados | `contracts/audit/v1/README.md` |
| D | Caída, reconexión y sustitución de Argos por un auditor en Python sin recompilar Core | `evaluacion/fase-d.md` |
| E | Gemma sola, investigador e investigador + Argos con las mismas evidencias | `evaluacion/comparacion-fase-e.md` |
