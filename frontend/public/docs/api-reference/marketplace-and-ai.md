# Marketplace, UDFs & Beetel AI API

All endpoints require `Authorization: Bearer <token>`.

## Marketplace

Base path: `/api/v1/marketplace`

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/marketplace/catalog` | Browse marketplace adapter catalog |
| `GET` | `/api/v1/marketplace/items/{id}` | Get catalog item by ID |
| `GET` | `/api/v1/marketplace/items/key/{adapterKey}` | Get catalog item by adapter key |
| `POST` | `/api/v1/marketplace/items/{id}/purchase` | Purchase a paid adapter |
| `POST` | `/api/v1/marketplace/items/{id}/install` | Install an adapter into the organization |
| `POST` | `/api/v1/marketplace/items/{id}/uninstall` | Uninstall an adapter |
| `POST` | `/api/v1/marketplace/items/{id}/checkout` | Create a checkout session for a paid adapter |
| `GET` | `/api/v1/marketplace/purchases` | List organization purchases |
| `POST` | `/api/v1/marketplace/sync-catalog` | Sync built-in marketplace catalog |

## Custom Adapters

Base path: `/api/v1/adapters`

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/adapters` | List installed adapters |
| `GET` | `/api/v1/adapters/{id}` | Get adapter by ID |
| `GET` | `/api/v1/adapters/key/{adapterKey}` | Get adapter by key |
| `POST` | `/api/v1/adapters` | Upload a custom adapter (`multipart/form-data`) |
| `DELETE` | `/api/v1/adapters/{id}` | Delete an adapter |
| `GET` | `/api/v1/adapters/{id}/download` | Download adapter JAR/package |
| `POST` | `/api/v1/adapters/sync-builtin` | Sync built-in adapters |

## User-Defined Functions (UDFs)

Base path: `/api/v1/udfs`

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/udfs` | List UDFs in the organization |
| `POST` | `/api/v1/udfs` | Upload a UDF (`multipart/form-data`) |
| `DELETE` | `/api/v1/udfs/{id}` | Delete a UDF |
| `GET` | `/api/v1/udfs/{id}/download` | Download UDF package |
| `POST` | `/api/v1/udfs/{id}/test` | Test a UDF against sample input |

### Example: `POST /api/v1/udfs/{id}/test`

Request:
```json
{
  "input": { "email": "Alice@Example.COM" }
}
```

Response:
```json
{
  "success": true,
  "data": {
    "output": { "email": "alice@example.com" }
  }
}
```

## Beetel AI

Base path: `/api/v1/ai`

| Method | Path | Description |
| --- | --- | --- |
| `GET` | `/api/v1/ai/keys/status` | Get LLM API key configuration status |
| `POST` | `/api/v1/ai/keys` | Add an LLM API key |
| `PUT` | `/api/v1/ai/keys/{id}` | Update an LLM API key |
| `DELETE` | `/api/v1/ai/keys/{id}` | Delete an LLM API key |
| `POST` | `/api/v1/ai/keys/{id}/reset` | Reset key usage/cooldown state |
| `POST` | `/api/v1/ai/keys/{id}/test` | Test an LLM API key |
| `GET` | `/api/v1/ai/org-members` | List org members for session sharing |
| `GET` | `/api/v1/ai/sessions` | List AI chat sessions |
| `POST` | `/api/v1/ai/sessions` | Create a new AI chat session |
| `GET` | `/api/v1/ai/sessions/{id}` | Get session details |
| `POST` | `/api/v1/ai/sessions/{id}/share` | Share a session with org members |
| `GET` | `/api/v1/ai/sessions/{id}/messages` | Get messages in a session |
| `PUT` | `/api/v1/ai/sessions/{id}/context` | Update session context |
| `DELETE` | `/api/v1/ai/sessions/{id}` | Delete a session |
| `POST` | `/api/v1/ai/chat` | Send a prompt to Beetel AI |
| `POST` | `/api/v1/ai/plans/{planId}/decision` | Approve or reject an AI-generated execution plan |

### Example: `POST /api/v1/ai/chat`

Request:
```json
{
  "sessionId": "sess_123",
  "message": "Create a pipeline from prod-postgres orders to snowflake"
}
```
