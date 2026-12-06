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

## 2. Start Backend Infrastructure & Microservices

Boot PostgreSQL 15, Redis 7, Apache Kafka, and all DataShifter backend services using Docker Compose:

```bash
docker compose -f backend/docker-compose.yml up -d
```

To verify that containers are running:

```bash
docker compose -f backend/docker-compose.yml ps
```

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

## 4. Start the Frontend Client

Install dependencies and start the React development server:

```bash
cd frontend
npm install
npm run start
```

Open your browser to **`http://localhost:3000`**.

## 5. Run Tests (Optional)

- **Backend**:
  ```bash
  cd backend
  mvn clean test
  ```
- **Frontend**:
  ```bash
  cd frontend
  npm test -- --watchAll=false
  ```
