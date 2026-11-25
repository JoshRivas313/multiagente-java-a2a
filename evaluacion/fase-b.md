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

### Core integrado + Argos A2A (fuentes basicas = comportamiento original)

| Ref | Estado | Riesgo | Tiempo | Inferencias | Tiempo en el modelo | Herramientas | Hallazgos | Sin verificar | Fuentes | Rondas | Auditoría |
|---|---|---|---|---|---|---|---|---|---|---|---|
| R1 | COMPLETED | HIGH | 76.8 s | 15 | 70.3 s | 15 (10 Gemma / 5 Java / 3 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R2 | COMPLETED | HIGH | 136.9 s | 24 | 129.5 s | 28 (19 Gemma / 9 Java / 3 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R3 | COMPLETED | MEDIUM | 55.0 s | 10 | 49.5 s | 8 (7 Gemma / 1 Java / 2 evitadas) | 4 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |
| R4 | COMPLETED | HIGH | 75.7 s | 15 | 71.6 s | 15 (10 Gemma / 5 Java / 3 evitadas) | 4 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R5 | COMPLETED | MEDIUM | 75.4 s | 15 | 69.0 s | 13 (10 Gemma / 3 Java / 2 evitadas) | 3 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R6 | COMPLETED | UNKNOWN | 71.5 s | 15 | 65.6 s | 14 (10 Gemma / 4 Java / 3 evitadas) | 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 2 | ACCEPTED |
| R7 | COMPLETED | MEDIUM | 42.8 s | 9 | 40.1 s | 7 (6 Gemma / 1 Java / 1 evitadas) | 3 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |
| R8 | COMPLETED | MEDIUM | 34.7 s | 7 | 30.5 s | 5 (4 Gemma / 1 Java / 2 evitadas) | 2 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | ACCEPTED |

Mediana de tiempo: **73.5 s** (mín. 34.7, máx. 136.9). Mediana de inferencias: **15**.
Tiempo en el modelo: **92 %** del tiempo total (suma de las llamadas a Ollama sobre la suma de tiempos).

### Core integrado, sin auditoria (todas las fuentes)

| Ref | Estado | Riesgo | Tiempo | Inferencias | Tiempo en el modelo | Herramientas | Hallazgos | Sin verificar | Fuentes | Rondas | Auditoría |
|---|---|---|---|---|---|---|---|---|---|---|---|
| R1 | COMPLETED | HIGH | 42.8 s | 8 | 39.6 s | 6 (6 Gemma / 0 Java / 1 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R2 | COMPLETED | HIGH | 75.3 s | 12 | 72.1 s | 11 (10 Gemma / 1 Java / 0 evitadas) | 5 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R3 | COMPLETED | MEDIUM | 42.8 s | 7 | 36.2 s | 5 (5 Gemma / 0 Java / 0 evitadas) | 4 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R4 | COMPLETED | HIGH | 47.1 s | 8 | 41.1 s | 6 (6 Gemma / 0 Java / 1 evitadas) | 4 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R5 | COMPLETED | MEDIUM | 30.5 s | 6 | 27.7 s | 4 (4 Gemma / 0 Java / 0 evitadas) | 3 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R6 | COMPLETED | UNKNOWN | 30.5 s | 6 | 27.5 s | 5 (4 Gemma / 1 Java / 1 evitadas) | 2 | 2 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R7 | COMPLETED | MEDIUM | 38.7 s | 7 | 35.2 s | 5 (5 Gemma / 0 Java / 0 evitadas) | 3 | 1 | ADVISORY_FEED, LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |
| R8 | COMPLETED | MEDIUM | 22.4 s | 4 | 18.4 s | 2 (2 Gemma / 0 Java / 1 evitadas) | 2 | 1 | LEXICAL_ANALYSIS, OFFICIAL_REGISTRY | 1 | — |

Mediana de tiempo: **40.8 s** (mín. 22.4, máx. 75.3). Mediana de inferencias: **7**.
Tiempo en el modelo: **90 %** del tiempo total (suma de las llamadas a Ollama sobre la suma de tiempos).

