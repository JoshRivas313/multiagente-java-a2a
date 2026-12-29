# Base de datos

SQLite con Hibernate y migraciones de Flyway. No hay que instalar nada: el archivo se crea al arrancar.

## Contenido

- [Modelo](#modelo)
- [Tablas](#tablas)
- [Decisiones](#decisiones)
- [Migraciones](#migraciones)
- [Dónde están los archivos](#dónde-están-los-archivos)

## Modelo

```mermaid
erDiagram
    case_file ||--o{ evidence : tiene
    case_file ||--o{ investigation : ejecuta
    investigation ||--o{ agent_task : delega
    investigation ||--o{ finding : produce
    finding ||--o{ verification : "registra (llamadas a herramientas)"
    case_file ||--o{ investigation_event : traza
```

## Tablas

| Tabla | Qué guarda |
|---|---|
| `case_file` | El caso: título, descripción y estado |
| `evidence` | Metadatos, huella SHA-256, texto y lo que extrajo Lumen. El archivo va aparte, en disco |
| `investigation` | Cada ejecución: estado, rondas, veredicto, riesgo y errores |
| `agent_task` | Cada tarea A2A, con sus identificadores y su resultado |
| `finding` | Los hallazgos: afirmación, estado, riesgo, fuentes y explicación |
| `verification` | Cada herramienta que respaldó un hallazgo |
| `investigation_event` | La traza completa que se ve en vivo y en el historial |

## Decisiones

* Instantes como *epoch millis* (`INTEGER`) para evitar ambigüedades de SQLite.
* `finding.superseded`: una nueva verificación de la misma afirmación crea un hallazgo nuevo y marca el anterior; así se conserva el
  **historial** y se calcula "qué cambió y por qué" (`ChangeDetector`).
* `investigation_event` es el origen único de lo que el frontend ve por SSE y en el historial.
* Una única conexión JDBC (`maximum-pool-size=1`) + `transaction_mode=IMMEDIATE` serializa el acceso: SQLite admite un solo escritor.
* Al arrancar, `InterruptedRunRecovery` cierra como `FAILED` las investigaciones que quedaron "en ejecución" por un reinicio.

## Migraciones

Flyway aplica `app-core/src/main/resources/db/migration` al arrancar, antes de JPA. Hibernate no modifica el esquema (`ddl-auto=none`).

## Dónde están los archivos

| Qué | Variable | Por defecto |
|---|---|---|
| Base de datos | `SCAM_DB_FILE` | `data/devfest.db` |
| Evidencias | `SCAM_EVIDENCE_DIR` | `data/evidence` |

La carpeta `data/` no se sube al repositorio. Para empezar de cero, apaga los servicios y bórrala.

---

[Volver al README](../README.md)
