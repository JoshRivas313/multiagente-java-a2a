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

## Lo más interesante

- **Agentes independientes de verdad:** cada uno es un servicio aparte que se comunica por el protocolo A2A.
- **Trazabilidad:** el Inspector A2A muestra qué delegó el coordinador, qué hizo cada agente y cuánto tardó.
- **Tolerancia a fallos:** si un agente se cae, el resultado queda como parcial y se explica. No se inventa nada.
- **Seguridad:** los archivos se reconocen por su contenido real y los enlaces sospechosos nunca se abren.
- **Decisiones medidas:** comparé el equipo con una sola IA y con una versión sin agentes separados. Los datos están en [`evaluacion/`](evaluacion/README.md).

![Inspector A2A](docs/capturas/inspector-a2a.png)

## Ejecutarlo

Necesitas JDK 21, Maven 3.9 y [Ollama](https://ollama.com). Los scripts son para Windows; en la [guía](docs/GUIA.md) están los comandos para otros sistemas.

```powershell
ollama pull gemma4:e2b
mvn package
powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1
start http://127.0.0.1:8080
```

La pantalla de evidencias trae dos ejemplos ficticios listos para probar.

## API

Documentación interactiva en `http://127.0.0.1:8080/swagger-ui.html`.

| Método | Ruta | Para qué |
|---|---|---|
| `POST` | `/api/cases` | Crear un caso |
| `GET` | `/api/cases?limit=30&offset=0` | Listar casos; el total va en `X-Total-Count` |
| `POST` | `/api/cases/{id}/evidences` | Subir una captura o un PDF |
| `POST` | `/api/cases/{id}/investigations` | Iniciar la investigación (202) |
| `GET` | `/api/cases/{id}/investigations/{investigationId}` | Consultar una investigación |
| `GET` | `/api/cases/{id}/events` | Seguir el progreso en vivo (SSE) |
| `GET` | `/api/cases/{id}/report` | Obtener el informe |

## Límites

- Las fuentes autorizadas son locales y ficticias: es una demo, no un servicio de verificación real.
- No hay autenticación; está pensado para ejecutarse en tu propia computadora.
- `docker-compose.yml` está incluido, pero no se ha probado.

## Más información

- [Guía completa](docs/GUIA.md): interfaz, configuración y detalles
- [Arquitectura](ARCHITECTURE.md): módulos, flujo y decisiones
- [Evaluación](evaluacion/README.md): mediciones y comparaciones

## Autor

**José Hurtado** · [GitHub](https://github.com/JoshRivas313) · Creado para la demo técnica del DevFest Piura.

Licencia [MIT](LICENSE).
