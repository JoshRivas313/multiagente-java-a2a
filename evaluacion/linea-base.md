# Medición de Rastro

Generado con `evaluacion/run_cases.py` sobre las evidencias de `evaluacion/referencias.json` (escenarios sintéticos contra fuentes locales de demostración). Los tiempos son de una sola ejecución por caso, en CPU con un único Ollama; **no son estadísticamente concluyentes** y el conteo de inferencias lee `logs/ollama.out.log`.

### 3 agentes A2A (arquitectura original)

| Ref | Estado | Riesgo | Tiempo | Inferencias | Tiempo en el modelo | Herramientas | Hallazgos | Sin verificar | Fuentes | Rondas | Auditoría |
|---|---|---|---|---|---|---|---|---|---|---|---|
| R1 | COMPLETED | HIGH | 91.8 s | 15 | 84.7 s | 15 (10 Gemma / 5 Java / 3 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R2 | COMPLETED | HIGH | 148.6 s | 24 | 144.0 s | 28 (19 Gemma / 9 Java / 3 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R3 | COMPLETED | MEDIUM | 51.0 s | 10 | 48.2 s | 8 (7 Gemma / 1 Java / 2 evitadas) | 4 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |
| R4 | COMPLETED | HIGH | 75.3 s | 15 | 70.1 s | 15 (10 Gemma / 5 Java / 3 evitadas) | 4 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R5 | COMPLETED | MEDIUM | 75.5 s | 15 | 69.2 s | 13 (10 Gemma / 3 Java / 2 evitadas) | 3 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R6 | COMPLETED | UNKNOWN | 71.2 s | 15 | 64.7 s | 14 (10 Gemma / 4 Java / 3 evitadas) | 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R7 | COMPLETED | MEDIUM | 47.0 s | 9 | 40.5 s | 7 (6 Gemma / 1 Java / 1 evitadas) | 3 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |
| R8 | COMPLETED | MEDIUM | 34.6 s | 7 | 30.5 s | 5 (4 Gemma / 1 Java / 2 evitadas) | 2 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |

Mediana de tiempo: **73.2 s** (mín. 34.6, máx. 148.6). Mediana de inferencias: **15**.
Tiempo en el modelo: **93 %** del tiempo total (suma de las llamadas a Ollama sobre la suma de tiempos).

### Gemma sola

| Ref | Estado | Riesgo | Tiempo | Inferencias | Tiempo en el modelo | Herramientas | Hallazgos | Sin verificar | Fuentes | Rondas | Auditoría |
|---|---|---|---|---|---|---|---|---|---|---|---|
| R1 | COMPLETED | HIGH | 29.5 s | 1 | 27.5 s | 0 | 0 | — | ninguna | — | — |
| R2 | COMPLETED | MEDIUM | 27.3 s | 1 | 25.2 s | 0 | 0 | — | ninguna | — | — |
| R3 | COMPLETED | MEDIUM | 13.4 s | 1 | 11.3 s | 0 | 0 | — | ninguna | — | — |
| R4 | COMPLETED | HIGH | 11.6 s | 1 | 9.5 s | 0 | 0 | — | ninguna | — | — |
| R5 | COMPLETED | HIGH | 11.0 s | 1 | 8.9 s | 0 | 0 | — | ninguna | — | — |
| R6 | COMPLETED | MEDIUM | 13.1 s | 1 | 11.1 s | 0 | 0 | — | ninguna | — | — |
| R7 | COMPLETED | HIGH | 12.5 s | 1 | 10.4 s | 0 | 0 | — | ninguna | — | — |
| R8 | COMPLETED | HIGH | 11.2 s | 1 | 9.1 s | 0 | 0 | — | ninguna | — | — |

Mediana de tiempo: **12.8 s** (mín. 11.0, máx. 29.5). Mediana de inferencias: **1**.
Tiempo en el modelo: **87 %** del tiempo total (suma de las llamadas a Ollama sobre la suma de tiempos).

