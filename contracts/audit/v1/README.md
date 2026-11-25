# Contrato de auditoría `audit/v1`

Es el contrato entre **Rastro Core** (cliente) y **Argos** (agente auditor independiente) para la skill A2A `audit-findings`.
**El contrato es el JSON, no las clases Java**: Core y Argos tienen cada uno sus propios tipos y ninguno depende del código del otro.

| Archivo | Qué es |
|---|---|
| `audit-request.example.json` | Mensaje que Core envía a Argos (una `TextPart` con este JSON). |
| `audit-response.example.json` | Artefacto con el que Argos responde (una `TextPart` con este JSON). |

Los dos archivos son **la fuente de verdad que prueban ambos lados**:

- Argos (`agent-auditor`, `AuditContractTest`): su tipo recoge todos los campos de la petición de ejemplo, y todo lo que él emite figura en el ejemplo de respuesta.
- Core (`app-core`, `AuditContractTest`): su tipo recoge todos los campos de la respuesta de ejemplo, y lo que envía figura en el ejemplo de petición.

Si cualquiera de los dos cambia un campo sin actualizar el ejemplo, su prueba falla.

## Reglas

- **Lector tolerante:** ambos lados ignoran campos desconocidos y tratan los ausentes como nulos. Así un Argos más nuevo puede agregar campos sin obligar a recompilar Core.
- **Campos nulos se omiten** al serializar.
- **Cambios compatibles** (agregar campos opcionales, p. ej. `auditor`): se documentan aquí y no cambian la versión.
- **Cambios incompatibles** (renombrar o quitar campos, cambiar significados): nueva carpeta `v2` y una skill/versión nueva en la Agent Card.
- La Agent Card de Argos publica su versión (`version`) y la skill `audit-findings` con una referencia a este contrato.

## Campos principales

- Petición: `caseId`, `round`, `maxRounds`, `findings[]` (hallazgos vigentes con estado, riesgo, fuentes y verificaciones) y `claims[]` (afirmaciones extraídas de las evidencias).
- Respuesta: `verdict` (`ACCEPTED`, `NEEDS_MORE_EVIDENCE`, `INCONCLUSIVE`), `overallRisk`, `contradictions[]`, `verificationRequests[]` (qué verificación adicional pide y con qué fuentes), `assessment`, `limitations[]` y `auditor` (identidad y versión de Argos y de su política de auditoría).

Los datos de los ejemplos son ficticios (fuentes locales de demostración).
