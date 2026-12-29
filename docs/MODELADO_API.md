# Modelado de la API

Cómo se diseñó la API: de lo que necesita el usuario a cada URL, con lo que entra y lo que sale. Sigue la [guía de diseño de API web de Microsoft](https://learn.microsoft.com/en-us/azure/architecture/best-practices/api-design). Para usarla en el día a día, la referencia rápida es [API.md](API.md).

## Contenido

- [De la necesidad al recurso](#de-la-necesidad-al-recurso)
- [Mapa de recursos](#mapa-de-recursos)
- [URL base](#url-base)
- [Crear un caso](#1-crear-un-caso)
- [Listar casos](#2-listar-casos)
- [Agregar una evidencia](#3-agregar-una-evidencia)
- [Iniciar una investigación](#4-iniciar-una-investigación)
- [Consultar una investigación](#5-consultar-una-investigación)
- [Seguir el progreso](#6-seguir-el-progreso)
- [Obtener el informe](#7-obtener-el-informe)
- [Ver un hallazgo](#8-ver-un-hallazgo)
- [Eliminar](#9-eliminar)
- [Formato de los errores](#formato-de-los-errores)
- [Decisiones de diseño](#decisiones-de-diseño)
- [Qué cambiaría en una versión 2](#qué-cambiaría-en-una-versión-2)

## De la necesidad al recurso

| El usuario quiere… | Recurso | Endpoint |
|---|---|---|
| Registrar un mensaje sospechoso | Caso | `POST /api/cases` |
| Adjuntar la captura o el texto | Evidencia | `POST /api/cases/{caseId}/evidences` |
| Que el equipo lo investigue | Investigación | `POST /api/cases/{caseId}/investigations` |
| Ver qué está pasando | Evento | `GET /api/cases/{caseId}/events` |
| Saber si es una estafa y por qué | Informe | `GET /api/cases/{caseId}/report` |
| Ver la prueba de una conclusión | Hallazgo | `GET /api/cases/{caseId}/findings/{findingId}` |

## Mapa de recursos

```mermaid
flowchart LR
    caso["/cases"] --> evidencia["/evidences"]
    caso --> investigacion["/investigations"]
    caso --> tarea["/tasks"]
    caso --> evento["/events"]
    caso --> hallazgo["/findings"]
    caso --> informe["/report"]
    caso --> solo["/solo-analysis"]
    agentes["/agents"]
```

El **caso** agrupa todo lo demás: nada existe fuera de un caso, salvo los agentes. Por eso las rutas no pasan de `colección/elemento/colección`, con un identificador al final cuando se consulta un solo elemento.

## URL base

```
http://127.0.0.1:8080/api
```

Los cuerpos son JSON en UTF-8, salvo la subida de archivos. Los ejemplos usan los datos ficticios de la demo.

## 1. Crear un caso

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases` |
| **Endpoint** | `POST /cases` |
| **Para qué** | Abrir un expediente para un mensaje sospechoso |

**Entrada**

| Campo | Tipo | Obligatorio | Regla |
|---|---|---|---|
| `title` | String | Sí | Hasta 120 caracteres |
| `description` | String | No | Hasta 2000 caracteres |

```json
{
  "title": "SMS bancario sospechoso",
  "description": "Llegó hoy por la mañana"
}
```

**Salida: `201 Created`**

```
Location: /api/cases/ffa6d3d2-0e85-4254-8487-d9de483d7383
```

```json
{
  "id": "ffa6d3d2-0e85-4254-8487-d9de483d7383",
  "title": "SMS bancario sospechoso",
  "description": "Llegó hoy por la mañana",
  "status": "OPEN",
  "statusDetail": null,
  "createdAt": "2026-12-16T07:09:38.566Z",
  "updatedAt": "2026-12-16T07:09:38.566Z"
}
```

**Errores:** `400` si falta el título, es muy largo o el JSON está mal escrito.

## 2. Listar casos

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases?limit=30&offset=0` |
| **Endpoint** | `GET /cases` |
| **Para qué** | Mostrar las investigaciones recientes |

**Entrada (query)**

| Parámetro | Tipo | Por defecto | Regla |
|---|---|---|---|
| `limit` | Integer | 30 | De 1 a 100 |
| `offset` | Integer | 0 | Desde 0 |

**Salida: `200 OK`**

```
X-Total-Count: 9
```

Una lista con el mismo formato del caso, de la más reciente a la más antigua. El total va en la cabecera.

**Errores:** `400` si `limit` u `offset` no son válidos.

## 3. Agregar una evidencia

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/evidences` |
| **Endpoint** | `POST /cases/{caseId}/evidences` |
| **Para qué** | Subir la captura o el PDF que se va a analizar |

**Entrada (`multipart/form-data`)**

| Campo | Tipo | Obligatorio | Regla |
|---|---|---|---|
| `file` | Archivo | Sí | PNG, JPEG, PDF o texto, hasta 8 MB |

Para pegar el texto de un mensaje: `POST /cases/{caseId}/evidences/text`

```json
{ "text": "Su cuenta sera suspendida. Valide sus datos en https://bancoandino-validar.com/acceso" }
```

**Salida: `201 Created`**

```
Location: /api/cases/ffa6d3d2-0e85-4254-8487-d9de483d7383/evidences/613b14d9-90cb-462e-9532-2e57de7ed3c8
```

```json
{
  "id": "613b14d9-90cb-462e-9532-2e57de7ed3c8",
  "caseId": "ffa6d3d2-0e85-4254-8487-d9de483d7383",
  "kind": "IMAGE",
  "name": "02-aviso-oficial.png",
  "mimeType": "image/png",
  "sizeBytes": 67364,
  "sha256": "03d81cea123f1212aa33ab46d2ed1aba68572c4aed986254e74d477a71644763",
  "extractionStatus": "PENDING",
  "textPreview": null,
  "addedAt": "2026-12-16T07:11:20.000Z",
  "contentUrl": "/api/cases/ffa6d3d2-0e85-4254-8487-d9de483d7383/evidences/613b14d9-90cb-462e-9532-2e57de7ed3c8/content"
}
```

**Errores:** `400` archivo vacío o dañado, `404` no existe el caso, `409` el caso ya tiene evidencia, `413` supera el límite, `415` tipo no admitido.

## 4. Iniciar una investigación

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/investigations` |
| **Endpoint** | `POST /cases/{caseId}/investigations` |
| **Para qué** | Poner a trabajar a los tres agentes |

**Entrada (query, opcional).** No lleva cuerpo.

| Parámetro | Tipo | Por defecto | Efecto |
|---|---|---|---|
| `auditoria` | Boolean | `true` | Con `false`, Argos no participa |
| `fuentes` | String | `todas` | `basicas` consulta el boletín solo si Argos lo pide |

**Salida: `202 Accepted`**

```
Location: /api/cases/ffa6d3d2-0e85-4254-8487-d9de483d7383/investigations/91d9ef64-5423-4016-94b3-ef7d634fd858
```

```json
{
  "id": "91d9ef64-5423-4016-94b3-ef7d634fd858",
  "caseId": "ffa6d3d2-0e85-4254-8487-d9de483d7383",
  "status": "RUNNING",
  "trigger": "nueva evidencia",
  "startedAt": "2026-12-16T07:11:25.505Z",
  "finishedAt": null,
  "rounds": 0,
  "verdict": null,
  "overallRisk": "UNKNOWN",
  "assessment": null,
  "limitations": [],
  "contradictions": [],
  "errors": []
}
```

**Errores:** `400` el caso no tiene evidencia o un parámetro no es válido, `404` no existe el caso, `409` ya hay una investigación en curso.

## 5. Consultar una investigación

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/investigations/{investigationId}` |
| **Endpoint** | `GET /cases/{caseId}/investigations/{investigationId}` |
| **Para qué** | Saber si terminó y con qué resultado |

**Entrada:** los dos identificadores en la ruta. Es la dirección que devuelve `Location` en el paso anterior.

**Salida: `200 OK`**

```json
{
  "id": "91d9ef64-5423-4016-94b3-ef7d634fd858",
  "caseId": "ffa6d3d2-0e85-4254-8487-d9de483d7383",
  "status": "COMPLETED",
  "trigger": "nueva evidencia",
  "startedAt": "2026-12-16T07:11:25.505Z",
  "finishedAt": "2026-12-16T07:13:19.076Z",
  "rounds": 2,
  "verdict": "ACCEPTED",
  "overallRisk": "HIGH",
  "assessment": "Existe un riesgo global alto debido a la falta de certeza sobre la legitimidad de algunos enlaces.",
  "limitations": ["Las fuentes (registro y boletín) son locales y controladas para la demostración."],
  "contradictions": [],
  "errors": []
}
```

**Errores:** `404` si no existe o pertenece a otro caso.

## 6. Seguir el progreso

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/events` |
| **Endpoint** | `GET /cases/{caseId}/events` |
| **Para qué** | Ver en vivo el trabajo de los agentes |

**Entrada:** el identificador del caso. El cliente se conecta una vez y escucha.

**Salida: `200 OK` (`text/event-stream`)**

```
data:{"id":6138,"type":"TOOL_CALL","agent":"auditor-agent",
      "correlationId":"91d9ef64-5423-4016-94b3-ef7d634fd858#r2-audit",
      "message":"check_contradictions -> Sin contradicciones",
      "payload":{"n":1,"tool":"check_contradictions","success":true,"origin":"MODEL"}, ...}
```

Cada mensaje llega en una sola línea; aquí está partido y resumido para leerlo mejor. `GET /cases/{caseId}/events/history` entrega los eventos ya registrados como una lista JSON.

**Errores:** `404` si no existe el caso.

## 7. Obtener el informe

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/report` |
| **Endpoint** | `GET /cases/{caseId}/report` |
| **Para qué** | Mostrar el resultado completo en una sola llamada |

**Entrada:** el identificador del caso.

**Salida: `200 OK`**

| Campo | Tipo | Contenido |
|---|---|---|
| `caseFile` | Objeto | El caso |
| `running` | Boolean | Si hay una investigación en curso |
| `latest` | Objeto | La última investigación, o `null` |
| `investigations` | Lista | Todas las ejecuciones |
| `evidences` | Lista | Evidencias del caso |
| `findings` | Lista | Hallazgos vigentes |
| `history` | Lista | Todos los hallazgos, incluidos los reemplazados |
| `tasks` | Lista | Tareas A2A |
| `contradictions` | Lista | Contradicciones y si se resolvieron |
| `changes` | Lista | Qué cambió entre rondas y por qué |
| `recommendations` | Lista | Qué debería hacer el usuario |
| `graph` | Objeto | Nodos y relaciones para dibujar la evidencia |

**Errores:** `404` si no existe el caso.

## 8. Ver un hallazgo

| | |
|---|---|
| **URL** | `http://127.0.0.1:8080/api/cases/{caseId}/findings/{findingId}` |
| **Endpoint** | `GET /cases/{caseId}/findings/{findingId}` |
| **Para qué** | Mostrar en qué se basa una conclusión |

**Entrada:** los dos identificadores en la ruta.

**Salida: `200 OK`**. Trae `finding`, sus versiones anteriores en `versions` y la `evidence` de origen. El hallazgo, resumido:

```json
{
  "id": "e3dddc24-2bbd-4d91-80fd-5ac1e91ffe8f",
  "round": 2,
  "claimType": "URL",
  "subject": "bancoandino-validar.com",
  "claim": "Legitimidad del enlace https://bancoandino-validar.com/acceso",
  "status": "REFUTED",
  "risk": "HIGH",
  "sources": [
    { "sourceId": "OFFICIAL_REGISTRY", "detail": "No figura como dominio oficial" },
    { "sourceId": "ADVISORY_FEED", "detail": "Alerta ADV-2026-0412 encontrada" }
  ],
  "agent": "investigator-agent",
  "explanation": "La legitimidad del enlace queda refutada por una fuente independiente.",
  "superseded": false
}
```

**Errores:** `404` si no existe el caso o el hallazgo.

## 9. Eliminar

| Endpoint | URL | Salida |
|---|---|---|
| `DELETE /cases/{caseId}` | `http://127.0.0.1:8080/api/cases/{caseId}` | `204` sin cuerpo |
| `DELETE /cases/{caseId}/evidences/{evidenceId}` | `http://127.0.0.1:8080/api/cases/{caseId}/evidences/{evidenceId}` | `204` sin cuerpo |

**Entrada:** los identificadores en la ruta. Borrar un caso elimina también sus evidencias, archivos, hallazgos y eventos.

**Errores:** `404` si no existe, `409` si hay una investigación en curso.

## Formato de los errores

Todos los endpoints responden igual, sin detalles internos:

```json
{
  "error": "request_error",
  "message": "Agrega al menos una evidencia antes de investigar."
}
```

## Decisiones de diseño

| Decisión | Por qué |
|---|---|
| `POST /investigations` y no `/investigar` | La acción se modela como un recurso: queda registrada y se puede consultar |
| `202` al investigar | Con Gemma en CPU suele tardar cerca de un minuto. Se responde enseguida y se indica dónde consultar |
| SSE y no WebSocket | El servidor avisa y el cliente solo escucha; HTTP normal alcanza |
| `409` si ya hay una en curso | El pedido es correcto, pero choca con el estado actual del caso |
| `PARTIAL` en vez de un error | Si falla un agente, los hallazgos que sí existen siguen siendo útiles |
| `/report` junta todo | La pantalla de resultado se dibuja con una llamada en vez de seis |
| Los modelos internos no salen | Cada respuesta es un DTO, así la base de datos puede cambiar sin romper la API |
| Total en `X-Total-Count` | Se agregó la paginación sin cambiar el formato de la lista |

## Qué cambiaría en una versión 2

- **`solo-analysis` debería responder `202`.** Hoy deja esperando al cliente hasta que el modelo termina.
- **`/evidences/text` podría unirse a `/evidences`,** distinguiendo por `Content-Type`.
- **Parámetros en un solo idioma.** `auditoria` y `fuentes` están en español; el resto, en inglés.
- **Paginación en eventos y hallazgos,** si los casos crecieran.

---

[Volver al README](../README.md)
