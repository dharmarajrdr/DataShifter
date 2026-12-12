# Local Setup Guide

Run the full DataShifter stack—backend microservices, PostgreSQL, Redis, Kafka, Oracle DB, and the React frontend—on your local machine.

## Prerequisites

Ensure the following tools are installed:

| Tool | Minimum Version |
| :--- | :--- |
| **Docker Engine** & **Docker Compose** | Docker v24.0+, Compose v2.20+ |
| **Java Development Kit (JDK)** | 17+ |
| **Node.js** & **npm** | Node 18+, npm 9+ |
| **Maven** | 3.9+ |

## 1. Clone the Repository

```bash
git clone https://github.com/dharmarajrdr/DataShifter.git
cd DataShifter
```

## 2. Run Setup & Start the Platform

Run the pre-flight setup script from the repository root:

```bash
./setup.sh
```

This configures `backend/.env` (database credentials and a random 256-bit `DS_JWT_SECRET`), installs frontend dependencies if needed, and adds the DataShifter CLI aliases to `~/.zshrc`.

Reload your shell and start all services (Docker microservices, infrastructure, and the React frontend):

```bash
source ~/.zshrc
datashifter-start
```

Open your browser to **`http://localhost:3000`**.

### Useful CLI Commands

- `datashifter-start` — Start all Docker services and the frontend
- `datashifter-stop` — Stop all Docker services and the frontend
- `datashifter-status` — View the status and ports of all services
- `datashifter-logs` — Interactive service selector to tail logs (use `↑`/`↓` and `Enter`)

## Architecture & Services

| Service | Port | Responsibility |
| :--- | :---: | :--- |
| **gateway-service** | `8080` | Spring Cloud Gateway & API routing |
| **connector-service** | `8081` | Connection management, schema browsing & adapters |
| **pipeline-service** | `8082` | Pipeline definitions, column mappings & validation |
| **monitor-service** | `8083` | Live metrics, SSE streams & error logs |
| **execution-engine** | `8084` | Distributed pipeline & DAG workflow execution |
| **notification-service** | `8085` | Alerts & notification delivery |
| **auth-service** | `8086` | Authentication, JWT, organizations & RBAC |
| **payment-service** | `8087` | Billing, subscriptions & resource quotas |
| **udf-service** | `8088` | Custom Java UDF upload & management |
| **ai-service** | `8089` | Beetel AI assistant & diagnostics |
| **frontend** | `3000` | React web application |

## 3. Connect to Databases (Optional)

Helper scripts are included under `backend/scripts/` for quick database access:

- **PostgreSQL** (`datashifter_db` as `datashifter`):
  ```bash
  ./backend/scripts/postgres_db.sh
  ```

- **Oracle 23c Free** (when the `oracle-db` container is running):
  ```bash
  ./backend/scripts/oracle_db.sh        # Connect as SYSTEM to FREEPDB1
  ./backend/scripts/oracle_db.sh dev    # Connect as DEV_USER to FREEPDB1
  ./backend/scripts/oracle_db.sh sys    # Connect as SYSDBA
  ```
