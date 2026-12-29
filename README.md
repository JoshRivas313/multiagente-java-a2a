# Rastro

**¿Te llegó un mensaje sospechoso? Tres agentes de IA lo investigan y te dicen si parece una estafa, y por qué.**

![Java 21](https://img.shields.io/badge/Java-21-007396?logo=openjdk&logoColor=white)
![Spring Boot 4.1.1](https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white)
![Spring AI 2.0.1](https://img.shields.io/badge/Spring%20AI-2.0.1-6DB33F?logo=spring&logoColor=white)
![Licencia MIT](https://img.shields.io/badge/Licencia-MIT-blue)

[Ejemplo](#un-ejemplo) · [Pruébalo](#pruébalo) · [Para desarrolladores](#para-desarrolladores) · [Documentación](#documentación)

![Pantalla de inicio de Rastro](docs/capturas/inicio.png)

## Un ejemplo

Te llega este SMS (es ficticio):

> *"BANCO ANDINO: su cuenta será suspendida. Valide sus datos en bancoandino-validar.com"*

Le tomas una captura, la subes a Rastro y el equipo se pone a trabajar:

| | Agente | Qué hace con tu mensaje |
|---|---|---|
| 🔵 | **Lumen**, el que lee | Encuentra el enlace, el remitente y el pedido de datos |
| 🟢 | **Nexo**, el que investiga | Comprueba que ese dominio no es del banco y que figura en una lista de alertas |
| 🟣 | **Argos**, el que revisa | Verifica que la conclusión tenga pruebas suficientes. Si no, pide investigar más |

**Resultado: riesgo alto**, con los motivos, las fuentes consultadas y qué hacer ahora.

![Resultado de una investigación](docs/capturas/investigacion.png)

Todo ocurre en tu computadora: ningún mensaje se envía a terceros.

## Pruébalo

Necesitas Windows, JDK 21, Maven 3.9 y [Ollama](https://ollama.com).

```powershell
ollama pull gemma4:e2b
mvn package
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
start http://127.0.0.1:8080
```

La aplicación trae dos mensajes de ejemplo listos para probar. ¿Usas Linux o macOS? Los pasos están en [INSTALACION.md](docs/INSTALACION.md).

> **In English:** Rastro is a team of three AI agents that investigates suspicious messages: one reads, one checks the facts and one
> reviews the conclusion. Built with Java 21, Spring Boot, Spring AI and the A2A protocol, running Gemma locally.

---

# Para desarrolladores

[Arquitectura](#cómo-está-construido) · [Decisiones](#decisiones-técnicas) · [Resultados](#resultados-medidos) · [API](#api) · [Documentación](#documentación)

Tres agentes en Spring Boot que se comunican por el protocolo A2A, coordinados por reglas en Java.

## Cómo está construido

```mermaid
flowchart LR
    U["Usuario"] --> C["Core<br/>API, coordinador e interfaz"]
    C -- A2A --> L["Lumen<br/>lee"]
    C -- A2A --> N["Nexo<br/>investiga"]
    C -- A2A --> R["Argos<br/>revisa"]
    C --> D[("SQLite")]
    L --> G["Gemma<br/>en local con Ollama"]
    N --> G
    R --> G
```

Cada agente es un servicio de Spring Boot independiente. **Core** reparte el trabajo, guarda los resultados y muestra el avance en vivo.

| Pieza | Tecnología | Para qué |
|---|---|---|
| Servicios | Java 21, Spring Boot 4.1.1 | Core y los tres agentes, en un proyecto Maven multimódulo |
| Modelo | Gemma (`gemma4:e2b`) con Ollama y Spring AI 2.0.1 | Leer imágenes, elegir herramientas y redactar, todo en tu equipo |
| Entre agentes | Protocolo **A2A** 0.3.0 | Delegar tareas a agentes independientes |
| Dentro del agente | Patrón **ReAct** | Decidir, usar una herramienta, observar y repetir |
| Avance en vivo | **SSE** | Enviar cada novedad al navegador sin que este pregunte |
| Datos | SQLite, Hibernate, Flyway | Guardar casos, hallazgos y la traza completa |
| Interfaz | JavaScript y Tailwind CSS | Mostrar la investigación paso a paso |

El **Inspector A2A** de la aplicación muestra qué se delegó a cada agente, qué hizo y cuánto tardó:

![Inspector A2A](docs/capturas/inspector-a2a.png)

## Decisiones técnicas

| Decisión | Por qué |
|---|---|
| **La IA propone y Java decide** | Un modelo puede inventar. El riesgo y el veredicto salen de reglas en Java |
| **Gemma elige herramientas de una lista cerrada** | Un mensaje malicioso no puede hacer que el agente ejecute otra cosa |
| **El coordinador no usa IA** | Rondas, reintentos y resultados parciales se pueden explicar y repetir |
| **Argos no comparte código con Core** | Se puede reemplazar: se probó con un auditor en Python sin recompilar |
| **Los enlaces nunca se abren** | Se analizan como texto y contra fuentes locales |
| **Tope de tokens en cada llamada** | Sin él, una sola llamada al modelo llegó a durar 1 h 24 min |

El resto está en [ARQUITECTURA.md](docs/ARQUITECTURA.md) y [SEGURIDAD.md](docs/SEGURIDAD.md).

## Resultados medidos

Diez mensajes sintéticos, una ejecución por caso, con Gemma en CPU:

| Enfoque | Tiempo (mediana) | Llamadas al modelo (mediana) |
|---|---|---|
| Gemma sola | 11,5 s | 1 |
| Nexo, sin auditor | 46,9 s | 8 |
| Equipo completo | 69,5 s | 11 |

**El equipo tarda más y no se demostró que acierte más.** Lo que aporta es trazabilidad: qué se comprobó, con qué fuente y qué no se pudo verificar. El método y los datos están en [`evaluacion/`](evaluacion/README.md).

## API

| Endpoint | Para qué |
|---|---|
| `POST /api/cases` | Crear un caso |
| `POST /api/cases/{id}/evidences` | Subir la captura o el PDF |
| `POST /api/cases/{id}/investigations` | Iniciar la investigación |
| `GET /api/cases/{id}/events` | Seguir el avance en vivo |
| `GET /api/cases/{id}/report` | Obtener el resultado |

Con la aplicación en marcha, pruébala en `http://127.0.0.1:8080/swagger-ui.html`.

## Documentación

| Si quieres saber… | Abre |
|---|---|
| Cómo se organiza el código | [ARQUITECTURA.md](docs/ARQUITECTURA.md) |
| Cómo piensa y decide cada agente | [AGENTES.md](docs/AGENTES.md) |
| Qué pasa paso a paso, y si algo falla | [FLUJOS.md](docs/FLUJOS.md) |
| Cómo se diseñó la API: URL, entrada y salida | [MODELADO_API.md](docs/MODELADO_API.md) |
| Todos los endpoints y errores | [API.md](docs/API.md) |
| Qué se guarda y dónde | [BASE_DE_DATOS.md](docs/BASE_DE_DATOS.md) |
| Cómo instalarlo y configurarlo | [INSTALACION.md](docs/INSTALACION.md) |
| Qué protege y qué no | [SEGURIDAD.md](docs/SEGURIDAD.md) |
| Cómo es cada pantalla | [INTERFAZ.md](docs/INTERFAZ.md) |

## Límites

- Es una demo: las fuentes que consulta son locales y ficticias.
- No tiene autenticación; está pensada para usarse en tu propia computadora.
- El `docker-compose.yml` está incluido, pero no se ha probado.

---

**José Hurtado** · [GitHub](https://github.com/JoshRivas313) · Creado para la demo técnica del DevFest Piura · Licencia [MIT](LICENSE)
