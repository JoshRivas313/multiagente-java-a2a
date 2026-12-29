# API

Referencia rápida de los endpoints de Core. El porqué del diseño y ejemplos completos de entrada y salida están en [MODELADO_API.md](MODELADO_API.md). La documentación interactiva se genera con springdoc:

- Swagger UI: `http://127.0.0.1:8080/swagger-ui.html`
- OpenAPI: `http://127.0.0.1:8080/v3/api-docs`

## Contenido

- [Convenciones](#convenciones)
- [Casos](#casos)
- [Evidencias](#evidencias)
- [Investigaciones](#investigaciones)
- [Eventos en vivo](#eventos-en-vivo)
- [Informe](#informe)
- [Una IA sola](#una-ia-sola)
- [Agentes](#agentes)
- [Errores](#errores)

## Convenciones

- Base: `http://127.0.0.1:8080/api`. Los cuerpos son JSON, salvo la subida de archivos.
- Las fechas van en ISO 8601 (UTC) y los identificadores son UUID.
- Al crear un recurso se responde `201` con la cabecera `Location`.
- No hay autenticación: el servicio escucha solo en `127.0.0.1`.

## Casos

| Método | Ruta | Respuesta |
|---|---|---|
| `POST` | `/cases` | `201` + `Location` |
| `GET` | `/cases?limit=30&offset=0` | `200` + `X-Total-Count` |
| `GET` | `/cases/{id}` | `200`, `404` |
| `DELETE` | `/cases/{id}` | `204`, `404`, `409` si hay una investigación en curso |

`title` es obligatorio (máximo 120 caracteres) y `description` es opcional (máximo 2000). `limit` va de 1 a 100.

```bash
curl -i -X POST http://127.0.0.1:8080/api/cases \
  -H "Content-Type: application/json" \
  -d '{"title":"SMS del banco"}'
```

```json
{
  "id": "b26741f8-136b-4be8-91af-4fb6d66d3e46",
  "title": "SMS del banco",
  "description": "",
  "status": "OPEN",
  "statusDetail": null,
  "createdAt": "2026-12-29T00:30:35.802Z",
  "updatedAt": "2026-12-29T00:30:35.802Z"
}
```

Estados de un caso: `OPEN`, `INVESTIGATING`, `COMPLETED`, `PARTIAL`, `FAILED`.

## Evidencias

| Método | Ruta | Respuesta |
|---|---|---|
| `POST` | `/cases/{id}/evidences` | `201`. Archivo en el campo `file` (`multipart/form-data`) |
| `POST` | `/cases/{id}/evidences/text` | `201`. Cuerpo: `{"text": "..."}` |
| `GET` | `/cases/{id}/evidences` | `200` |
| `GET` | `/cases/{id}/evidences/{evidenceId}` | `200`, `404` |
| `GET` | `/cases/{id}/evidences/{evidenceId}/content` | El archivo original |
| `DELETE` | `/cases/{id}/evidences/{evidenceId}` | `204`, `409` si hay una investigación en curso |
| `GET` | `/cases/{id}/evidences/demo` | Ejemplos disponibles |
| `POST` | `/cases/{id}/evidences/demo/{key}` | `201`. Claves: `sms-banco`, `aviso-oficial` |

Se admiten PNG, JPEG, PDF y texto, hasta 8 MB por archivo y 20 000 caracteres por texto. Cada caso acepta **una sola evidencia**; una segunda responde `409`.

```bash
curl -X POST http://127.0.0.1:8080/api/cases/$ID/evidences -F "file=@captura.png"
```

## Investigaciones

| Método | Ruta | Respuesta |
|---|---|---|
| `POST` | `/cases/{id}/investigations` | `202` + `Location`. Trabaja en segundo plano |
| `GET` | `/cases/{id}/investigations` | `200`, de la más antigua a la más reciente |
| `GET` | `/cases/{id}/investigations/{investigationId}` | `200`, `404` |
| `GET` | `/cases/{id}/tasks` | Tareas A2A de cada agente |

Parámetros opcionales al iniciar:

| Parámetro | Valores | Efecto |
|---|---|---|
| `auditoria` | `true`, `false` | Con `false`, Argos no participa y el resultado lo declara |
| `fuentes` | `todas`, `basicas` | Con `basicas`, el boletín se consulta solo si Argos lo pide |

Estados: `RUNNING`, `COMPLETED`, `PARTIAL` (falló un agente, pero hay hallazgos) y `FAILED`.

## Eventos en vivo

`GET /cases/{id}/events` abre un flujo SSE. `GET /cases/{id}/events/history` devuelve los eventos ya registrados.

```bash
curl -N http://127.0.0.1:8080/api/cases/$ID/events
```

El primer mensaje es un `HEARTBEAT` y llega cuando la suscripción ya está activa; se repite cada 15 segundos. Tipos principales:

| Evento | Qué indica |
|---|---|
| `INVESTIGATION_STARTED` / `INVESTIGATION_COMPLETED` | Inicio y fin |
| `A2A_DELEGATION` | El coordinador delegó una tarea |
| `TASK_UPDATE` | Cambió el estado de una tarea |
| `TOOL_CALL` | Un agente usó una herramienta Java |
| `FINDING` | Hay un hallazgo nuevo |
| `CONTRADICTION` | Dos hallazgos se contradicen |
| `REINVESTIGATION_REQUESTED` | Argos pidió otra ronda |
| `AUDIT_COMPLETED` | Terminó la auditoría |
| `ERROR` | Falló un agente o un intento |

## Informe

| Método | Ruta | Contenido |
|---|---|---|
| `GET` | `/cases/{id}/report` | Resultado, hallazgos, historial, contradicciones, cambios y recomendaciones |
| `GET` | `/cases/{id}/findings/{findingId}` | Un hallazgo, sus versiones anteriores y su evidencia |

## Una IA sola

`POST /cases/{id}/solo-analysis` hace una única llamada a Gemma, sin herramientas ni auditoría, para compararla con el equipo. **Espera la respuesta del modelo**, así que puede tardar. `GET` devuelve el último resultado o `204` si no hay ninguno; se guarda solo en memoria.

## Agentes

`GET /agents` lee en vivo la Agent Card de cada agente e indica si está disponible.

## Errores

```json
{ "error": "request_error", "message": "El parámetro limit debe estar entre 1 y 100." }
```

| Código | Cuándo |
|---|---|
| `400` | Datos inválidos, JSON mal escrito o un parámetro con otro tipo |
| `404` | El recurso no existe |
| `409` | Ya hay una investigación en curso o el caso ya tiene evidencia |
| `413` | El archivo o el texto supera el límite |
| `415` | Tipo de archivo no admitido o PDF con contraseña |
| `500` | Fallo inesperado (`internal_error`), sin detalles internos |
| `502` | El modelo no respondió o respondió algo inutilizable |

---

[Volver al README](../README.md)
