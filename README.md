# Rastro — investigación de estafas digitales con agentes A2A y Gemma

Sistema multiagente en **Java 21 + Quarkus** para la demo técnica del DevFest Piura. Una persona sube una
captura, un PDF o el texto de un mensaje sospechoso; **tres agentes independientes** (visual, investigador, auditor)
colaboran mediante el **protocolo A2A real**, **Gemma** (local, vía Ollama) interpreta las evidencias y una interfaz web
permite **observar y verificar** cada paso: delegaciones A2A, estados de tareas, hallazgos, contradicciones, fuentes y
limitaciones.

> No es un chatbot ni una simulación: todo lo que ves (eventos, hallazgos, contradicciones, cambios entre
> investigaciones) lo produce el flujo ejecutado y queda persistido en SQLite.

```
Usuario ─▶ Frontend (HTML/JS/Tailwind) ─▶ app-core (API REST + SSE + Coordinador)
                                              │  A2A (JSON-RPC + SSE, Agent Cards)
                 ┌────────────────────────────┼────────────────────────────┐
          agent-visual :8081          agent-investigator :8082        agent-auditor :8083
          Gemma multimodal            herramientas Java +              reglas deterministas +
          (extrae texto/URLs)         fuentes autorizadas              Gemma (redacta)
                 └──────────────── Ollama (gemma4:e2b) :11435 ───────────────┘
```

## ReAct + A2A (dos mecanismos distintos)

* **A2A = comunicación entre agentes.** El coordinador delega tareas al visual, al investigador y al auditor con mensajes A2A reales.
* **ReAct = acciones internas de un agente** (Decidir → Ejecutar herramienta Java → Observar → Continuar o finalizar). Lo usan el **investigador** (`inspect_domain`, `check_registry`, `query_advisory`) y el **auditor** (`check_contradictions`, `check_source_coverage`, `request_verification`); el **visual** mantiene una extracción estructurada en una sola llamada.
* El motor es `shared-contracts/.../react/ReactLoop.java` (sin framework): máximo de pasos (`agent.react.max-steps`: 10 investigador, 6 auditor), corta acciones repetidas y no puede ciclar. Los argumentos de las herramientas son **números de afirmación**, nunca texto libre del modelo (una evidencia hostil no puede dirigir una herramienta). La segunda fuente (`query_advisory`) solo se autoriza cuando el auditor la pide.
* Cada paso (objetivo operativo, herramienta, observación, duración, origen `MODEL`/`GUARD`) se publica **en vivo como estado intermedio de la tarea A2A**, el coordinador lo persiste como evento `TOOL_CALL` y la interfaz lo muestra por SSE (etapa 3 y Inspector A2A). No se expone razonamiento privado del modelo.

## Interfaz: Inicio, investigación por etapas y, por caso, Inspector A2A y Comparar

* **Inicio:** presentación breve de los tres agentes con su disponibilidad, botón principal «Iniciar investigación» e investigaciones recientes. Cada caso muestra su riesgo cuando ya terminó. Puertos, endpoints y Agent Cards están en el Inspector A2A.
* **Investigación por etapas (única vista del caso):** Evidencia → Visual → A2A → Resultado, con estados pendiente / en curso / completada y la etapa seleccionada resaltada. Etapa 1: una sola evidencia por investigación (formulario solo mientras no hay ninguna). Etapa 2: evidencia ampliada y elementos extraídos agrupados por categoría (enlaces y solicitudes de credenciales resaltados). Etapa 3 (colaboración A2A completa, incluida la auditoría de Argos y las nuevas rondas): los tres agentes + coordinador, la conversación con separador de ronda y «Hallazgos clave» con la contradicción principal; al seleccionar un agente se ven sus herramientas Java y pasos ReAct (Gemma decidió / Java completó).
* **Conversación entre agentes:** en las etapas 2 y 3 los agentes «hablan» (burbujas con avatar, indicador «escribiendo…» mientras trabajan). Las frases son plantillas deterministas (`visual/dialogue.js`) construidas con los eventos reales; no usan Gemma ni inventan datos. La etapa 5 añade «¿Qué pasó?» con un resumen por agente.
* **Una sola evidencia por investigación (regla de negocio):** el backend rechaza con 409 una segunda evidencia en el mismo caso; para cambiarla se elimina la actual y se sube otra. El formulario de carga solo aparece mientras el caso no tiene evidencia.
* **Eliminar:** cada evidencia (etapa 1) y cada investigación reciente (Inicio) tienen «Eliminar», con confirmación. API: `DELETE /api/cases/{id}` (caso con evidencias, archivos, hallazgos, tareas A2A, eventos e investigaciones) y `DELETE /api/cases/{id}/evidences/{eid}` (sus hallazgos dejan de ser vigentes). Se rechaza con 409 si hay una investigación en curso.
* **Inspector A2A** (`#/case/<id>/a2a`): cuenta la historia de cada tarea con datos reales: *el coordinador delega → el agente recibe → trabaja → devuelve el resultado*. Muestra la delegación (Coordinador → Agente con los personajes), el ciclo de vida A2A como línea de tiempo (SUBMITTED → WORKING → COMPLETED u otros estados reales), el resultado devuelto, las herramientas Java y el principio «Gemma propone, Java valida y ejecuta» (el origen `MODEL`/`GUARD` se muestra aparte del resultado del control Java: ejecutada, evitada, rechazada o completada por Java), los parámetros enviados, la Agent Card que expone app-core y la trazabilidad (ids con copiar, eventos originales). «Reproducir esta delegación» anima solo eventos reales, en orden, sin volver a llamar a ningún agente. La Agent Card original completa no se copia (vive en otro puerto); se enlaza.
* **Comparar** (`#/case/<id>/compare`): laboratorio con dos experimentos separados que no mezclan resultados. **01 · Equipo de agentes vs. una IA sola** (`POST /api/cases/{id}/solo-analysis` hace UNA llamada a Gemma con la evidencia, sin herramientas, fuentes ni auditoría; `GET` devuelve el último resultado, solo en memoria): dos paneles simétricos con evaluación, duración, auditoría y contadores, bajo una evidencia compartida, y —cuando ambos existen— una tabla «¿Qué cambió entre los enfoques?» sin ganador, que separa *Resultado* de *Capacidades por diseño* y no atribuye al número de agentes lo que pueden explicar las fuentes y herramientas. **02 · ¿Qué cambia entre ejecuciones?**: elige ejecución A y B y muestra fecha, duración, riesgo, hallazgos, herramientas, pasos propuestos por Gemma (`MODEL`), intervenciones de Java (`GUARD`) y repeticiones evitadas; distingue *misma evidencia* (variabilidad del modelo; la configuración no se registra por ejecución) de *evidencias distintas*. Con menos de dos ejecuciones terminadas, el experimento 02 no se muestra. Estados del experimento 01: sin ejecutar, en ejecución, completado, error y datos insuficientes. El experimento 01 no crea investigaciones ni cambia el caso, y se rechaza con 409 si hay una investigación en curso (dos consumidores de CPU falsearían los tiempos). Configuración: `solo-analysis.base-url` / `model-id` / `timeout-seconds` (por defecto `OLLAMA_BASE_URL` y `OLLAMA_MODEL`).
* **Estado real vs vista seleccionada:** se puede revisar una etapa anterior sin alterar la ejecución («Seguir en vivo» vuelve a la etapa real) y **repetir solo la animación** de los eventos ya registrados (no llama al modelo).
* **Navegación del caso en dos niveles:** nivel 1 (siempre) = nombre y estado real del caso + vistas *Recorrido · Inspector A2A · Comparar* (enlaces con `aria-current="page"`); nivel 2 (solo en Recorrido) = etapas *Evidencia · Análisis visual · Colaboración A2A · Resultado* (`aria-current="step"`; completada y actual son indicadores distintos). La etapa elegida se conserva al cambiar de vista. Se eliminó la vista «Detalles técnicos»: el Inspector A2A cubre sus partes redundantes.
* Arquitectura del frontend: `visual/model.js` (capa pura eventos → estado y agrupaciones; `cd frontend-build && npm test`, 24 pruebas), `visual/components.js` (componentes compartidos), `visual/diagram.js`, `pages/stagepage.js` (estado y navegación), `pages/stages.js` (las etapas), `pages/casenav.js` (pestañas del caso), `pages/a2apage.js` (Inspector A2A), `pages/comparepage.js` (Comparar). Sin librerías nuevas. Respeta `prefers-reduced-motion`.
* Limitación: el backend no entrega coordenadas de extracción, por eso no se resaltan zonas de la imagen; los elementos extraídos se muestran agrupados junto a la evidencia.

## Qué incluye

| Requisito | Estado |
|---|---|
| Maven multimódulo (`shared-contracts`, `app-core`, 3 agentes, `frontend-build`) | ✅ |
| Quarkus + LangChain4j (Ollama) + SDK oficial A2A para Java | ✅ (versiones abajo) |
| Gemma multimodal real (imagen → JSON validado por Java) | ✅ verificado con `gemma4:e2b` |
| Agent Cards, servidores A2A independientes, cliente A2A con streaming | ✅ verificado por HTTP real |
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
| Quarkus (plataforma) | **3.28.5** | A2A SDK 0.3.4 está construido contra 3.28.2 |
| Quarkus LangChain4j (`quarkus-langchain4j-ollama`) | **1.8.4** (LangChain4j 1.12.2) | publicado contra Quarkus 3.27.2; funciona en 3.28.5 (verificado compilando, probando y ejecutando) |
| A2A Java SDK (`io.github.a2asdk`) | **0.3.4** (protocolo A2A 0.3.0) | La línea 1.0.0.Alpha* es pre-release y no se usó |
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

# 2. Levantar Ollama (CPU, puerto 11435) + 3 agentes + app-core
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
java -jar agent-visual/target/quarkus-app/quarkus-run.jar &
java -jar agent-investigator/target/quarkus-app/quarkus-run.jar &
java -jar agent-auditor/target/quarkus-app/quarkus-run.jar &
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

Fuentes autorizadas (controladas y locales, **datos ficticios**): `agent-investigator/src/main/resources/sources/`
(`official-registry.json`, `advisories.json`). La segunda fuente solo se consulta cuando el auditor la pide.

Tiempos con Gemma en CPU (`gemma4:e2b`, 28 GB RAM, sin GPU): extracción de la imagen ≈ 30–45 s; investigador y auditor
≈ 20–40 s por ronda (redacción con Gemma). Medido con `scripts\e2e-demo.ps1`: primer caso ≈ 3 min (187 s), segundo ≈ 3,5 min (203 s).

## Validación

```powershell
mvn test                                          # 176 pruebas, ~4 min (no necesita Ollama ni servicios levantados)
powershell -File scripts\e2e-demo.ps1             # e2e REAL con Gemma + A2A (requiere start-all.ps1), ~5 min
```

| Módulo | Qué prueban |
|---|---|
| `shared-contracts` | serialización de contratos A2A (fechas, enums, desconocidos) |
| `agent-visual` | validación Java de la salida del modelo (URLs inventadas, afirmaciones), reintentos, **servidor A2A real** (Agent Card, `FilePart`, fallos), arquitectura |
| `agent-investigator` | análisis de dominios, SSRF, política de hallazgos, herramientas con timeout, **servidor A2A real**, guardia de narrativa, arquitectura |
| `agent-auditor` | contradicciones, evidencia insuficiente, límite de rondas, **servidor A2A real**, arquitectura |
| `app-core` | `ArchitectureRulesTest` (11 reglas + centinelas), validación de archivos y path traversal, SQLite real, REST Assured, SSE, coordinador (rechazo del auditor → reinvestigación, reintentos, agente caído, parciales), gateway A2A contra agentes inexistentes |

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
| `AGENT_VISUAL_URL` / `AGENT_INVESTIGATOR_URL` / `AGENT_AUDITOR_URL` | `http://127.0.0.1:808{1,2,3}` | descubrimiento A2A desde app-core |
| `AGENT_PUBLIC_URL` | `http://127.0.0.1:808x` | URL que publica cada Agent Card |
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

* Gemma 4 es un modelo "thinking" y la extensión `quarkus-langchain4j-ollama` 1.8.4 no expone `think: false`. Se resolvió para el planificador ReAct y las narrativas construyendo `OllamaChatModel` (langchain4j-ollama) con `think(false)`; **el agente visual (imagen) todavía usa la extensión** y sigue pensando (≈ +15 s).
* ReAct: Gemma elige la herramienta, pero **Java sigue decidiendo los estados** (confirmado/refutado/sospechoso, riesgo, veredicto) y completa las verificaciones obligatorias que el modelo omita (pasos marcados `GUARD`). Con `gemma4:e2b` el modelo a veces repite acciones o termina antes de tiempo; el motor lo corta y Java completa. Un modelo mayor (`gemma4:e4b`) debería necesitar menos `GUARD`.
* El auditor "solicita" nuevas verificaciones en su resultado y es el **coordinador** quien las delega al investigador por A2A (no hay llamada A2A auditor→investigador directa).
* Las fuentes autorizadas son locales y ficticias; un dominio que no figura en ellas se declara *no verificable*, nunca "seguro".
* El SDK A2A 0.3.x implementa el protocolo A2A 0.3.0 (pre-1.0); sin autenticación entre servicios (todo en `127.0.0.1`).
* `scripts/*.ps1` son para Windows; `docker-compose.yml` no fue probado.

## Estructura

```
devfest-multiagent/
├── pom.xml                 BOM y versiones
├── shared-contracts/       records JSON compartidos (sin framework)
├── agent-visual/           Gemma multimodal + servidor A2A (:8081)
├── agent-investigator/     herramientas + fuentes + servidor A2A (:8082)
├── agent-auditor/          reglas de auditoría + servidor A2A (:8083)
├── app-core/               API REST, SSE, coordinador A2A, SQLite, frontend estático (:8080)
├── frontend-build/         Tailwind + copia de Cytoscape (npm run build)
├── demo/                   evidencias de ejemplo y su generador
├── scripts/                start-all, stop-all, e2e-demo
└── docker-compose.yml
```

Regenerar el CSS/vendor del frontend (tras editar clases en `app-core/.../resources/META-INF/resources`):
`cd frontend-build && npm install && npm run build` (o `mvn -Pfrontend -pl frontend-build generate-resources`).
