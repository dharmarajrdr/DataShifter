import React, { useEffect, useState } from 'react';
import { createPortal } from 'react-dom';

const FORBIDDEN_SQL_REGEX = /(;|--|\/\*|\b(INSERT|UPDATE|DELETE|DROP|ALTER|TRUNCATE|CREATE|EXEC|EXECUTE|MERGE|GRANT|REVOKE)\b)/i;

const normalizeStr = (s) => (s || '').trim().replace(/\s+/g, ' ');
const normalizeWhere = (w) => {
  let n = normalizeStr(w);
  if (n.toUpperCase().startsWith('WHERE ')) n = n.slice(6).trim();
  return n.toLowerCase();
};

export const buildTestCaseKey = (tc) =>
  `${normalizeStr(tc.sourceTable).toLowerCase()}|${normalizeWhere(tc.sourceWhere)}|${normalizeStr(tc.targetTable).toLowerCase()}|${normalizeWhere(tc.targetWhere)}`;

const DataValidationTestCaseModal = ({
  isOpen,
  initialTestCase,
  existingTestCases = [],
  sourceTables = [],
  targetTables = [],
  onClose,
  onSave,
  onDelete,
}) => {
  const isEdit = Boolean(initialTestCase?.id);
  const [title, setTitle] = useState('');
  const [sourceTable, setSourceTable] = useState('');
  const [sourceWhere, setSourceWhere] = useState('');
  const [targetTable, setTargetTable] = useState('');
  const [targetWhere, setTargetWhere] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    if (isOpen) {
      setTitle(initialTestCase?.title || '');
      setSourceTable(initialTestCase?.sourceTable || '');
      setSourceWhere(initialTestCase?.sourceWhere || '');
      setTargetTable(initialTestCase?.targetTable || '');
      setTargetWhere(initialTestCase?.targetWhere || '');
      setError('');
    }
  }, [isOpen, initialTestCase]);

  if (!isOpen) return null;

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!title.trim()) return setError('Test case title is required.');
    if (!sourceTable.trim()) return setError('Source table is required.');
    if (!targetTable.trim()) return setError('Target table is required.');
    if (FORBIDDEN_SQL_REGEX.test(sourceWhere) || FORBIDDEN_SQL_REGEX.test(targetWhere)) {
      return setError('WHERE clause contains disallowed SQL keywords or characters.');
    }

    const candidate = {
      id: initialTestCase?.id || `tc-${Date.now()}-${Math.random().toString(36).slice(2, 7)}`,
      title: title.trim(),
      sourceTable: sourceTable.trim(),
      sourceWhere: sourceWhere.trim(),
      targetTable: targetTable.trim(),
      targetWhere: targetWhere.trim(),
    };

    const candidateKey = buildTestCaseKey(candidate);
    const duplicate = existingTestCases.find(
      (tc) => tc.id !== candidate.id && buildTestCaseKey(tc) === candidateKey
    );
    if (duplicate) {
      return setError(`A test case with the same source and target table/filter pair already exists ("${duplicate.title}").`);
    }

    onSave(candidate);
  };

  return createPortal(
    <div className="fixed inset-0 z-[9999] flex items-center justify-center bg-slate-900/50 backdrop-blur-xs p-4">
      <div className="bg-white border border-slate-200 rounded-2xl shadow-xl w-full max-w-lg overflow-hidden">
        <div className="flex items-center justify-between px-5 py-4 border-b border-slate-200 bg-slate-50">
          <div className="flex items-center gap-2">
            <i className="fa-solid fa-vial text-indigo-600 text-sm" aria-hidden="true" />
            <h3 className="text-sm font-semibold text-slate-900">
              {isEdit ? 'Edit Data Validation Test Case' : 'Add Data Validation Test Case'}
            </h3>
          </div>
          <button
            type="button"
            onClick={onClose}
            className="text-slate-400 hover:text-slate-600 cursor-pointer p-1"
            aria-label="Close modal"
          >
            <i className="fa-solid fa-xmark text-sm" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="p-5 space-y-4">
          {error && (
            <div className="p-3 rounded-lg bg-rose-50 border border-rose-200 text-xs text-rose-700">
              {error}
            </div>
          )}

          <div>
            <label className="block text-xs font-semibold text-slate-700 mb-1">
              Test Case Title <span className="text-rose-500">*</span>
            </label>
            <input
              type="text"
              value={title}
              onChange={(e) => setTitle(e.target.value)}
              placeholder="e.g., Verify migrated order count"
              className="w-full px-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
            />
          </div>

          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 space-y-2.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-500">Source (SELECT COUNT(*))</div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Source Table <span className="text-rose-500">*</span>
              </label>
              <select
                value={sourceTable}
                onChange={(e) => setSourceTable(e.target.value)}
                className="w-full px-3 py-2 text-xs bg-white border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
              >
                <option value="">Select source table...</option>
                {sourceTables.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
                {sourceTable && !sourceTables.includes(sourceTable) && (
                  <option value={sourceTable}>{sourceTable}</option>
                )}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Source WHERE Clause <span className="text-slate-400 font-normal">(optional)</span>
              </label>
              <input
                type="text"
                value={sourceWhere}
                onChange={(e) => setSourceWhere(e.target.value)}
                placeholder="e.g., status = 'COMPLETED'"
                className="w-full px-3 py-2 text-xs bg-white border border-slate-300 rounded-lg font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
              />
            </div>
          </div>

          <div className="p-3.5 rounded-xl bg-slate-50 border border-slate-200 space-y-2.5">
            <div className="text-[11px] font-bold uppercase tracking-wider text-slate-500">Target (SELECT COUNT(*))</div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Target Table <span className="text-rose-500">*</span>
              </label>
              <select
                value={targetTable}
                onChange={(e) => setTargetTable(e.target.value)}
                className="w-full px-3 py-2 text-xs bg-white border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
              >
                <option value="">Select target table...</option>
                {targetTables.map((t) => (
                  <option key={t} value={t}>{t}</option>
                ))}
                {targetTable && !targetTables.includes(targetTable) && (
                  <option value={targetTable}>{targetTable}</option>
                )}
              </select>
            </div>
            <div>
              <label className="block text-xs font-medium text-slate-700 mb-1">
                Target WHERE Clause <span className="text-slate-400 font-normal">(optional)</span>
              </label>
              <input
                type="text"
                value={targetWhere}
                onChange={(e) => setTargetWhere(e.target.value)}
                placeholder="e.g., ORDER_STATUS = 'COMPLETED'"
                className="w-full px-3 py-2 text-xs bg-white border border-slate-300 rounded-lg font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
              />
            </div>
          </div>

          <div className="flex items-center justify-between pt-2 border-t border-slate-200">
            <div>
              {isEdit && (
                <button
                  type="button"
                  onClick={() => onDelete?.(initialTestCase.id)}
                  className="px-3 py-2 rounded-lg border border-rose-200 text-xs font-medium text-rose-600 hover:bg-rose-50 cursor-pointer"
                >
                  Delete
                </button>
              )}
            </div>
            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={onClose}
                className="px-3.5 py-2 rounded-lg border border-slate-200 text-xs font-medium text-slate-600 hover:bg-slate-50 cursor-pointer"
              >
                Cancel
              </button>
              <button
                type="submit"
                className="px-4 py-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-xs font-medium text-white cursor-pointer"
              >
                {isEdit ? 'Save Changes' : 'Add Test Case'}
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>,
    document.body
  );
};

export default DataValidationTestCaseModal;
