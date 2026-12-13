import React from 'react';
import SearchableSelect from '../../common/forms/SearchableSelect';

export const SourceConnectionField = ({ id, adapter, adapterObj, config, setConfig, connections = [], errors = {} }) => {
  const isOracle = adapter.includes('oracle');
  const isSpanner = adapter.includes('spanner');
  const isBq = adapter.includes('bigquery');
  const isBt = adapter.includes('bigtable');
  const isAws = adapter.includes('s3') || adapter.includes('aws');
  const dbType = adapterObj?.dbType || (isOracle ? 'ORACLE' : isSpanner ? 'SPANNER' : isBq ? 'BIGQUERY' : isBt ? 'BIGTABLE' : isAws ? 'S3' : 'POSTGRESQL');
  const labelText = dbType === 'ORACLE' ? 'Oracle' : dbType === 'SPANNER' ? 'Spanner' : dbType === 'BIGQUERY' ? 'BigQuery' : dbType === 'BIGTABLE' ? 'BigTable' : dbType === 'S3' ? 'AWS' : 'PostgreSQL';

  const filtered = connections.filter((c) => {
    const t = (c.dbType || '').toUpperCase();
    return t === dbType || (dbType === 'POSTGRESQL' && t === 'POSTGRES');
  });

  return (
    <div id={id} className="p-3.5 bg-slate-50 border border-slate-200 rounded-xl space-y-2">
      <div className="flex items-center justify-between">
        <label className="block text-xs font-semibold text-slate-700">
          {labelText} Source Connection *
        </label>
        <span className="text-[11px] text-slate-500 font-medium">
          {filtered.length} {labelText} connection{filtered.length === 1 ? '' : 's'} available
        </span>
      </div>
      <div className="max-w-[320px]">
        <SearchableSelect
          id={`${id}-conn-select`}
          options={filtered.map((c) => ({ value: c.id, label: `${c.name} (${c.dbType})` }))}
          value={config.source || ''}
          onChange={(val) => setConfig({ ...config, source: val })}
          placeholder={`Select ${labelText} source connection...`}
          searchPlaceholder="Search connections..."
          hasError={Boolean(errors.source)}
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

export default SourceConnectionField;
