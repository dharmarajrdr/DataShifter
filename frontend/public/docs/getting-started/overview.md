# DataShifter Overview

**DataShifter** is an enterprise-grade distributed data migration and streaming platform designed for data engineers, DevOps teams, and database administrators.

## The Problem
Traditional data integration relies on brittle batch ETL scripts, tight coupling between connectors and execution clusters, and manual pipeline orchestration. Upgrading a single database driver or connector often requires restarting entire clusters, causing downtime and operational risk.

## The Solution
DataShifter eliminates pipeline downtime by pairing **dynamic, isolated adapter plugins** with **real-time Change Data Capture (CDC)** and a **visual drag-and-drop DAG workflow orchestrator**.

## Key Capabilities

| Capability | Description |
| :--- | :--- |
| **Pluggable Adapter Marketplace** | Install, upgrade, or remove connector JARs at runtime inside isolated `AdapterClassLoader` sandboxes without restarting clusters. Native support for Oracle, PostgreSQL, Kafka, and Filesystems (CSV, JSON, Parquet). |
| **Real-Time Streaming CDC** | Replicate transactional delta streams with sub-second latency using PostgreSQL WAL and Oracle GoldenGate logs, backed by Apache Kafka for exactly-once partitioned ordering and LSN/SCN checkpointing. |
| **Visual DAG Orchestration** | Design multi-stage pipelines in series or parallel on an interactive drag-and-drop canvas with topological cycle prevention and pre-run schema mapping validation. |
| **Live Operations & Observability** | Monitor throughput, lag, and node status in real time via Server-Sent Events (SSE) and Redis Pub/Sub, with centralized audit logging and role-based access control. |
| **AI-Powered Diagnostics (Beetel)** | Built-in AI assistant that analyzes pipeline failures, identifies root causes, and recommends remediation steps. |

## Architecture

DataShifter uses an asynchronous microservices topology orchestrated around Apache Kafka and Redis, decoupling API gateway traffic from distributed batch and streaming execution engines.

```mermaid
flowchart TD
    subgraph UI ["Frontend Client"]
        Client["Client UI (React 18 & Tailwind)"]
    end

    subgraph Ingress ["API Gateway Layer"]
        Gateway["API Gateway (Port 8080)"]
    end

    subgraph Services ["Core Microservices Layer"]
        AuthSvc["Auth Service (Port 8086)"]
        PipeSvc["Pipeline Service (Port 8082)"]
        MonSvc["Monitor Service (Port 8083)"]
        UdfSvc["UDF & Marketplace Service (Port 8088)"]
        AiSvc["Beetel AI Assistant (Port 8089)"]
    end

    subgraph EventAndState ["Event Bus & Storage"]
        Kafka["Apache Kafka (pipeline.jobs / pipeline.commands)"]
        Postgres[("PostgreSQL 15 (Metadata & Auth)")]
        Redis[("Redis 7 (Pub/Sub & Heartbeat Cache)")]
    end

    subgraph Engine ["Distributed Execution Engine (Port 8084)"]
        EE["Execution Engine Runner"]
        Classloader["Isolated AdapterClassLoader"]
        PoolMgr["Shared Hikari Connection Pool Manager"]

        subgraph Sandboxes ["Pluggable Adapter Sandboxes"]
            PGAdapter["PostgreSQL Reader / Writer / WAL CDC"]
            OracleAdapter["Oracle Reader / Writer / GoldenGate CDC"]
            KafkaAdapter["Kafka Producer Writer"]
            FSAdapter["Filesystem Writer (CSV / JSON / Parquet)"]
        end
    end

    Client -->|"HTTP / REST / SSE"| Gateway
    Gateway --> AuthSvc
    Gateway --> PipeSvc
    Gateway --> MonSvc
    Gateway --> UdfSvc
    Gateway --> AiSvc

    Services -->|"Publish Jobs & Commands"| Kafka
    Services -->|"Read / Write State"| Postgres
    Services -->|"Cache & Telemetry"| Redis

    Kafka -->|"Consume Jobs"| EE
    EE --> Classloader
    EE --> PoolMgr
    Classloader --> Sandboxes
    PoolMgr --> Sandboxes

    MonSvc -.->|"SSE Live Stream"| Client
```

## Platform Roadmap

Want to see what has already been delivered in DataShifter and what capabilities are coming next?  
Explore the [Platform Roadmap](/roadmap) for a live breakdown of completed features, upcoming database connectors, and scaling milestones.
