# Workflow Builder

The **Workflow Builder** is a visual Directed Acyclic Graph (DAG) editor for orchestrating multiple pipelines into sequential chains, parallel branches, or hybrid topologies.

---


## Required Permissions

| Action | Permission |
| :--- | :--- |
| View workflows | `workflow:view` |
| Create / Clone workflow | `workflow:create` |
| Edit workflow DAG & links | `workflow:edit` (plus workflow-level `editorUserIds`) |
| Delete workflow | `workflow:delete` |
| Manage workflow-level permissions | Workflow Creator only |

## Visual DAG Builder

Open any workflow in the builder to design its execution graph:
- **Add Steps:** Click **Add Step** to insert a pipeline node onto the canvas.
- **Connect Pipelines:** Drag or link from a source pipeline to a target pipeline to define execution order.
- **Parallel & Sequential Paths:**
  - **Sequential:** Connect `Pipeline A → Pipeline B → Pipeline C` to run stages one after another.
  - **Parallel:** Connect `Pipeline A → Pipeline B` and `Pipeline A → Pipeline C` to run `B` and `C` concurrently after `A` completes.
  - **Fan-in (Join):** Connect multiple upstream pipelines into a single downstream pipeline.

```mermaid
flowchart LR
  A["Pipeline A (Extract)"] --> B["Pipeline B (Users)"]
  A --> C["Pipeline C (Orders)"]
  B --> D["Pipeline D (Summary)"]
  C --> D
```

---

## Predecessor Failure Strategies

Select any connecting edge on the canvas to configure **On Predecessor Failure Strategy** in the Edge Inspector:

| Strategy | Behavior |
| :--- | :--- |
| **`STOP_WORKFLOW`** *(Default)* | Aborts the entire workflow and stops all running pipelines if the predecessor fails. |
| **`STOP_PIPELINE`** | Halts only the downstream pipeline (and its downstream steps) while allowing unrelated parallel branches to continue. |
| **`CONTINUE_PIPELINE`** | Ignores the predecessor failure and starts the downstream pipeline anyway. |

---

## Cloning Workflows

To duplicate an existing workflow without rebuilding it from scratch:
1. Open Workflow Settings.
2. Click **Clone Workflow**.
3. DataShifter creates a new workflow named `<Original Name> (Copy)` (or `(Copy 2)`, etc.) with cloned copies of all member pipelines, nodes, and edges.

---

## Workflow-Level Permissions

Manage fine-grained access control per workflow under `Workflow Settings` → `Permissions`:

| Permission Group | Capabilities |
| :--- | :--- |
| **Data Validation Approvers** | Users allowed to approve or reject data validation mismatches in the Workflow Monitor. |
| **Workflow Runners & Rerunners** | Users allowed to start, pause, resume, stop, or rerun the workflow. |
| **Workflow Editors** | Users allowed to edit workflow settings, canvas layout, and edge connections. |

> [!NOTE]
> The workflow creator is automatically included in permission groups unless explicitly modified.

## Visual Preview

See how the Visual Workflow DAG Builder arranges stages and connection links in the following screenshot:

![Screenshot: Visual Workflow DAG Builder](/docs/images/workflow-builder.png)
