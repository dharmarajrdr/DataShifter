# Data Validation

DataShifter supports automated **post-success data validation** on any workflow edge. After a source pipeline completes successfully, DataShifter runs `SELECT COUNT(*)` checks comparing source and target tables before starting the downstream pipeline.

---


## Required Permissions

| Action | Permission |
| :--- | :--- |
| Configure data validation test cases | `workflow:edit` (plus workflow-level `editorUserIds`) |
| Approve or Reject data validation | `workflow:run` (plus workflow-level `approverUserIds`) |

## Configuring Validation Test Cases

1. Open the **Workflow Builder** and click an edge connecting two pipelines.
2. Enable **Data Validation** in the Edge Inspector.
3. Click **Add Test Case** to open the **Data Validation Test Case Modal** and fill in the fields.
4. Save the test case. You can add multiple test cases to a single edge.

**Test Case Fields:**
- **Title:** Descriptive name for the check (e.g., `Users row count`).
- **Source (`SELECT COUNT(*)`):** Select the source table from the predecessor pipeline (with optional `WHERE` clause).
- **Target (`SELECT COUNT(*)`):** Select the corresponding target table (with optional `WHERE` clause).

---

## Mismatch Actions

Choose what happens if any test case reports a count mismatch (`sourceCount !== targetCount`) or query error:

| Action | Value | Behavior |
| :--- | :--- | :--- |
| **Don't proceed** | `FAIL_WORKFLOW` | Stops this path immediately if any test case count mismatches. |
| **Pause for human approval** | `PAUSE_FOR_APPROVAL` | Pauses the path (`WAITING_APPROVAL`) until an authorized approver clicks **Approve** or **Reject** in the Workflow Monitor. |
| **Warn & continue** | `WARN_AND_CONTINUE` | Logs a mismatch warning and proceeds to the downstream pipeline. |

---

## Approval Audit Trail

When an edge is configured with **Pause for human approval**:
- Users listed in **Data Validation Approvers** (under Workflow Settings → Permissions) can review the exact `sourceCount` vs. `targetCount` in the **Workflow Monitor** (`Test Case Results` tab or by clicking the edge badge).
- Clicking **Approve** resumes the downstream path; clicking **Reject** skips it.
- DataShifter records an audit trail on the edge displaying:
  - Resolution status (`APPROVED` or `REJECTED`)
  - Approver identity (`dataValidationResolvedBy`)
  - Timestamp (`dataValidationResolvedAt`)

## Visual Preview

See how the Edge Data Validation modal and Test Case Results tab look in the following screenshot:

![Screenshot: Edge Data Validation modal and Test Case Results tab](/docs/images/workflow-data-validation.png)
