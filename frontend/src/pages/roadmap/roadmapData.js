export const ROADMAP_META = {
  version: 'v1.0',
  timeframe: 'Oct 2026 - Dec 2026',
  githubRepo: 'dharmarajrdr/DataShifter',
  title: 'DataShifter Platform — Capabilities & Roadmap',
  subtitle:
    'Living overview of completed platform capabilities and upcoming initiatives across releases.',
  confidentialNote:
    'Additional strategic initiatives are planned on the internal roadmap and are omitted here due to confidentiality.',
};

export const CONTRIBUTORS_FALLBACK = [
  {
    login: 'dharmarajrdr',
    avatar_url: 'https://github.com/dharmarajrdr.png',
    html_url: 'https://github.com/dharmarajrdr',
  },
];

export const DELIVERED_FEATURES = [
  {
    id: 'workflow-orchestration',
    title: 'Visual Workflow DAG & Data Validation',
    category: 'Orchestration',
    highlight: 'Core v1',
    description:
      'Multi-stage DAG builder with parallel execution, per-link failure strategies, post-success SELECT COUNT(*) data validation, and human-in-the-loop approval.',
  },
  {
    id: 'connections-schema',
    title: 'Connections & Schema Browser',
    category: 'Connectivity',
    highlight: 'Core v1',
    description:
      'Encrypted connection management, live connectivity testing, and interactive schema/table/column browsing for PostgreSQL and Oracle.',
  },
  {
    id: 'marketplace-sdk',
    title: 'Decoupled Adapter & UDF Marketplace',
    category: 'Extensibility',
    highlight: 'Core v1',
    description:
      'Pluggable Adapter SDK and UDF SDK with standalone marketplace installation, enabling custom readers, writers, and row-level transformations.',
  },
  {
    id: 'beetel-ai',
    title: 'Beetel AI Assistant',
    category: 'AI & Automation',
    highlight: 'Core v1',
    description:
      'Integrated AI assistant capable of inspecting schemas, generating pipelines/workflows, and executing platform actions via natural language.',
  },
  {
    id: 'live-monitoring',
    title: 'Real-Time Pipeline & Workflow Monitor',
    category: 'Observability',
    highlight: 'Core v1',
    description:
      'SSE-powered live metrics (rows/sec, progress, ETA), aggregated error logs, in-flight record previews, and checkpoint recovery.',
  },
  {
    id: 'pipeline-wizard-validation',
    title: 'Pipeline Wizard & Column Mapping Validation',
    category: 'Data Quality',
    highlight: 'Core v1',
    description:
      'Guided pipeline creation with automated NOT NULL enforcement, type compatibility checks, and upsert/insert-ignore/update-only write modes.',
  },
  {
    id: 'rbac-orgs',
    title: 'Multi-Tenant Orgs, Namespaces & RBAC',
    category: 'Security',
    highlight: 'Core v1',
    description:
      'Organization isolation, role-based access control, audit logging, and event-driven notifications.',
  },
];

export const PLANNED_FEATURES = [
  {
    id: 'system-status',
    title: 'System Status & Observability Dashboard',
    category: 'Observability',
    status: 'in-progress',
    horizon: 'v1.1',
    description:
      'Dedicated status-service with real-time SSE container health tracking, live log streaming in an Inspect drawer, and authenticated service restarts.',
  },

  {
    id: 'more-databases',
    title: 'Expanded Database & Cloud Connectors',
    category: 'Connectivity',
    status: 'in-progress',
    horizon: 'v1.1 - v1.2',
    description:
      'Native support for Google Spanner, Google Bigtable, MySQL, MongoDB, Snowflake, and Cloud Object Storage (S3 / GCS).',
  },
  {
    id: 'cdc-support',
    title: 'Full Change Data Capture (CDC)',
    category: 'Real-Time Sync',
    horizon: 'v1.1',
    description:
      'Production-grade low-latency CDC via Oracle GoldenGate Trail / LogMiner and PostgreSQL Logical Replication.',
  },
  {
    id: 'distributed-scaling',
    title: 'Distributed Horizontal Scaling',
    category: 'Scale & Performance',
    horizon: 'v2.0',
    description:
      'Scale beyond single-node execution to handle billions of records using partitioned Kafka workers and distributed compute.',
  },
  {
    id: 'complex-migrations',
    title: 'Complex Multi-Table Migrations',
    category: 'Transformations',
    horizon: 'v1.2',
    description:
      'Support for 1-to-N, N-to-1, and N-to-N mappings, cross-table joins, lookups, and automated schema evolution.',
  },
  {
    id: 'scheduling-sla',
    title: 'Cron Scheduling & SLA Alerting',
    category: 'Automation',
    horizon: 'v1.2',
    description:
      'Recurring pipeline/workflow schedules with latency thresholds, Slack/PagerDuty alerts, and automated retry policies.',
  },
  {
    id: 'data-lineage-governance',
    title: 'End-to-End Data Lineage & Governance',
    category: 'Compliance',
    horizon: 'v2.0',
    description:
      'Column-level lineage graphs, PII masking policies, and compliance export reports.',
  },
  {
    id: 'end-user-rollout',
    title: 'Production Rollout & Self-Service Onboarding',
    category: 'Go-To-Market',
    description:
      'Cloud deployment, self-service tenant provisioning, and guided onboarding so end users can access and run DataShifter in production.',
  },
  {
    id: 'schema-drift-healing',
    title: 'Automated Schema Drift Detection & Self-Healing',
    category: 'Resilience',
    description:
      'Detect upstream column/type changes in real time and automatically adapt mappings or alert owners before pipelines fail.',
  },
  {
    id: 'zero-downtime-cutover',
    title: 'Zero-Downtime Cutover & Checksum Verification',
    category: 'Migration',
    description:
      'Continuous shadow-syncing with row-level cryptographic checksums to guarantee 100% data parity before production cutover.',
  },
  {
    id: 'gitops-cli-terraform',
    title: 'CLI, Terraform Provider & GitOps Workflows',
    category: 'Developer Experience',
    description:
      'Define pipelines, workflows, and connections as code with version-controlled CI/CD deployments.',
  },
  {
    id: 'throughput-cost-estimator',
    title: 'Migration Throughput & Cost Estimator',
    category: 'Planning',
    description:
      'Simulate and estimate migration duration, worker sizing, and infrastructure cost prior to executing billion-row jobs.',
  },
];
