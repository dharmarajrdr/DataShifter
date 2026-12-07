import React, { useState } from 'react';
import { DB_TYPES } from './connectionFormConstants';
import ConnectionDbIcon from './ConnectionDbIcon';

export const ConnectionFormFields = ({ form, set, onDbTypeChange, fieldConfig, isEdit }) => {
  const [dbMenuOpen, setDbMenuOpen] = useState(false);
  const [keyFileName, setKeyFileName] = useState('');
  const [keyFileError, setKeyFileError] = useState('');
  const selectedDb = DB_TYPES.find((d) => d.value === form.dbType) || DB_TYPES[0];

  return (
    <div className="space-y-4">
      <div className="relative">
        <label className="block text-xs font-semibold text-slate-700 mb-1.5">Connector / Storage type <span className="text-rose-500">*</span></label>
        <button
          type="button"
          onClick={() => setDbMenuOpen((v) => !v)}
          onBlur={() => setTimeout(() => setDbMenuOpen(false), 180)}
          className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-xl flex items-center justify-between hover:border-indigo-300 focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500 cursor-pointer"
        >
          <span className="flex items-center gap-2.5">
            <ConnectionDbIcon dbType={selectedDb.value} className="!w-7 !h-7 !rounded-md" />
            <span className="font-semibold text-slate-800">{selectedDb.label}</span>
          </span>
          <i className={`fa-solid fa-chevron-${dbMenuOpen ? 'up' : 'down'} text-[10px] text-slate-400`} aria-hidden="true" />
        </button>

        {dbMenuOpen && (
          <div className="absolute z-30 mt-1.5 w-full bg-white border border-slate-200 rounded-xl shadow-xl py-1 max-h-60 overflow-y-auto divide-y divide-slate-100">
            {DB_TYPES.map((db) => {
              const active = db.value === form.dbType;
              return (
                <button
                  key={db.value}
                  type="button"
                  onMouseDown={(e) => {
                    e.preventDefault();
                    onDbTypeChange(db.value);
                    setDbMenuOpen(false);
                  }}
                  className={`w-full px-3 py-2 text-xs flex items-center justify-between hover:bg-indigo-50/70 cursor-pointer ${
                    active ? 'bg-indigo-50/50' : ''
                  }`}
                >
                  <span className="flex items-center gap-2.5">
                    <ConnectionDbIcon dbType={db.value} className="!w-7 !h-7 !rounded-md" />
                    <span className={`font-medium ${active ? 'text-indigo-700 font-semibold' : 'text-slate-800'}`}>
                      {db.label}
                    </span>
                  </span>
                  {active && <i className="fa-solid fa-check text-indigo-600 text-[11px]" aria-hidden="true" />}
                </button>
              );
            })}
          </div>
        )}
      </div>

      <div>
        <label className="block text-xs font-semibold text-slate-700 mb-1">Connection name <span className="text-rose-500">*</span></label>
        <input value={form.name} onChange={(e) => set('name', e.target.value)} placeholder={`e.g., ${form.dbType === 'SPANNER' ? 'Spanner US-East' : 'PostgreSQL production'}`} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
      </div>

      {form.dbType === 'SPANNER' ? (
        <div className="grid grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">GCP Project ID <span className="text-rose-500">*</span></label>
            <input value={form.spannerProjectId || ''} onChange={(e) => set('spannerProjectId', e.target.value)} placeholder="e.g., my-gcp-project" className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Instance ID <span className="text-rose-500">*</span></label>
            <input value={form.spannerInstanceId || ''} onChange={(e) => set('spannerInstanceId', e.target.value)} placeholder="e.g., test-instance" className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
        </div>
      ) : (
        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.hostLabel} <span className="text-rose-500">*</span></label>
          <input value={form.host} onChange={(e) => set('host', e.target.value)} placeholder={fieldConfig.hostPlaceholder} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          {fieldConfig.hostHint && <p className="text-[10px] text-slate-400 mt-1">{fieldConfig.hostHint}</p>}
        </div>
      )}

      {fieldConfig.showPort ? (
        <div className="grid grid-cols-3 gap-3">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">Port <span className="text-rose-500">*</span></label>
            <input type="number" value={form.port} onChange={(e) => set('port', parseInt(e.target.value, 10) || '')} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
          <div className="col-span-2">
            <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.databaseLabel} <span className="text-rose-500">*</span></label>
            <input value={form.databaseName} onChange={(e) => set('databaseName', e.target.value)} placeholder={fieldConfig.databasePlaceholder} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
        </div>
      ) : (
        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.databaseLabel} <span className="text-rose-500">*</span></label>
          <input value={form.databaseName} onChange={(e) => set('databaseName', e.target.value)} placeholder={fieldConfig.databasePlaceholder} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
        </div>
      )}

      {fieldConfig.showSchema && (
        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.schemaLabel}</label>
          <input value={form.schemaName} onChange={(e) => set('schemaName', e.target.value)} placeholder={fieldConfig.schemaPlaceholder} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
        </div>
      )}

      {fieldConfig.showCredentials && (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.usernameLabel || 'Username'} {!isEdit && <span className="text-rose-500">*</span>}</label>
            <input value={form.username} onChange={(e) => set('username', e.target.value)} placeholder={fieldConfig.usernamePlaceholder || 'db_user'} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">{fieldConfig.passwordLabel || 'Password'} {!isEdit && <span className="text-rose-500">*</span>}</label>
            <input type="password" value={form.password} onChange={(e) => set('password', e.target.value)} placeholder={isEdit ? '(keep current)' : (fieldConfig.passwordPlaceholder || 'Enter password')} className="w-full px-3 py-2 text-xs bg-white border border-slate-200 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500" />
          </div>
        </div>
      )}

      {fieldConfig.showServiceAccountKey && (
        <div>
          <label className="block text-xs font-semibold text-slate-700 mb-1">
            Service account JSON key <span className="text-slate-400 font-normal">(optional — uses ADC if omitted)</span>
          </label>
          <label className="flex items-center justify-between gap-3 px-3.5 py-2.5 rounded-xl border border-dashed border-slate-300 bg-slate-50/70 hover:border-indigo-400 hover:bg-indigo-50/30 cursor-pointer transition-colors">
            <div className="flex items-center gap-2.5 min-w-0">
              <i className={`fa-solid ${keyFileName ? 'fa-circle-check text-emerald-600' : 'fa-file-arrow-up text-slate-400'} text-sm`} aria-hidden="true" />
              <span className="text-xs text-slate-700 truncate">
                {keyFileName ? `Loaded: ${keyFileName}` : (isEdit ? 'Upload new .json key (keep current if omitted)' : 'Choose service-account.json file...')}
              </span>
            </div>
            <span className="px-2.5 py-1 rounded-lg bg-white border border-slate-200 text-[11px] font-semibold text-slate-700 shrink-0">
              Browse
            </span>
            <input
              type="file"
              accept=".json,application/json"
              className="hidden"
              onChange={(e) => {
                const file = e.target.files?.[0];
                if (!file) return;
                const reader = new FileReader();
                reader.onload = (ev) => {
                  const raw = String(ev.target?.result || '');
                  try {
                    const parsed = JSON.parse(raw);
                    if (
                      parsed.type !== 'service_account' ||
                      !parsed.project_id ||
                      !parsed.private_key ||
                      !parsed.client_email
                    ) {
                      setKeyFileError('Invalid GCP service account JSON (must contain type="service_account", project_id, client_email, and private_key).');
                      setKeyFileName('');
                      set('password', '');
                      return;
                    }
                    setKeyFileError('');
                    set('password', raw);
                    setKeyFileName(file.name);
                  } catch {
                    setKeyFileError('Invalid JSON file. Please upload a valid GCP service account key.');
                    setKeyFileName('');
                    set('password', '');
                  }
                };
                reader.readAsText(file);
              }}
            />
          </label>
          {keyFileError && <p className="text-[11px] text-rose-600 mt-1">{keyFileError}</p>}
        </div>
      )}
    </div>
  );
};

export default ConnectionFormFields;
