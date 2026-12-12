<div align="center">

  # DataShifter

  *Next-generation distributed data migration platform with pluggable adapters, visual DAG orchestration, and AI-powered diagnostics.*

  <p align="center">
    <a href="https://github.com/dharmarajrdr/DataShifter/releases/tag/v0.1.0"><img src="https://img.shields.io/badge/version-v0.1.0-blue.svg?style=flat-square" alt="Version" /></a>
    <a href="https://github.com/dharmarajrdr/DataShifter/actions"><img src="https://img.shields.io/badge/build-passing-brightgreen.svg?style=flat-square" alt="Build Status" /></a>
    <a href="https://github.com/dharmarajrdr/DataShifter/blob/main/LICENSE"><img src="https://img.shields.io/badge/license-Apache%202.0-blue.svg?style=flat-square" alt="License" /></a>
    <img src="https://img.shields.io/badge/Spring%20Boot-3.2-6DB33F.svg?style=flat-square&logo=springboot" alt="Spring Boot" />
    <img src="https://img.shields.io/badge/React-18-61DAFB.svg?style=flat-square&logo=react" alt="React" />
    <img src="https://img.shields.io/badge/Apache%20Kafka-3.x-231F20.svg?style=flat-square&logo=apachekafka" alt="Apache Kafka" />
    <img src="https://img.shields.io/badge/PostgreSQL-15-4169E1.svg?style=flat-square&logo=postgresql" alt="PostgreSQL" />
  </p>

  <p align="center">
    <a href="#getting-started"><strong>Quick Start</strong></a> •
    <a href="#tech-stack"><strong>Tech Stack</strong></a> •
    <a href="https://github.com/dharmarajrdr/DataShifter/issues/new?template=bug_report.md"><strong>Report Bug</strong></a> •
    <a href="https://github.com/dharmarajrdr/DataShifter/issues/new?template=feature_request.md"><strong>Request Feature</strong></a>
  </p>

</div>

---

**DataShifter** is an enterprise-grade distributed data migration and streaming platform designed for data engineers, DevOps teams, and database administrators. It eliminates pipeline downtime and brittle batch ETL scripts by pairing dynamic, isolated adapter plugins with real-time Change Data Capture (CDC), custom Java UDF transformations, and an intuitive drag-and-drop DAG workflow orchestrator.

### Why DataShifter?
- **Zero-Downtime Extensibility**: Install, upgrade, or remove data connector JARs on the fly without restarting execution clusters.
- **Sub-Second Streaming CDC**: Ingest and replicate transactional delta streams directly from database write-ahead logs.
- **Visual DAG Orchestration**: Design complex multi-stage pipeline sequences with live dependency cycle validation.
- **AI-Powered Diagnostics**: Built-in intelligent assistant (**Beetel**) provides automated error root-cause analysis, Mermaid architecture diagrams, and session history.

---

## Features

#### Pluggable Adapter Marketplace
- **Dynamic ClassLoader Isolation**: Load custom connector JARs inside secure, sandboxed execution boundaries.
- **Pre-Built Enterprise Adapters**: Native high-throughput connectors for PostgreSQL, Oracle, Google Cloud Spanner (with local emulator support), and Apache Kafka.
- **In-App Marketplace Hub**: Discover, install, and manage adapter artifacts with dependency locking.

#### Real-Time Streaming CDC & Custom UDFs
- **WAL & Log Scraping**: Transactional change-data replication using PostgreSQL WAL CDC.
- **Event Segregation & Ordering**: Partitioned message queuing backed by Apache Kafka.
- **Custom Java UDFs**: Upload, compile, and attach custom Java User-Defined Functions (`udf-service`) to transform records in flight.

#### Visual DAG Workflow Orchestration
- **Interactive DAG Canvas**: Connect pipelines in series or parallel using a modern drag-and-drop interface.
- **Topological Cycle Prevention**: Real-time graph inspection catches circular references before execution starts.
- **Granular Pre-Run Validation**: Node-level schema mapping validation prevents unmapped non-nullable column failures.

#### Live Operations, RBAC & Billing
- **Real-Time Monitoring**: Live throughput, lag, and error logs powered by Server-Sent Events (SSE) and Redis Pub/Sub.
- **Organization & RBAC**: Multi-tenant organizations with role-based access control, member invitations, and plan quotas for pipelines, workflows, and connections.
- **Bulk Garbage Collection**: Clean up organization resources safely from Settings when resetting environments.

---

## Getting Started

### Prerequisites
Ensure the following tools are installed on your host:
- **Docker Engine** (v24.0+) & **Docker Compose** (v2.20+)
- **Node.js** (v18+) & **npm** (v9+)

### Quick Start

1. **Clone the repository**:
   ```bash
   git clone https://github.com/dharmarajrdr/DataShifter.git
   cd DataShifter
   ```

2. **Run the setup script**:
   ```bash
   ./setup.sh
   ```
   This pre-flight script will:
   - Verify `docker`, `node`, and `npm` are installed
   - Configure `datashifter-start`, `datashifter-stop`, `datashifter-status`, and `datashifter-logs` aliases in `~/.zshrc`
   - Install frontend dependencies (`npm install`) if needed
   - Copy `backend/.env.example` to `backend/.env`, prompt for your MDR database credentials (`DS_DB_USERNAME`, `DS_DB_PASSWORD`), and generate a random 256-bit `DS_JWT_SECRET`

3. **Reload your shell & start the platform**:
   ```bash
   source ~/.zshrc
   datashifter-start
   ```
   This boots all backend microservices, infrastructure containers, and the React frontend, then opens `http://localhost:3000` in Chrome.

4. **Explore the Documentation first**:
   Once the platform is running, open **[http://localhost:3000/docs](http://localhost:3000/docs)** to walk through the built-in Getting Started guide (including CLI commands and service ports), Connections & Pipelines setup, Workflows & Monitoring, Marketplace, AI Assistant, and API Reference.

---

## Tech Stack

| Domain | Technologies |
| :--- | :--- |
| **Frontend** | React 18, Tailwind CSS, React Router v6, React Flow (DAG), Mermaid, KaTeX |
| **Backend Services** | Java 17, Spring Boot 3.2, Spring Cloud Gateway, Hibernate/JPA |
| **Messaging & Events** | Apache Kafka (Event Sourcing), Redis 7 (Pub/Sub, Caching) |
| **Data Stores** | PostgreSQL 15 (Metadata & Auth), Oracle, Google Cloud Spanner |
| **Adapter Framework** | Custom Isolation ClassLoaders, HikariCP Shared Pools |
| **Testing & CI/CD** | JUnit 5, Mockito, Jest, React Testing Library, GitHub Actions |

---

## Contributing

Contributions are welcome! Please follow these steps before submitting a pull request:

1. **Fork** the repository and clone your fork.
2. Create a topic branch: `git checkout -b feature/amazing-feature`.
3. Ensure all tests pass:
   - Backend: `mvn clean test`
   - Frontend: `npm test -- --watchAll=false`
4. Commit your changes: `git commit -m "feat: add amazing feature"`.
5. Push to your branch: `git push origin feature/amazing-feature`.
6. Open a **Pull Request** targeting the `develop` branch.
