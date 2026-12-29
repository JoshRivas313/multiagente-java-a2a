# Agentes

Qué hace cada agente, cómo decide y qué parte queda en manos de la IA.

## Contenido

- [El equipo](#el-equipo)
- [A2A y ReAct no son lo mismo](#a2a-y-react-no-son-lo-mismo)
- [Herramientas](#herramientas)
- [Límites que pone Java](#límites-que-pone-java)
- [Cómo se decide cada hallazgo](#cómo-se-decide-cada-hallazgo)
- [Cómo audita Argos](#cómo-audita-argos)
- [Reemplazar a Argos](#reemplazar-a-argos)

## El equipo

| Agente | Módulo | Puerto | Skill A2A | Papel de Gemma |
|---|---|---|---|---|
| **Lumen** | `agent-visual` | 8081 | `extract-evidence` | Lee la evidencia y devuelve JSON |
| **Nexo** | `agent-investigator` | 8082 | `investigate-claims` | Elige la siguiente herramienta y resume |
| **Argos** | `agent-auditor` | 8083 | `audit-findings` | Elige la siguiente herramienta y redacta la valoración |

Cada uno publica su Agent Card en `/.well-known/agent-card.json`. Core los descubre por esa tarjeta y muestra su estado en `GET /api/agents`.

## A2A y ReAct no son lo mismo

- **A2A** comunica agentes independientes. Cada delegación es una tarea con identificador y ciclo de vida: `SUBMITTED → WORKING → COMPLETED`.
- **ReAct** ocurre dentro de un agente: decidir, ejecutar una herramienta Java, observar y seguir o terminar.

```
Core ──A2A──▶ Nexo
               ├─ Gemma propone: {objetivo, acción, afirmación}
               ├─ Java valida y ejecuta la herramienta
               └─ cada paso ──A2A en vivo──▶ Core ──SSE──▶ interfaz
```

Lumen no usa ReAct: hace una sola extracción estructurada.

## Herramientas

| Agente | Herramienta | Qué hace |
|---|---|---|
| Nexo | `inspect_domain` | Analiza el dominio como texto, sin conectarse a él |
| Nexo | `check_registry` | Consulta el registro de canales oficiales |
| Nexo | `query_advisory` | Consulta el boletín de alertas |
| Argos | `check_contradictions` | Busca hallazgos que se contradicen |
| Argos | `check_source_coverage` | Revisa si una conclusión se apoya en una sola fuente |
| Argos | `request_verification` | Pide otra verificación |

## Límites que pone Java

- **Lista cerrada de acciones.** El modelo no puede inventar una herramienta.
- **Argumentos numéricos.** Gemma indica el número de una afirmación, nunca texto libre. Una evidencia hostil no puede dirigir una herramienta.
- **Máximo de pasos:** 10 para Nexo y 6 para Argos. Las acciones repetidas se cortan.
- **Verificaciones obligatorias.** Si Gemma omite una, la completa Java. Esos pasos se marcan `GUARD`; los que propuso el modelo, `MODEL`.
- **Sin modelo también funciona.** Si Gemma no responde, el agente sigue solo con los pasos de Java.

## Cómo se decide cada hallazgo

`FindingPolicy` (Nexo) aplica reglas fijas. Para un enlace:

| Situación | Estado | Riesgo |
|---|---|---|
| El dominio está en el registro oficial | `CONFIRMED` | `LOW` |
| Apunta a una dirección interna o reservada | `SUSPICIOUS` | `HIGH` |
| Aparece en el boletín de alertas | `REFUTED` | `HIGH` |
| Se parece a un dominio oficial sin serlo | `SUSPICIOUS` | `HIGH` |
| Usa una IP o caracteres que ocultan el destino | `SUSPICIOUS` | `HIGH` |
| Usa un acortador, un dominio de riesgo o HTTP | `SUSPICIOUS` | `MEDIUM` |
| Ninguna fuente lo cubre | `UNVERIFIABLE` | `UNKNOWN` |

Solo una fuente autorizada puede confirmar o refutar. Los indicadores por sí solos nunca pasan de sospecha.

## Cómo audita Argos

| Veredicto | Cuándo |
|---|---|
| `ACCEPTED` | Las conclusiones están respaldadas |
| `NEEDS_MORE_EVIDENCE` | Una conclusión descansa en una sola categoría de fuente, o ninguna fuente la cubre |
| `INCONCLUSIVE` | Se llegó al límite de rondas o queda una contradicción sin resolver |

Argos no llama a Nexo. Devuelve su pedido y el coordinador lo delega; así no puede haber ciclos entre agentes.

Con `INVESTIGATION_SOURCES=todas` (por defecto) Nexo consulta el boletín desde la primera ronda. Con `basicas` lo consulta solo si Argos lo pide, y se ve mejor la colaboración entre ambos.

## Reemplazar a Argos

Argos no comparte código con Core: los une el contrato [`audit/v1`](../contracts/audit/v1/README.md). Cualquier servicio A2A que lo cumpla puede ocupar su lugar con `AGENT_AUDITOR_URL`. Se comprobó con un auditor en Python, sin recompilar ni reiniciar Core ([`fase-d.md`](../evaluacion/fase-d.md)).

---

[Volver al README](../README.md)
