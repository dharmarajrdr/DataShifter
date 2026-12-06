# Monitoring & Alerts API

All endpoints require `Authorization: Bearer <token>` (except SSE `/api/v1/stream`, which accepts `token` as a query parameter).

## Pipeline & Workflow Monitoring

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/pipelines/{pipelineId}/monitor` | Get live pipeline metrics & status | `MONITOR_VIEW` |
| `GET` | `/api/v1/pipelines/{pipelineId}/executions` | List pipeline execution history | `MONITOR_VIEW` |
| `GET` | `/api/v1/pipelines/{pipelineId}/errors` | Get paginated pipeline error logs (`?page=0&size=20`) | `MONITOR_VIEW_ERRORS` |
| `DELETE` | `/api/v1/pipelines/{pipelineId}/errors` | Clear pipeline error logs | `MONITOR_VIEW_ERRORS` |
| `GET` | `/api/v1/workflows/{workflowId}/errors` | Get workflow error logs (`?pipelineId=&page=0&size=20`) | `MONITOR_VIEW_ERRORS` |
| `DELETE` | `/api/v1/workflows/{workflowId}/errors` | Clear workflow error logs | `MONITOR_VIEW_ERRORS` |

### Example: `GET /api/v1/pipelines/{pipelineId}/monitor`

Response:
```json
{
  "success": true,
  "data": {
    "pipelineId": "pipe_123",
    "status": "RUNNING",
    "overallProgress": 64.5,
    "rowsProcessed": 129000
  }
}
```

## Real-Time SSE Streams

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/stream?channels={channels}&token={jwt}` | Open `text/event-stream` SSE connection for real-time events (`PROGRESS`, `STATUS_CHANGE`, `ERROR`) |
| `GET` | `/api/v1/stream/stats` | Get active SSE connection and channel counts |

Example client:
```js
const source = new EventSource(`/api/v1/stream?channels=pipeline:pipe_123,org:org_123&token=${token}`);
source.addEventListener('PROGRESS', (e) => console.log(JSON.parse(e.data)));
```

## NotifyHub (Alerts, Channels, Templates & Listeners)

Base path: `/api/v1/notifyhub`

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/v1/notifyhub/send` | Send a notification |
| `GET` | `/api/v1/notifyhub/logs` | List notification delivery logs |
| `GET` | `/api/v1/notifyhub/channels` | List notification channels |
| `GET` | `/api/v1/notifyhub/channels/{id}` | Get channel by ID |
| `POST` | `/api/v1/notifyhub/channels` | Create a notification channel |
| `PUT` | `/api/v1/notifyhub/channels/{id}` | Update a notification channel |
| `DELETE` | `/api/v1/notifyhub/channels/{id}` | Delete a notification channel |
| `GET` | `/api/v1/notifyhub/channels/webhook/fields` | Get supported webhook payload fields |
| `GET` | `/api/v1/notifyhub/templates` | List notification templates |
| `GET` | `/api/v1/notifyhub/templates/{name}` | Get template by name |
| `POST` | `/api/v1/notifyhub/templates` | Create a template |
| `PUT` | `/api/v1/notifyhub/templates/{id}` | Update a template |
| `DELETE` | `/api/v1/notifyhub/templates/{id}` | Delete a template |
| `POST` | `/api/v1/notifyhub/templates/preview` | Preview a rendered template |
| `GET` | `/api/v1/notifyhub/templates/placeholders` | List available template placeholders |
| `GET` | `/api/v1/notifyhub/listeners` | List event listeners |
| `GET` | `/api/v1/notifyhub/listeners/{id}` | Get listener by ID |
| `POST` | `/api/v1/notifyhub/listeners` | Create an event listener |
| `PUT` | `/api/v1/notifyhub/listeners/{id}` | Update an event listener |
| `DELETE` | `/api/v1/notifyhub/listeners/{id}` | Delete an event listener |

### Example: `POST /api/v1/notifyhub/send`

Request:
```json
{
  "channelId": "ch_slack_ops",
  "templateName": "pipeline-failed",
  "variables": {
    "pipelineName": "orders-sync",
    "error": "Connection timeout"
  }
}
```
