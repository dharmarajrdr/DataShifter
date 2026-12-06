#!/usr/bin/env bash
# ==============================================================================
# clear_workflow_targets.sh — Truncate all target tables for a workflow's pipelines
#
# Usage:
#   ./clear_workflow_targets.sh <workflow-uuid> [-y|--yes]
# ==============================================================================

set -euo pipefail

if [ $# -lt 1 ]; then
  echo "Usage: $0 <workflow-uuid> [-y|--yes]" >&2
  exit 1
fi

WORKFLOW_ID="$1"
AUTO_YES="${2:-}"
PG_CONTAINER="backend-postgres-1"
ORACLE_CONTAINER="oracle-db"

echo "🔍 Fetching pipelines and target tables for workflow: ${WORKFLOW_ID}"

ROWS=$(docker exec "${PG_CONTAINER}" psql -U datashifter -d datashifter_db -t -A -F '|' -c "
SELECT DISTINCT
  p.id,
  p.name,
  COALESCE(c.db_type, 'ORACLE'),
  COALESCE(c.schema_name, ''),
  ttm.target_table
FROM workflow_nodes wn
JOIN pipelines p ON p.id = wn.pipeline_id
JOIN pipeline_tables pt ON pt.pipeline_id = p.id
JOIN target_table_mappings ttm ON ttm.pipeline_table_id = pt.id
LEFT JOIN connections c ON c.id = p.target_connection_id
WHERE wn.workflow_id = '${WORKFLOW_ID}'
ORDER BY p.name, ttm.target_table;
")

if [ -z "${ROWS}" ]; then
  echo "⚠️  No pipelines or target tables found for workflow ${WORKFLOW_ID}."
  exit 0
fi

echo ""
echo "📋 Target tables to truncate:"
echo "${ROWS}" | awk -F'|' '{ printf "  - [%s] %s -> %s%s\n", $3, $2, ($4 != "" ? $4"." : ""), $5 }'
echo ""

if [ "${AUTO_YES}" != "-y" ] && [ "${AUTO_YES}" != "--yes" ]; then
  read -r -p "Proceed with TRUNCATE CASCADE on all listed target tables? [y/N] " CONFIRM
  if [[ ! "${CONFIRM}" =~ ^[Yy]$ ]]; then
    echo "Cancelled."
    exit 0
  fi
fi

echo ""
while IFS='|' read -r PID PNAME DBTYPE SCHEMA TABLE; do
  [ -z "${TABLE}" ] && continue
  QUALIFIED="${TABLE}"
  if [ -n "${SCHEMA}" ] && [[ "${TABLE}" != *.* ]]; then
    QUALIFIED="${SCHEMA}.${TABLE}"
  fi

  if [ "${DBTYPE}" = "ORACLE" ]; then
    echo "🗑️  [ORACLE] Truncating ${QUALIFIED} (pipeline: ${PNAME})..."
    echo "TRUNCATE TABLE ${QUALIFIED} CASCADE;
EXIT;" | docker exec -i "${ORACLE_CONTAINER}" sqlplus -s DEV_USER/Dev123@FREEPDB1
  elif [ "${DBTYPE}" = "POSTGRESQL" ]; then
    echo "🗑️  [POSTGRESQL] Truncating ${QUALIFIED} (pipeline: ${PNAME})..."
    docker exec "${PG_CONTAINER}" psql -U datashifter -d datashifter_db -c "TRUNCATE TABLE ${QUALIFIED} CASCADE;"
  else
    echo "⚠️  Skipping unsupported db_type '${DBTYPE}' for ${QUALIFIED}"
  fi
done <<< "${ROWS}"

echo ""
echo "✅ Done. All target tables for workflow ${WORKFLOW_ID} have been cleared."
