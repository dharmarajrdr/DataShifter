# Authentication & Organization API

Base path via API Gateway: `/api/v1/auth`

All authenticated endpoints require `Authorization: Bearer <token>`. Responses are wrapped in `ApiResponse<T>`:

```json
{
  "success": true,
  "message": "...",
  "data": {}
}
```

## Authentication

| Method | Path | Description | Auth |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/signup` | Register a new user account | Public |
| `POST` | `/api/v1/auth/login` | Authenticate and receive JWT tokens | Public |
| `POST` | `/api/v1/auth/forgot-password` | Request a password reset email | Public |
| `POST` | `/api/v1/auth/reset-password` | Reset password using a reset token | Public |
| `POST` | `/api/v1/auth/refresh` | Refresh access token | Public |
| `GET` | `/api/v1/auth/me` | Get current user profile | Bearer |
| `PUT` | `/api/v1/auth/me` | Update current user profile | Bearer |
| `PUT` | `/api/v1/auth/me/password` | Change current user password | Bearer |
| `POST` | `/api/v1/auth/switch-org` | Switch active organization | Bearer |
| `GET` | `/api/v1/auth/my-organizations` | List organizations the account belongs to | Bearer |

### Example: `POST /api/v1/auth/login`

Request:
```json
{
  "email": "alice@example.com",
  "password": "secret-password"
}
```

Response:
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "accessToken": "eyJhbGciOi...",
    "refreshToken": "eyJhbGciOi...",
    "orgId": "org_123",
    "userId": "usr_456"
  }
}
```

## Organizations & Members

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/orgs` | Create a new organization | Bearer |
| `GET` | `/api/v1/auth/org` | Get current organization details | Bearer |
| `GET` | `/api/v1/auth/org/quotas` | Get organization resource quotas | Bearer |
| `PUT` | `/api/v1/auth/org` | Update organization settings | `ORG_MANAGE_ROLES` or `ORG_MANAGE_MEMBERS` |
| `GET` | `/api/v1/auth/members` | Search members (`?search=&page=0&size=9`) | `ORG_MANAGE_MEMBERS` or `ORG_MANAGE_INVITES` |
| `PUT` | `/api/v1/auth/members/{userId}` | Update member roles/permissions | `ORG_MANAGE_MEMBERS` |
| `DELETE` | `/api/v1/auth/members/{userId}` | Remove a member from the organization | `ORG_MANAGE_MEMBERS` |

### Example: `POST /api/v1/auth/orgs`

Request:
```json
{
  "name": "Acme Data"
}
```

## Roles

Base path: `/api/v1/auth/roles`

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/auth/roles` | List all roles in the organization | `ORG_MANAGE_ROLES` or `ORG_MANAGE_MEMBERS` |
| `GET` | `/api/v1/auth/roles/{id}` | Get role by ID | `ORG_MANAGE_ROLES` or `ORG_MANAGE_MEMBERS` |
| `POST` | `/api/v1/auth/roles` | Create a custom role | `ORG_MANAGE_ROLES` |
| `PUT` | `/api/v1/auth/roles/{id}` | Update a role | `ORG_MANAGE_ROLES` |
| `DELETE` | `/api/v1/auth/roles/{id}` | Delete a role | `ORG_MANAGE_ROLES` |

### Example: `POST /api/v1/auth/roles`

Request:
```json
{
  "name": "Pipeline Operator",
  "permissions": ["PIPELINE_READ", "PIPELINE_EXECUTE"]
}
```

## Invitations

| Method | Path | Description | Permission |
| --- | --- | --- | --- |
| `GET` | `/api/v1/auth/invitations` | List pending org invitations | `ORG_MANAGE_INVITES` |
| `POST` | `/api/v1/auth/invitations` | Send an organization invitation | `ORG_MANAGE_INVITES` |
| `POST` | `/api/v1/auth/invitations/{id}` | Accept or decline an invitation (`action`) | Bearer |
| `GET` | `/api/v1/auth/my-invitations` | List invitations for the current user's email | Bearer |
| `POST` | `/api/v1/auth/request-access` | Request access to an organization | Bearer |

### Example: `POST /api/v1/auth/invitations`

Request:
```json
{
  "email": "bob@example.com",
  "roleId": "role_operator"
}
```
