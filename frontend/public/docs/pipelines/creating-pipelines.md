# Creating Pipelines

Build a data pipeline in DataShifter using the **5-step Pipeline Creation Wizard** (`PipelineWizardPage`), then configure column mappings, filters, and transformations on the **Column Mapping** page (`ColumnMappingPage`).

## Required Permissions

| Action | Permission |
| :--- | :--- |
| View pipelines | `pipeline:view` |
| Create pipeline | `pipeline:create` |
| Edit column mappings | `pipeline:column-mapping` or `pipeline:edit` |

---

## 5-Step Pipeline Creation Wizard

1. **Basics**
   - Enter the pipeline name and select a **Namespace** (or click to create a new namespace inline).
2. **Source**
   - Select a **Source Adapter** and a configured **Source Connection** (e.g., PostgreSQL or Oracle).
3. **Target**
   - Select a **Target Adapter** and a configured **Target Connection**.
4. **Entities (Table Pairs)**
   - Select source tables and pair them with target tables.
   - Use **Smart order** or reorder selected tables to control execution order (e.g., parent tables before child tables).
5. **Review**
   - Verify the namespace, source/target connections, and table pairs, then click **Create pipeline**.

---

## Column Mapping, Filters & Transformations

After creating a pipeline, open its **Column Mapping** page to configure how data moves from source to target:

- **Auto-Map:** Click **Auto-Map** in the header to automatically match source and target columns by name.
- **Drag-and-Drop Mapping:** Drag a source column to a target column on the mapping board.
- **Column Transformations:** Click any mapping line to open the **Transform Panel** and apply transformation functions to the mapped value.
- **System Values & UDFs:** Add target-only system values (e.g., timestamps or constants) or User-Defined Functions (`UDF`) directly to target columns.
- **Source Filters:** Click a source table's filter button to open the **Filter Panel** and restrict which rows are read from the source.
- **Save & Validate:** Click **Save** to persist changes, and **Validate** to run pre-execution checks. The stats bar tracks total mappings, active filters, and any unmapped `NOT NULL` target columns.

## Required Permissions

| Action | Permission |
| :--- | :--- |
| View pipelines | `pipeline:view` |
| Create pipeline | `pipeline:create` |
| Edit pipeline & filters | `pipeline:edit` |
| Configure column mappings | `pipeline:column-mapping` |
