# Connections API

Base path via API Gateway: `/api/v1/connections`

All endpoints require `Authorization: Bearer <token>`.

## Connection CRUD & Testing

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `POST` | `/api/v1/connections` | Create a new connection | `CONNECTION_CREATE` |
| `GET` | `/api/v1/connections` | List all connections in the org | `CONNECTION_VIEW`, `PIPELINE_CREATE`, or `PIPELINE_EDIT` |
| `GET` | `/api/v1/connections/{id}` | Get connection details by ID | `CONNECTION_VIEW`, `CONNECTION_EDIT`, `CONNECTION_CREATE`, `PIPELINE_CREATE`, or `PIPELINE_EDIT` |
| `PUT` | `/api/v1/connections/{id}` | Update a connection | `CONNECTION_EDIT` |
| `DELETE` | `/api/v1/connections/{id}` | Delete a connection | `CONNECTION_DELETE` |
| `POST` | `/api/v1/connections/{id}/test` | Test connectivity to the data source | `CONNECTION_TEST` |

### Example: `POST /api/v1/connections`

Request:
```json
{
  "name": "prod-postgres",
  "type": "POSTGRESQL",
  "host": "db.example.com",
  "port": 5432,
  "database": "orders",
  "username": "replicator",
  "password": "secret"
}
```

Response:
```json
{
  "success": true,
  "message": "Connection created",
  "data": {
    "id": "conn_123",
    "name": "prod-postgres",
    "type": "POSTGRESQL",
    "status": "ACTIVE"
  }
}
```

### Example: `POST /api/v1/connections/{id}/test`

Response:
```json
{
  "success": true,
  "data": {
    "connected": true,
    "latencyMs": 18,
    "message": "Connection successful"
  }
}
```

## Schema, Tables & Dependency Ordering

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/connections/{id}/tables` | List table names in the connection | `CONNECTION_BROWSE_SCHEMA` |
| `GET` | `/api/v1/connections/{id}/tables/{tableName}` | Get table columns and metadata | `CONNECTION_BROWSE_SCHEMA` |
| `GET` | `/api/v1/connections/{id}/tables/{tableName}/foreign-keys` | Get foreign key relationships for a table | `CONNECTION_BROWSE_SCHEMA` |
| `POST` | `/api/v1/connections/smart-order` | Compute topological load order for tables | `CONNECTION_BROWSE_SCHEMA`, `PIPELINE_CREATE`, or `PIPELINE_EDIT` |
| `POST` | `/api/v1/connections/validate-order` | Validate a proposed table load order | `CONNECTION_BROWSE_SCHEMA`, `PIPELINE_CREATE`, or `PIPELINE_EDIT` |

### Example: `GET /api/v1/connections/{id}/tables/orders`

Response:
```json
{
  "success": true,
  "data": {
    "tableName": "orders",
    "columns": [
      { "name": "id", "type": "BIGINT", "nullable": false, "primaryKey": true },
      { "name": "customer_id", "type": "BIGINT", "nullable": false, "primaryKey": false }
    ]
  }
}
```
