# Flujos

Qué ocurre desde que se sube una evidencia hasta que se entrega el informe.

## Contenido

- [Una investigación completa](#una-investigación-completa)
- [Transporte](#transporte)
- [Opciones de ejecución](#opciones-de-ejecución)
- [Qué decide el coordinador](#qué-decide-el-coordinador)
- [Estados finales](#estados-finales)
- [Si falla un agente](#si-falla-un-agente)
- [Eventos en vivo](#eventos-en-vivo)

## Una investigación completa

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

## Transporte

Las tres delegaciones son A2A reales (evento `A2A_DELEGATION`, ids de tarea y de contexto A2A) y
el Inspector A2A muestra las tres. El campo `transport` de los eventos y de `/api/agents` se conserva: la variante integrada
(etiqueta `monolito-a2a`) registraba `LOCAL_CALL` para las llamadas internas, y las ejecuciones de esa versión se siguen
mostrando correctamente. Las anteriores a esa evolución no registran el transporte y se tratan como A2A.

## Opciones de ejecución

`auditoria=false` ejecuta solo Lumen y Nexo (resultado `COMPLETED` que declara «sin auditoría
independiente»); `fuentes=todas|basicas` decide si el boletín de alertas se consulta desde la ronda 1 o solo si el auditor lo pide.

## Qué decide el coordinador

El coordinador es **lógica Java determinista** (`InvestigationCoordinatorImpl`): decide delegaciones, límites de rondas,
reintentos (auditor no disponible: 1 + 2 intentos con *backoff*), resultados parciales y estado final. No usa el modelo.

## Estados finales

| Estado | Significado |
|---|---|
| `COMPLETED` | Todo terminó como se esperaba |
| `PARTIAL` | Falló algún agente, pero hay hallazgos |
| `FAILED` | No se obtuvo ningún hallazgo |

Nunca se rellena un resultado que un agente no produjo.

## Si falla un agente

| Falla | Qué ocurre |
|---|---|
| Lumen no lee la evidencia | No hay afirmaciones que verificar: `FAILED` |
| Nexo no responde | Se conservan los hallazgos anteriores, si existen |
| Argos no responde | `PARTIAL`: hay hallazgos, pero se declara que nadie los auditó |
| Se reinicia Core | `InterruptedRunRecovery` cierra como `FAILED` lo que quedó en curso |

Un agente caído se intenta hasta 3 veces, con una espera creciente entre intentos.

## Eventos en vivo

`GET /api/cases/{id}/events` (SSE). El primer elemento (`HEARTBEAT: connected`) se emite **después** de suscribirse al flujo vivo, así
el cliente no puede perder eventos. El cliente consulta además `/events/history` y deduplica por `id`.
Cada evento lleva `correlationId` (`{investigación}#r{ronda}-{investigate|audit}` o `#extract-{evidencia}`), también enviado
como metadato del mensaje A2A y del artefacto.

---

[Volver al README](../README.md)
