# Pipelines API

Base path via API Gateway: `/api/v1/pipelines`

All endpoints require `Authorization: Bearer <token>`.

## Pipeline CRUD & Lifecycle Actions

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `POST` | `/api/v1/pipelines` | Create a new pipeline | `PIPELINE_CREATE` |
| `GET` | `/api/v1/pipelines` | List all pipelines in the org | `PIPELINE_VIEW` |
| `GET` | `/api/v1/pipelines/{id}` | Get pipeline details by ID | `PIPELINE_VIEW` |
| `PUT` | `/api/v1/pipelines/{id}` | Update pipeline configuration | `PIPELINE_EDIT` or `PIPELINE_COLUMN_MAPPING` |
| `DELETE` | `/api/v1/pipelines/{id}` | Delete a pipeline | `PIPELINE_DELETE` |
| `POST` | `/api/v1/pipelines/{id}/actions` | Execute lifecycle action (`START`, `PAUSE`, `STOP`) | `PIPELINE_RUN`, `PIPELINE_PAUSE`, `PIPELINE_STOP`, `PIPELINE_EDIT`, or `PIPELINE_COLUMN_MAPPING` |
| `GET` | `/api/v1/pipelines/{id}/export` | Export pipeline configuration | `PIPELINE_VIEW` |
| `POST` | `/api/v1/pipelines/import` | Import a pipeline configuration | `PIPELINE_CREATE` |
| `POST` | `/api/v1/pipelines/rollback` | Rollback an import session | `PIPELINE_CREATE` |

### Example: `POST /api/v1/pipelines/{id}/actions`

Request:
```json
{
  "action": "START"
}
```

Response:
```json
{
  "success": true,
  "data": {
    "id": "pipe_123",
    "name": "orders-sync",
    "status": "RUNNING"
  }
}
```

## Column Mappings

Base path: `/api/v1/pipelines/{pipelineId}/mappings`

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/pipelines/{pipelineId}/mappings` | Get pipeline tables with live source/target column metadata | `PIPELINE_VIEW` |
| `PUT` | `/api/v1/pipelines/{pipelineId}/mappings` | Save column mappings for all tables | `PIPELINE_EDIT` or `PIPELINE_COLUMN_MAPPING` |

### Example: `PUT /api/v1/pipelines/{pipelineId}/mappings`

Request:
```json
[
  {
    "sourceTable": "orders",
    "targetTable": "orders_replica",
    "columnMappings": [
      { "sourceColumn": "id", "targetColumn": "id" },
      { "sourceColumn": "total", "targetColumn": "total_amount" }
    ]
  }
]
```

## Pipeline Settings & Table Pairs

Base path: `/api/v1/pipelines/{pipelineId}/settings`

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/pipelines/{pipelineId}/settings` | Get pipeline settings (chunk size, write mode, etc.) | `PIPELINE_SETTINGS` |
| `PUT` | `/api/v1/pipelines/{pipelineId}/settings` | Update pipeline settings | `PIPELINE_SETTINGS` |
| `POST` | `/api/v1/pipelines/{pipelineId}/settings/tables` | Add a source-target table pair | `PIPELINE_SETTINGS` |
| `DELETE` | `/api/v1/pipelines/{pipelineId}/settings/tables/{pipelineTableId}` | Remove a table pair | `PIPELINE_SETTINGS` |

## CDC Checkpoints

Base path: `/api/v1/pipelines/{pipelineId}/cdc`

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/pipelines/{pipelineId}/cdc/checkpoint` | Get current CDC checkpoint | `CDC_VIEW` |
| `POST` | `/api/v1/pipelines/{pipelineId}/cdc/checkpoint/reset` | Reset CDC checkpoint | `CDC_MANAGE` |
| `DELETE` | `/api/v1/pipelines/{pipelineId}/cdc/checkpoint` | Clear CDC checkpoint | `CDC_MANAGE` |

## Namespaces

Base path: `/api/v1/namespaces`

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/namespaces` | List all namespaces | `NAMESPACE_*` or `PIPELINE_*` |
| `GET` | `/api/v1/namespaces/{id}` | Get namespace by ID | `NAMESPACE_*` or `PIPELINE_*` |
| `POST` | `/api/v1/namespaces` | Create a namespace | `NAMESPACE_CREATE` |
| `PUT` | `/api/v1/namespaces/{id}` | Update a namespace | `NAMESPACE_EDIT` |
