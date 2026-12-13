import React from 'react';
import SearchableSelect from '../../common/forms/SearchableSelect';

/**
 * Filtered Connection selector for Relational & GCP targets (<= 100 lines).
 */
export const TargetConnectionField = ({ id, adapter, config, setConfig, connections = [], errors = {} }) => {
  const isOracle = adapter === 'oracle-writer' || adapter.includes('oracle');
  const isSpanner = adapter.includes('spanner');
  const isBq = adapter.includes('bigquery');
  const isBt = adapter.includes('bigtable');
  const labelText = isOracle ? 'Oracle' : isSpanner ? 'Spanner' : isBq ? 'BigQuery' : isBt ? 'BigTable' : 'PostgreSQL';
  const targetType = isOracle ? 'ORACLE' : isSpanner ? 'SPANNER' : isBq ? 'BIGQUERY' : isBt ? 'BIGTABLE' : 'POSTGRESQL';

  const filtered = connections.filter((c) => {
    const t = (c.dbType || '').toUpperCase();
    return t === targetType || (targetType === 'POSTGRESQL' && t === 'POSTGRES');
  });

  return (
    <div id={id} className="p-3.5 bg-slate-50 border border-slate-200 rounded-xl space-y-2">
      <div className="flex items-center justify-between">
        <label className="block text-xs font-semibold text-slate-700">
          {labelText} Target Connection *
        </label>
        <span className="text-[11px] text-slate-500 font-medium">
          {filtered.length} {labelText} connection{filtered.length === 1 ? '' : 's'} available
        </span>
      </div>
      <div className="max-w-[320px]">
        <SearchableSelect
          id={`${id}-conn-select`}
          options={filtered.map((c) => ({ value: c.id, label: `${c.name} (${c.dbType})` }))}
          value={config.target || ''}
          onChange={(val) => setConfig({ ...config, target: val })}
          placeholder={`Select ${labelText} target connection...`}
          searchPlaceholder="Search connections..."
          hasError={Boolean(errors.target)}
        />
      </div>
      {filtered.length === 0 && (
        <p className="text-[11px] text-amber-600">
          No {labelText} connections configured. Create one in Connections.
        </p>
      )}
    </div>
  );
};

export default TargetConnectionField;
