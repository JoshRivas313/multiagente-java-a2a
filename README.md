# Rastro

**Tres agentes de IA trabajan en equipo para investigar mensajes sospechosos.**

![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 4.1.1](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white)
![Spring AI 2.0.1](https://img.shields.io/badge/Spring%20AI-2.0.1-6DB33F?logo=spring&logoColor=white)
![Licencia MIT](https://img.shields.io/badge/Licencia-MIT-blue)

Subes una captura, un PDF o el texto de un mensaje y Rastro te dice si parece una estafa, por qué y con qué fuentes lo comprobó.
La IA corre en tu computadora: ningún archivo sale de ella.

![Pantalla de inicio de Rastro](docs/capturas/inicio.png)

> **In English:** Rastro is a team of three AI agents that investigates suspicious messages. One reads the evidence, one checks every
> claim against trusted sources and one audits the result. Built with Java 21, Spring Boot, Spring AI and the A2A protocol, running
> Gemma locally with Ollama. The model proposes, Java code decides.

## Índice

- [Cómo funciona](#cómo-funciona)
- [Stack](#stack)
- [Arquitectura](#arquitectura)
  - [Qué pasa en una investigación](#qué-pasa-en-una-investigación)
- [Decisiones técnicas](#decisiones-técnicas)
- [Resultados medidos](#resultados-medidos)
- [Seguridad](#seguridad)
- [Ejecutarlo](#ejecutarlo)
  - [Variables principales](#variables-principales)
- [API](#api)
- [Límites](#límites)
- [Documentación detallada](#documentación-detallada)
- [Autor](#autor)

## Cómo funciona

| Agente | Qué hace |
|---|---|
| **Lumen** | Lee la evidencia y extrae enlaces, remitentes y afirmaciones |
| **Nexo** | Verifica cada afirmación con herramientas Java y fuentes autorizadas |
| **Argos** | Audita el resultado, busca contradicciones y puede pedir otra ronda |

```
Usuario ─▶ Rastro Core :8080   API REST, eventos en vivo, interfaz y SQLite
              │  protocolo A2A
              ├──▶ Lumen :8081
              ├──▶ Nexo  :8082
              └──▶ Argos :8083
                      └──▶ Gemma, en local con Ollama
```

**Gemma propone y Java decide.** El modelo elige herramientas y redacta, pero nunca fija el riesgo ni el veredicto.

![Resultado de una investigación](docs/capturas/investigacion.png)

![Inspector A2A](docs/capturas/inspector-a2a.png)

## Stack

| Área | Tecnología |
|---|---|
| Lenguaje y build | Java 21, Maven multimódulo |
| Backend | Spring Boot 4.1.1, Spring MVC, eventos en vivo con SSE |
| IA | Spring AI 2.0.1, Ollama, Gemma multimodal (`gemma4:e2b`) |
| Comunicación entre agentes | Protocolo A2A 0.3.0 con el SDK oficial de Java |
| Datos | SQLite, Hibernate y migraciones con Flyway |
| Documentos | Apache PDFBox 3.0.8 |
| Interfaz | JavaScript sin framework, Tailwind CSS compilado |
| Documentación de la API | OpenAPI con springdoc |

## Arquitectura

| Módulo | Responsabilidad |
|---|---|
| `app-core` | API REST, coordinador, cliente A2A, persistencia e interfaz |
| `agent-visual` | Lumen: extracción de la evidencia |
| `agent-investigator` | Nexo: verificación con herramientas Java |
| `agent-auditor` | Argos: auditoría, con sus propios tipos de contrato |
| `a2a-spring-support` | Streaming de A2A para agentes Spring Boot |
| `shared-contracts` | Mensajes que comparten Core, Lumen y Nexo |

`app-core` se organiza por funcionalidad (casos, evidencias, investigaciones e informes) con puertos y adaptadores. El dominio no
depende de Spring, de JPA ni del protocolo A2A.

### Qué pasa en una investigación

```mermaid
sequenceDiagram
    actor U as Usuario
    participant C as Core
    participant L as Lumen
    participant N as Nexo
    participant A as Argos
    U->>C: Sube la evidencia e inicia (202)
    C->>L: Extrae
    L-->>C: Enlaces, remitentes y afirmaciones
    loop Hasta 3 rondas
        C->>N: Verifica
        N-->>C: Hallazgos con sus fuentes
        C->>A: Audita
        A-->>C: Aprobado o pide otra verificación
    end
    C-->>U: Informe con riesgo, motivos y fuentes
```

El usuario ve cada paso en vivo por SSE.

## Decisiones técnicas

| Decisión | Por qué |
|---|---|
| **La IA propone y Java decide** | Un modelo puede inventar. El estado, el riesgo y el veredicto salen de reglas en Java |
| **ReAct con límites** | Gemma elige la herramienta de una lista cerrada. Java corta las repeticiones y completa las verificaciones obligatorias |
| **Argos no comparte código con Core** | Su contrato es un [JSON versionado](contracts/audit/v1/README.md). Se reemplazó por un auditor en Python sin recompilar Core |
| **El coordinador no usa IA** | Rondas, reintentos y resultados parciales son lógica determinista y se pueden explicar |
| **Tope de tokens en cada llamada** | Sin él, una sola llamada al modelo llegó a durar 1 h 24 min |
| **Una única conexión a SQLite** | SQLite admite un solo escritor; así se evitan los bloqueos |
| **Streaming propio de A2A** | El starter de Spring AI solo cubría `message/send`, sin pasos en vivo |

## Resultados medidos

Diez evidencias sintéticas, una ejecución por caso, con Gemma en CPU:

| Enfoque | Tiempo (mediana) | Llamadas al modelo (mediana) |
|---|---|---|
| Gemma sola | 11,5 s | 1 |
| Nexo con herramientas, sin auditor | 46,9 s | 8 |
| Equipo completo | 69,5 s | 11 |

- **El equipo no es más rápido ni se demostró que sea más preciso.** Lo que aporta es trazabilidad: qué fuente se consultó, qué se comprobó y qué no se pudo verificar.
- **Separar los agentes no cuesta tiempo:** la versión integrada en un solo servicio tuvo la misma mediana. En la medición inicial, el 93 % del tiempo se fue en el modelo.

El método, los datos y sus límites están en [`evaluacion/`](evaluacion/README.md).

## Seguridad

- **Archivos:** se reconocen por su firma binaria, con límite de 8 MB, nombre generado por el servidor y protección contra *path traversal*.
- **Enlaces sospechosos:** se analizan como texto; nunca se abre una conexión hacia ellos.
- **Evidencias hostiles:** un texto malicioso no puede elegir los argumentos de una herramienta ni cambiar un veredicto.
- **Navegador:** política CSP con `script-src 'self'`, y el contenido de las evidencias nunca se inserta como HTML.
- **Privacidad:** el modelo corre en local y ninguna evidencia se envía a terceros.

## Ejecutarlo

Necesitas JDK 21, Maven 3.9 y [Ollama](https://ollama.com). Los scripts son para Windows; en [INSTALACION.md](docs/INSTALACION.md) están los comandos para otros sistemas.

```powershell
ollama pull gemma4:e2b
mvn package
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
start http://127.0.0.1:8080
```

La pantalla de evidencias trae dos ejemplos ficticios listos para probar. Para apagar todo: `scripts\stop-all.ps1`.

### Variables principales

| Variable | Por defecto | Uso |
|---|---|---|
| `OLLAMA_BASE_URL` | `http://127.0.0.1:11435` | Servidor de Ollama |
| `OLLAMA_MODEL` | `gemma4:e2b` | Modelo multimodal |
| `INVESTIGATION_AUDIT` | `true` | Activa la auditoría de Argos |
| `INVESTIGATION_SOURCES` | `todas` | `basicas` consulta el boletín solo si Argos lo pide |
| `SCAM_DB_FILE` | `data/devfest.db` | Archivo de SQLite |

El resto está en [INSTALACION.md](docs/INSTALACION.md).

## API

Documentación interactiva en `http://127.0.0.1:8080/swagger-ui.html`.

| Método | Ruta | Para qué |
|---|---|---|
| `POST` | `/api/cases` | Crear un caso |
| `GET` | `/api/cases?limit=30&offset=0` | Listar casos; el total va en `X-Total-Count` |
| `POST` | `/api/cases/{id}/evidences` | Subir una captura o un PDF |
| `POST` | `/api/cases/{id}/evidences/text` | Agregar el texto de un mensaje |
| `POST` | `/api/cases/{id}/investigations` | Iniciar la investigación (202) |
| `GET` | `/api/cases/{id}/investigations/{investigationId}` | Consultar una investigación |
| `GET` | `/api/cases/{id}/events` | Seguir el progreso en vivo (SSE) |
| `GET` | `/api/cases/{id}/report` | Obtener el informe |

```bash
curl -i -X POST http://127.0.0.1:8080/api/cases \
  -H "Content-Type: application/json" \
  -d '{"title":"SMS del banco"}'
```

```
HTTP/1.1 201
Location: /api/cases/b26741f8-136b-4be8-91af-4fb6d66d3e46
```

El diseño, con la entrada y la salida de cada endpoint, está en [MODELADO_API.md](docs/MODELADO_API.md); la referencia rápida, en [API.md](docs/API.md). Los errores comparten un formato: `{"error": "request_error", "message": "..."}`.

## Límites

- Las fuentes autorizadas son locales y ficticias: es una demo, no un servicio de verificación real.
- No hay autenticación; está pensado para ejecutarse en tu propia computadora.
- `docker-compose.yml` está incluido, pero no se ha probado.

## Documentación detallada

| Documento | Qué encuentras |
|---|---|
| [**ARQUITECTURA.md**](docs/ARQUITECTURA.md) | Módulos, capas y reglas. Puertos y adaptadores. Decisiones de diseño y versiones |
| [**AGENTES.md**](docs/AGENTES.md) | Qué hace cada agente y qué herramientas usa. Cómo se decide un hallazgo y un veredicto. Cómo reemplazar a Argos |
| [**FLUJOS.md**](docs/FLUJOS.md) | Una investigación, paso a paso. Qué ocurre si falla un agente. Eventos en vivo |
| [**MODELADO_API.md**](docs/MODELADO_API.md) | De la necesidad al endpoint. URL, entrada y salida de cada uno. Decisiones de diseño |
| [**API.md**](docs/API.md) | Todos los endpoints, con ejemplos. Eventos SSE. Códigos de error |
| [**BASE_DE_DATOS.md**](docs/BASE_DE_DATOS.md) | Tablas y relaciones. Migraciones y archivos |
| [**INSTALACION.md**](docs/INSTALACION.md) | Windows, Linux, macOS y Docker. Demo guiada. Variables de entorno |
| [**SEGURIDAD.md**](docs/SEGURIDAD.md) | Archivos, enlaces y contenido hostil. Lo que no cubre |
| [**INTERFAZ.md**](docs/INTERFAZ.md) | Pantallas y accesibilidad. Organización del código |
| [**Evaluación**](evaluacion/README.md) | Método, mediciones y límites |

## Autor

**José Hurtado** · [GitHub](https://github.com/JoshRivas313) · Creado para la demo técnica del DevFest Piura.

Licencia [MIT](LICENSE).
