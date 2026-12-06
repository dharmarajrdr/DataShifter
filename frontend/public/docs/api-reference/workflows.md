# Workflows API

Base path via API Gateway: `/api/v1/workflows`

All endpoints require `Authorization: Bearer <token>`.

## Workflow CRUD & Canvas

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workflows` | Create a new workflow | `WORKFLOW_CREATE` |
| `GET` | `/api/v1/workflows` | List all workflows in the org | `WORKFLOW_VIEW` |
| `GET` | `/api/v1/workflows/{id}` | Get workflow details by ID | `WORKFLOW_VIEW` |
| `PUT` | `/api/v1/workflows/{id}` | Update workflow metadata | `WORKFLOW_EDIT` |
| `PUT` | `/api/v1/workflows/{id}/canvas` | Save workflow DAG nodes and edges | `WORKFLOW_EDIT` |
| `DELETE` | `/api/v1/workflows/{id}` | Delete a workflow | `WORKFLOW_DELETE` |
| `POST` | `/api/v1/workflows/{id}/clone` | Clone an existing workflow | `WORKFLOW_CREATE` |
| `GET` | `/api/v1/workflows/eligible-pipelines` | List pipelines eligible to add (`?workflowId=`) | `WORKFLOW_VIEW` |
| `POST` | `/api/v1/workflows/{id}/pipelines` | Add pipelines to a workflow | `WORKFLOW_EDIT` |
| `DELETE` | `/api/v1/workflows/{id}/pipelines/{pipelineId}` | Remove a pipeline from a workflow | `WORKFLOW_EDIT` |

### Example: `POST /api/v1/workflows`

Request:
```json
{
  "name": "nightly-etl",
  "description": "Orders followed by analytics aggregation"
}
```

Response:
```json
{
  "success": true,
  "message": "Workflow created",
  "data": {
    "id": "wf_123",
    "name": "nightly-etl",
    "status": "DRAFT"
  }
}
```

## Actions, Validation & Edge Approval

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `POST` | `/api/v1/workflows/{id}/validate-pipelines` | Validate all pipelines in the workflow | `WORKFLOW_EDIT` or `PIPELINE_EDIT` |
| `POST` | `/api/v1/workflows/{id}/actions` | Execute workflow action (`START`, `PAUSE`, `STOP`) | `WORKFLOW_RUN`, `WORKFLOW_PAUSE`, `WORKFLOW_STOP`, or `WORKFLOW_EDIT` |
| `POST` | `/api/v1/workflows/{id}/edges/{edgeId}/data-validation` | Approve or reject edge data-validation gate | `WORKFLOW_RUN` or `WORKFLOW_EDIT` |

### Example: `POST /api/v1/workflows/{id}/actions`

Request:
```json
{
  "action": "START"
}
```

### Example: `POST /api/v1/workflows/{id}/edges/{edgeId}/data-validation`

Request:
```json
{
  "approve": true
}
```

Response:
```json
{
  "success": true,
  "message": "Data validation approved",
  "data": {
    "id": "wf_123",
    "status": "RUNNING"
  }
}
```
