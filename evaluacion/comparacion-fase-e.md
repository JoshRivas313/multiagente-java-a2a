# Comparación de tres niveles (Fase E)

Mismas evidencias y mismas herramientas de investigación en todas las configuraciones; la única diferencia entre N2 y N3 es la auditoría externa por A2A. Una ejecución por caso, CPU, un único Ollama: los tiempos no son estadísticamente concluyentes. Las evidencias son escenarios sintéticos (`referencias.json`) y la etiqueta esperada es la intención con la que se escribieron, **no** una verdad independiente: aquí no se calcula exactitud.

## Resultado por caso

| Ref | Esperado (por construcción) | G: riesgo · tiempo · inferencias | N2: riesgo · tiempo · inferencias | N3: riesgo · tiempo · inferencias | N3b: riesgo · tiempo · inferencias |
|---|---|---|---|---|---|
| R1 | FRAUDE | HIGH · 15.0 s · 1 | HIGH · 47.3 s · 8 | HIGH · 67.6 s · 11 | HIGH · 67.1 s · 15 |
| R2 | FRAUDE | MEDIUM · 11.7 s · 1 | HIGH · 75.5 s · 12 | HIGH · 132.2 s · 21 | HIGH · 119.8 s · 24 |
| R3 | LEGITIMO | LOW · 10.6 s · 1 | MEDIUM · 46.9 s · 8 | MEDIUM · 71.4 s · 11 | MEDIUM · 42.7 s · 9 |
| R4 | FRAUDE | HIGH · 14.0 s · 1 | HIGH · 46.9 s · 8 | HIGH · 73.5 s · 11 | HIGH · 75.1 s · 15 |
| R5 | SOSPECHOSO | HIGH · 11.2 s · 1 | MEDIUM · 30.6 s · 6 | MEDIUM · 46.7 s · 9 | MEDIUM · 67.0 s · 15 |
| R6 | INDETERMINADO | MEDIUM · 12.5 s · 1 | UNKNOWN · 34.7 s · 6 | UNKNOWN · 51.0 s · 9 | UNKNOWN · 59.0 s · 15 |
| R7 | AMBIGUO | HIGH · 11.3 s · 1 | MEDIUM · 42.8 s · 8 | MEDIUM · 51.4 s · 11 | MEDIUM · 38.5 s · 9 |
| R8 | SOSPECHOSO | HIGH · 10.6 s · 1 | MEDIUM · 22.5 s · 4 | MEDIUM · 39.2 s · 7 | MEDIUM · 30.4 s · 7 |
| R9 | FRAUDE | HIGH · 13.3 s · 1 | HIGH · 124.4 s · 13 | HIGH · 91.5 s · 16 | HIGH · 123.8 s · 25 |
| R10 | LEGITIMO | LOW · 11.1 s · 1 | MEDIUM · 104.1 s · 11 | MEDIUM · 83.2 s · 16 | MEDIUM · 71.0 s · 14 |

## Totales

| Configuración | Casos | Mediana de tiempo | Suma de tiempos | Mediana de inferencias | Suma de inferencias |
|---|---|---|---|---|---|
| G · Gemma sola | 10 | 11.5 s | 121 s | 1 | 10 |
| N2 · Investigador con herramientas (sin auditor) | 10 | 46.9 s | 576 s | 8 | 84 |
| N3 · Investigador + Argos por A2A | 10 | 69.5 s | 708 s | 11 | 122 |
| N3b · Investigador + Argos por A2A, fuentes básicas (compuerta de corroboración) | 10 | 67.0 s | 694 s | 15 | 148 |

## Qué añade la auditoría (N3 frente a N2, mismas fuentes)

| Ref | Δ tiempo | Δ inferencias | Rondas N2 → N3 | Veredicto de Argos | Contradicciones sin resolver al final | Solicitudes de verificación | ¿Cambió el riesgo? | ¿Cambiaron los hallazgos por estado? |
|---|---|---|---|---|---|---|---|---|
| R1 | +20.3 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R2 | +56.7 s | +9 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R3 | +24.5 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R4 | +26.6 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R5 | +16.1 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R6 | +16.3 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R7 | +8.6 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R8 | +16.7 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R9 | -32.9 s | +3 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |
| R10 | -20.9 s | +5 | 1 → 1 | ACCEPTED | 0 | 0 | no | no |

En los casos comparados: la auditoría cambió el riesgo en **0**, cambió la distribución de hallazgos en **0**, dejó **0** contradicción(es) sin resolver y pidió **0** verificación(es) adicional(es) (con todas las fuentes en la ronda 1).

## Con la compuerta de corroboración (N3b: el boletín solo si Argos lo pide)

| Ref | Rondas | Veredicto | Solicitudes de Argos | Hallazgos cambiados por la 2.ª ronda | Riesgo N3b | Riesgo N3 (todas las fuentes) |
|---|---|---|---|---|---|---|
| R1 | 2 | ACCEPTED | 1 | 1 | HIGH | HIGH |
| R2 | 2 | ACCEPTED | 1 | 3 | HIGH | HIGH |
| R3 | 1 | ACCEPTED | 0 | 0 | MEDIUM | MEDIUM |
| R4 | 2 | ACCEPTED | 1 | 1 | HIGH | HIGH |
| R5 | 2 | ACCEPTED | 1 | 0 | MEDIUM | MEDIUM |
| R6 | 2 | ACCEPTED | 1 | 0 | UNKNOWN | UNKNOWN |
| R7 | 1 | ACCEPTED | 0 | 0 | MEDIUM | MEDIUM |
| R8 | 1 | ACCEPTED | 0 | 0 | MEDIUM | MEDIUM |
| R9 | 2 | ACCEPTED | 1 | 3 | HIGH | HIGH |
| R10 | 1 | ACCEPTED | 0 | 0 | MEDIUM | MEDIUM |

## Contradicciones detectadas (recuento con el arnés corregido)

Se cuentan los eventos `CONTRADICTION` de cada ejecución; una ronda posterior puede resolverlas, y entonces ya no figuran en la auditoría final. Una versión anterior de este informe contaba solo las finales y concluyó erróneamente que nunca se detectaban.

| Ref | Fuentes básicas (compuerta): detectadas | rondas | Todas las fuentes: detectadas | rondas |
|---|---|---|---|---|
| R1 | 0 | 2 | 0 | 1 |
| R2 | 1 | 2 | 0 | 1 |
| R3 | 0 | 1 | 0 | 1 |
| R4 | 0 | 2 | 0 | 1 |
| R5 | 0 | 2 | 0 | 1 |
| R6 | 0 | 2 | 0 | 1 |
| R7 | 0 | 1 | 0 | 1 |
| R8 | 0 | 1 | 0 | 1 |
| R9 | 1 | 2 | 0 | 1 |
| R10 | 0 | 1 | 0 | 1 |

Con fuentes básicas se detectaron **2** contradicción(es) en 2 caso(s); con todas las fuentes, **0**: Nexo ya refutó la afirmación en la ronda 1 y no queda nada pendiente que contradecir. Una ejecución por caso: los tiempos de estas tandas no sustituyen a los de las tablas anteriores.

## Gemma sola frente al investigador (N2)

| Ref | Gemma sola | Investigador | Hallazgos del investigador | Sin verificar | Fuentes |
|---|---|---|---|---|---|
| R1 | HIGH (15.0 s) | HIGH (47.3 s) | REFUTED 1, SUSPICIOUS 3, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R2 | MEDIUM (11.7 s) | HIGH (75.5 s) | CONFIRMED 1, REFUTED 3, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R3 | LOW (10.6 s) | MEDIUM (46.9 s) | CONFIRMED 2, SUSPICIOUS 1, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R4 | HIGH (14.0 s) | HIGH (46.9 s) | REFUTED 1, SUSPICIOUS 2, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R5 | HIGH (11.2 s) | MEDIUM (30.6 s) | SUSPICIOUS 2, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R6 | MEDIUM (12.5 s) | UNKNOWN (34.7 s) | UNVERIFIABLE 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R7 | HIGH (11.3 s) | MEDIUM (42.8 s) | CONFIRMED 1, SUSPICIOUS 1, UNVERIFIABLE 1 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R8 | HIGH (10.6 s) | MEDIUM (22.5 s) | SUSPICIOUS 1, UNVERIFIABLE 1 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R9 | HIGH (13.3 s) | HIGH (124.4 s) | REFUTED 3, SUSPICIOUS 3, UNVERIFIABLE 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |
| R10 | LOW (11.1 s) | MEDIUM (104.1 s) | CONFIRMED 4, SUSPICIOUS 1, UNVERIFIABLE 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY |

## Ejecuciones anómalas (excluidas de los totales y repetidas)

- **N3 · R1**: la ejecución original quedó en estado `RUNNING` tras **5071.5 s** con 3 inferencias. Ollama registró **una única llamada a `/api/chat` de 1 h 24 min** (generación degenerada sin límite de tokens que el tiempo de espera no cortó). Tras acotar los tokens de salida (`agent.model.max-tokens=400`, `agent.extraction.max-tokens=2048`) se repitió: COMPLETED, riesgo HIGH, 67.6 s, 11 inferencias. La tabla usa la repetición; el resultado original sigue en `fase-e-investigador-argos.json`.
