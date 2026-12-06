# Connections Guide

Manage database connections in DataShifter from the **Connections** page (`ConnectionsManager`). You can create, edit, test, and browse schemas/tables for **Oracle**, **PostgreSQL**, **AWS S3**, and **Google Cloud Spanner**.

## Required Permissions

| Action | Permission |
| :--- | :--- |
| View connections | `connection:view` |
| Create connection | `connection:create` |
| Edit connection | `connection:edit` |
| Delete connection | `connection:delete` |
| Test connection | `connection:test` |
| Browse schemas & tables | `connection:browse_schema` |

---

## Creating a Connection

1. Open **Connections** and click **Add Connection** (or **New Connection**).
2. Select the **Database type** and fill in the connection fields.
3. Click **Save** to store the connection.

### PostgreSQL & Oracle Fields

| Field | PostgreSQL | Oracle |
| :--- | :--- | :--- |
| **Database type** | `PostgreSQL` | `Oracle` |
| **Connection name** | Friendly name (e.g., `PostgreSQL production`) | Friendly name (e.g., `Oracle prod`) |
| **Host** | Hostname or IP (e.g., `pg-prod.company.com`) | Hostname or IP (e.g., `oracle-prod.company.com`) |
| **Port** | Default: `5432` | Default: `1521` |
| **Database / SID** | Database name (e.g., `mydb`) | Database / SID (e.g., `ORCL`) |
| **Schema** | Optional (default placeholder: `public`) | Optional (e.g., `PROD_SCHEMA`) |
| **Username** | Database username | Database username |
| **Password** | Database password | Database password |

> **Tip:** When editing an existing connection, leave **Password** blank to keep the current password.

---

## Testing Connections

- **Single connection:** Click **Test** on any connection card to verify connectivity.
- **All connections:** Click **Test All** in the header to run a health check across all configured connections. DataShifter reports how many connections are healthy.

---

## Browsing Schemas & Tables

1. On a connection card, click **Browse Schema** (requires `connection:browse_schema`).
2. The **Schema Drawer** opens on the right, displaying available schemas, tables, and column metadata for that connection.
3. Use this to verify table names and column types before configuring a pipeline.

## Required Permissions

| Action | Permission |
| :--- | :--- |
| View connections | `connection:view` |
| Create connection | `connection:create` |
| Edit connection | `connection:edit` |
| Test connection | `connection:test` |
| Browse schemas & tables | `connection:browse_schema` |
| Delete connection | `connection:delete` |

## Visual Preview

See how the Connections page displays your configured PostgreSQL and Oracle connections in the following screenshot:

![Screenshot: Connections list showing PostgreSQL and Oracle connections](/docs/images/connections-list.png)
