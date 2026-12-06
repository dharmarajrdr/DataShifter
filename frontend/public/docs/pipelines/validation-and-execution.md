# Validation & Execution

Before a pipeline runs, DataShifter validates its mappings, UDF references, and data types. During execution, you can control how records are written and manage the pipeline lifecycle (run, pause, stop).

---


## Required Permissions

| Action | Permission |
| :--- | :--- |
| Validate pipeline | `pipeline:edit` |
| Start / Resume pipeline | `pipeline:run` |
| Pause pipeline | `pipeline:pause` |
| Stop pipeline | `pipeline:stop` |

## Validation Chain

`PipelineValidationChain` runs three sequential validation steps in order and **short-circuits** at the first step that reports errors:

```mermaid
flowchart LR
  S1["1. Column Mapping\n(NOT NULL & PKs)"] --> S2["2. UDF Reference\n(UDF existence)"] --> S3["3. Data Type\n(Type compatibility)"]
```

| Order | Step | What It Checks |
| :--- | :--- | :--- |
| **1** | **Column Mapping** (`ColumnMappingValidationStep`) | Ensures all required target `NOT NULL` columns are mapped, and primary key columns are mapped when using `UPSERT` or `UPDATE_ONLY`. |
| **2** | **UDF Reference** (`UdfReferenceValidationStep`) | Verifies that any User-Defined Functions (`UDF`) referenced in column transformations exist and are valid. |
| **3** | **Data Type** (`ColumnDataTypeValidationStep`) | Checks source-to-target column data type compatibility using database dialects and resolved transformation output types. |

> **Tip:** Click **Validate** on the **Column Mapping** page to run this chain before starting a pipeline.

---

## Write Modes

Each pipeline (and table pair) supports the following write modes:

| Write Mode | Behavior | Primary Key Required? |
| :--- | :--- | :--- |
| **`UPSERT`** *(Default)* | Inserts new rows and updates existing rows matching the primary key. | Yes |
| **`INSERT_IGNORE`** | Inserts new rows and skips rows that conflict with existing primary/unique keys. | Recommended |
| **`INSERT_ONLY`** | Inserts all rows; fails if a duplicate key conflict occurs. | No |
| **`UPDATE_ONLY`** | Updates existing rows matching the primary key; does not insert new rows. | Yes |

---

## Running, Pausing & Stopping Pipelines

Manage execution from the **Pipeline Dashboard**:

- **Run / Start:** Begins migrating data across the configured table pairs in execution order.
- **Pause:** Temporarily suspends active processing while preserving state so the pipeline can be resumed later.
- **Stop:** Halts pipeline execution cleanly.

## Visual Preview

See how column mappings and NOT NULL validation errors appear in the following screenshot:

![Screenshot: Column mapping and validation errors](/docs/images/pipeline-mapping.png)
