# Instalación

Cómo ejecutar Rastro, probar la demo y configurarlo.

## Contenido

- [Requisitos](#requisitos)
- [Compilar y ejecutar](#compilar-y-ejecutar)
- [Docker](#docker)
- [Probar la demo](#probar-la-demo)
- [Configuración](#configuración)
- [Regenerar los estilos](#regenerar-los-estilos)

## Requisitos

* JDK 21 o superior, Maven 3.9+
* [Ollama](https://ollama.com) con el modelo: `ollama pull gemma4:e2b`
* Node 20+ **solo** si quieres regenerar el CSS (el CSS compilado ya está versionado)
* Windows/PowerShell para los scripts incluidos (hay comandos equivalentes abajo para otros sistemas)

## Compilar y ejecutar

```powershell
# 1. Compilar todo (descarga dependencias la primera vez)
mvn package

# 2. Levantar Ollama (CPU, puerto 11435), los tres agentes y Core
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1

# 3. Abrir la interfaz
start http://127.0.0.1:8080
```

`start-all.ps1` arranca su **propia instancia de Ollama en CPU en el puerto 11435** (si no existe) para no interferir
con un Ollama que ya tengas en el 11434. En algunos equipos el backend CUDA de Ollama falla al cargar el modelo
(`CUDA error: device kernel image is invalid`); forzar CPU evita ese problema y hace la demo reproducible. Si tu GPU
funciona, usa `-SkipOllama` y `OLLAMA_BASE_URL=http://127.0.0.1:11434`.

Detener: `powershell -File scripts\stop-all.ps1` (añade `-IncludeOllama` para cerrar también el Ollama del 11435).

### Linux y macOS

```bash
OLLAMA_HOST=127.0.0.1:11435 OLLAMA_NUM_GPU=0 OLLAMA_CONTEXT_LENGTH=8192 ollama serve &
export OLLAMA_BASE_URL=http://127.0.0.1:11435 OLLAMA_MODEL=gemma4:e2b
for a in agent-visual agent-investigator agent-auditor; do java -jar $a/target/$a-1.0.0-SNAPSHOT.jar & done   # Spring Boot (8081, 8082, 8083)
java -jar app-core/target/app-core-1.0.0-SNAPSHOT.jar      # desde la raíz del repo (crea ./data)
```

## Docker

Hay un `docker-compose.yml` con Ollama y los cuatro servicios. **No se ha probado.** Primero compila con `mvn package`, luego ejecuta `docker compose up -d` y descarga el modelo con `docker compose exec ollama ollama pull gemma4:e2b`.

## Probar la demo

La interfaz trae dos evidencias ficticias que pasan por la misma validación que una carga real.

1. Crea una investigación y agrega **SMS bancario sospechoso**.
2. Inicia y observa a los tres agentes en vivo.
3. Revisa el resultado y abre el **Inspector A2A** para ver cada delegación.

Para ver a Argos rechazar una conclusión y pedir otra ronda, arranca los servicios con las fuentes básicas:

```powershell
$env:INVESTIGATION_SOURCES = 'basicas'
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
```

Con todo en marcha, `scripts\e2e-demo.ps1` recorre el escenario completo contra Gemma y avisa si algo no ocurre.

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

## Regenerar los estilos

El CSS compilado ya está en el repositorio. Solo si cambias clases de Tailwind:

```bash
cd frontend-build && npm install && npm run build
```

---

[Volver al README](../README.md)
