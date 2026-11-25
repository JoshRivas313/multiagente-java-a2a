# Fase D: independencia de Argos

Caso `R5` con `fuentes=basicas` (el auditor pide corroboración). Sin reiniciar ni recompilar Rastro Core durante los cinco escenarios.

| Escenario | Estado | Veredicto | Rondas | Riesgo | Tiempo | Auditor informado | Auditor según Core | Errores registrados |
|---|---|---|---|---|---|---|---|---|
| 1 normal (Argos) | COMPLETED | ACCEPTED | 2 | MEDIUM | 75.8 s | argos 1.0.0 · audit-policy/2026.11 | disponible (Agente auditor) | 0 |
| 2 caida (sin Argos) | PARTIAL | — | 1 | MEDIUM | 30.6 s | — | no disponible (auditor-agent) | 4 |
| 3 reconexion (Argos de nuevo) | COMPLETED | ACCEPTED | 2 | MEDIUM | 71.4 s | argos 1.0.0 · audit-policy/2026.11 | disponible (Agente auditor) | 0 |
| 4 sustitucion (auditor alternativo en Python) | COMPLETED | ACCEPTED | 1 | MEDIUM | 26.5 s | auditor-alternativo 0.1.0 (python) · politica simple/1 | disponible (Auditor alternativo (Python)) | 0 |
| 5 regreso (Argos) | COMPLETED | ACCEPTED | 2 | MEDIUM | 71.2 s | argos 1.0.0 · audit-policy/2026.11 | disponible (Agente auditor) | 0 |

## Agent Cards

- **argos**: {"version": "1.0.0", "skills": ["audit-findings"], "protocolo": "0.3.0", "segundos_en_estar_listo": 4.0}
- **alternativo**: {"nombre": "Auditor alternativo (Python)", "version": "0.1.0", "skills": ["audit-findings"], "protocolo": "0.3.0", "segundos_en_estar_listo": 0.5}

## Core

- Al empezar: `26356|2026-11-24T20:12:15.0084833-05:00` · jar `dbbbce01cf357267`
- Al terminar: `26356|2026-11-24T20:12:15.0084833-05:00` · jar `dbbbce01cf357267`
- **Mismo proceso y mismo jar (sin reiniciar ni recompilar): sí**

## Notas por escenario

- **1 normal (Argos)**: Argos A2A en linea.
- **2 caida (sin Argos)**: Argos detenido: Core reintenta y declara el resultado parcial. Primer error: «El agente auditor-agent no esta disponible (intento 1 de 3).».
- **3 reconexion (Argos de nuevo)**: Argos tardo 4.0 s en publicar su Agent Card; Core no se reinicio.
- **4 sustitucion (auditor alternativo en Python)**: Otro lenguaje, sin codigo compartido, mismo puerto y mismo contrato; Core sin recompilar.
- **5 regreso (Argos)**: Se restituye Argos.
