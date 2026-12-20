# Deployment Groups

DataShifter separates **control-plane** orchestration (UI, API, validation, and scheduling) from **data-plane** execution (`execution-engine` worker nodes). **Deployment Groups** let you organize `execution-engine` workers into logical pools and control how pipelines and workflows are deployed, executed, and failed over.

---

## Overview: Deployment Groups & Worker Nodes

A **Deployment Group** is a named pool of `execution-engine` worker nodes.

- **`Default` Group**: Every DataShifter installation includes a built-in `Default` deployment group. Any `execution-engine` node that registers without an explicit group assignment joins `Default`.
- **Custom Groups (e.g. `ABC`)**: You can create custom deployment groups to isolate workloads by environment, region, network zone, or customer tenant (for example, `ABC`, `prod-eu`, or `on-prem-finance`).

When you deploy a pipeline or workflow, you target a specific Deployment Group. Any healthy `execution-engine` node in that group can pick up and execute the workload.

---

## Connecting Remote `execution-engine` Nodes

You can run `execution-engine` workers anywhere—on-premises, in a private VPC, or across cloud regions—and connect them to your DataShifter control plane.

### Registration Parameters

To register a remote worker node, provide:

| Parameter | Description |
| :--- | :--- |
| **IP / Hostname** | Reachable IP address or DNS name of the `execution-engine` node |
| **Port** | The port exposed by the `execution-engine` service |
| **Token** | Authentication token used to pair the worker with the control plane |
| **Deployment Group** | Target group name (defaults to `Default` if omitted) |

### Standalone Docker Deployment

You can deploy a standalone `execution-engine` node using the Docker image:

```bash
docker run -d \
  --name datashifter-worker-1 \
  -p 8081:8081 \
  -e ENGINE_GROUP=ABC \
  -e ENGINE_TOKEN=your-registration-token \
  -e CONTROL_PLANE_URL=https://datashifter.example.com \
  datashifter/execution-engine:latest
```

Once started, register the node's IP, port, and token in the DataShifter UI (or via the Deployment Groups settings) to bring it online.

---

## Communication Modes: Pull vs. Push

Deployment Groups support two communication modes between the control plane and `execution-engine` nodes:

| Mode | Default | How It Works | Best For |
| :--- | :--- | :--- | :--- |
| **Pull** | **Yes** | `execution-engine` nodes poll the control plane for deployed jobs, heartbeats, and state updates. | Workers behind NAT/firewalls where inbound connections from the control plane are blocked. |
| **Push** | No | The control plane pushes job assignments and commands directly to the worker's IP and port. | Low-latency dispatch in flat/routable networks where the control plane can reach workers directly. |

---

## Deploy & Undeploy Lifecycle

Pipelines and workflows follow a strict lifecycle when deployed to a Deployment Group:

```text
DRAFT ──▶ VALIDATED ──▶ DEPLOYED ──▶ RUNNING ──▶ STOPPED / COMPLETED / FAILED
```

1. **`DRAFT`**: Initial editable state while designing the pipeline or workflow.
2. **`VALIDATED`**: Schema, connection, and configuration checks have passed.
3. **`DEPLOYED`**: The artifact is locked and published to the target Deployment Group.
   - **Read-Only Lock**: While in `DEPLOYED` (or `RUNNING`) state, the pipeline or workflow is **read-only** to prevent configuration drift during execution.
4. **`RUNNING`**: An `execution-engine` node in the target group is actively executing the workload.
5. **`STOPPED` / `COMPLETED` / `FAILED`**: Terminal or paused execution states.

### Undeploying & Checkpoint Clearing

To edit a `DEPLOYED` pipeline or workflow, you must **Undeploy** it first:

- Undeploying transitions the pipeline or workflow back to an editable state and releases it from the Deployment Group.
- **Checkpoint Clearing**: Undeploying **clears saved execution checkpoints** for that deployment. The next time you deploy and run it, execution starts fresh rather than resuming from a prior checkpoint.

---

## Local Multi-Node Failover Testing with Docker Compose

You can test multi-node execution and automatic failover locally by scaling `execution-engine` with Docker Compose:

1. **Start the stack with 3 worker nodes**:

   ```bash
   docker compose up -d --scale execution-engine=3
   ```

2. **Verify all 3 `execution-engine` nodes** appear healthy in the `Default` (or configured) Deployment Group.
3. **Deploy and start** a pipeline or workflow so one of the workers picks it up.
4. **Simulate a node failure** by killing the active worker container:

   ```bash
   docker kill <execution-engine-container-id>
   ```

5. **Observe failover**: Once the missed heartbeats are detected, the remaining healthy `execution-engine` nodes in the Deployment Group can take over execution.
