# Live Monitoring

The **Pipeline & Workflow Monitor** provides real-time visibility into running workflows, individual pipeline progress, data validation gates, and aggregated error logs.

---


## Required Permissions

| Action | Permission |
| :--- | :--- |
| View live monitor | `monitor:view` |
| View aggregated error logs | `monitor:view_errors` |
| View pipeline / workflow details | `pipeline:view` / `workflow:view` |

## Real-Time SSE Metrics

When a workflow is `RUNNING` or `PAUSED`, the [Workflow Monitor](/workflows/:id/monitor) subscribes to Server-Sent Events (SSE) on:
- `workflow:{workflowId}` — Workflow-level status transitions and edge validation updates.
- `pipeline:{pipelineId}` — Per-pipeline live metrics for every member node.

Live metrics updated in real time include:
- **Overall Progress (%)** across all workflow nodes
- **Rows Processed** and **Throughput (rows/sec)**
- **Estimated Time Remaining (ETA)**
- **Active Pipeline Status** (`RUNNING`, `PAUSED`, `COMPLETED`, `ERRORED`)

If the SSE connection drops, the monitor automatically attempts to reconnect and provides a manual **Retry** control if retries are exhausted.

---

## Monitor Tabs

| Tab | Description |
| :--- | :--- |
| **Execution Chain** | Visual DAG view showing live node progress, status badges, and interactive edge status icons. |
| **Test Case Results** | Displays all configured `SELECT COUNT(*)` data validation test cases across edges, their `PASSED` / `FAILED` / `WAITING_APPROVAL` / `NOT YET RUN` status, and **Approve / Reject** controls for approvers. |
| **Error Logs** | Aggregated error logs across all member pipelines with filtering by pipeline, error type, and search text, plus a **Clear Logs** action. |

---

## Edge Status Icons

In the **Execution Chain** view, edges with data validation enabled display status badges reflecting their current state:
- **Passed / Approved** (green) — Validation succeeded or was manually approved.
- **Waiting Approval** (amber) — Mismatch detected; paused for an approver's decision.
- **Failed / Rejected** (red) — Validation failed or was manually rejected.
- **Not Yet Run** (gray) — Predecessor pipeline has not completed yet.
