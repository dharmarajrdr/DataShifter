import React, { useEffect, useState } from 'react';
import { Button } from '../common';
import { authApi, workflowApi } from '../../services/api';
import { useNotification } from '../../contexts/NotificationContext';

const PERMISSION_GROUPS = [
  {
    key: 'approverUserIds',
    title: 'Data Validation Approvers',
    desc: 'Users allowed to approve or reject data validation failures.',
  },
  {
    key: 'runnerUserIds',
    title: 'Workflow Runners & Rerunners',
    desc: 'Users allowed to start, pause, resume, stop, or rerun this workflow.',
  },
  {
    key: 'editorUserIds',
    title: 'Workflow Editors',
    desc: 'Users allowed to edit workflow settings, canvas, and connection links.',
  },
];

const getInitials = (m) => {
  const name = m?.fullName || m?.email || '?';
  const parts = name.trim().split(/\s+/);
  if (parts.length >= 2) return (parts[0][0] + parts[1][0]).toUpperCase();
  return name.slice(0, 2).toUpperCase();
};

const MAX_VISIBLE_AVATARS = 8;

const arraysEqual = (a = [], b = []) =>
  a.length === b.length && a.every((v, i) => v === b[i]);

const PermissionGroupCard = ({
  group,
  selectedIds,
  originalIds,
  creatorId,
  membersMap,
  saving,
  onAdd,
  onRemove,
  onSaveSection,
}) => {
  const [showAddInput, setShowAddInput] = useState(false);
  const [search, setSearch] = useState('');
  const [results, setResults] = useState([]);

  useEffect(() => {
    if (!showAddInput) return;
    let cancelled = false;
    const timer = setTimeout(() => {
      authApi
        .getMembers(search.trim(), 0, 20)
        .then((res) => {
          if (cancelled) return;
          const list = res?.data?.members || res?.data?.content || res?.data || [];
          setResults(Array.isArray(list) ? list : []);
        })
        .catch(() => {
          if (!cancelled) setResults([]);
        });
    }, 150);
    return () => {
      cancelled = true;
      clearTimeout(timer);
    };
  }, [search, showAddInput]);

  const available = results.filter((m) => !selectedIds.includes(m.id || m.userId));
  const hasChanges = !arraysEqual(selectedIds, originalIds);

  return (
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs space-y-4">
      <div className="flex items-start justify-between gap-4">
        <div>
          <h3 className="text-sm font-semibold text-slate-900">{group.title}</h3>
          <p className="text-xs text-slate-500 mt-0.5">{group.desc}</p>
        </div>

        {hasChanges && (
          <Button variant="primary" size="sm" disabled={saving} onClick={onSaveSection}>
            {saving ? 'Saving...' : 'Save Permissions'}
          </Button>
        )}
      </div>

      {/* Authorized user avatars row + '+' button */}
      <div className="flex flex-wrap items-center gap-2">
        {selectedIds.slice(0, MAX_VISIBLE_AVATARS).map((uid) => {
          const m = membersMap[uid];
          const isCreator = creatorId && uid === creatorId;
          const label = `${m ? `${m.fullName || m.email}${m.email && m.fullName ? ` (${m.email})` : ''}` : uid}${isCreator ? ' (Creator)' : ''}`;
          return (
            <div
              key={uid}
              title={label}
              className="group relative inline-flex items-center justify-center w-9 h-9 rounded-full bg-indigo-50 border border-indigo-200 text-indigo-700 text-xs font-bold select-none"
            >
              {getInitials(m || { email: uid })}
              {!isCreator && (
                <button
                  type="button"
                  onClick={() => onRemove(uid)}
                  title={`Remove ${label}`}
                  className="hidden group-hover:flex absolute -top-1 -right-1 w-4 h-4 rounded-full bg-rose-600 text-white text-[9px] items-center justify-center cursor-pointer shadow"
                >
                  ×
                </button>
              )}
            </div>
          );
        })}

        {selectedIds.length > MAX_VISIBLE_AVATARS && (
          <span
            title={`${selectedIds.length - MAX_VISIBLE_AVATARS} more authorized user(s)`}
            className="inline-flex items-center justify-center h-9 px-2.5 rounded-full bg-slate-100 border border-slate-200 text-slate-700 text-xs font-semibold"
          >
            +{selectedIds.length - MAX_VISIBLE_AVATARS}
          </span>
        )}

        <button
          type="button"
          onClick={() => setShowAddInput((v) => !v)}
          title="Add user"
          className="inline-flex items-center justify-center w-9 h-9 rounded-full border border-dashed border-slate-300 text-slate-500 hover:border-indigo-400 hover:text-indigo-600 hover:bg-indigo-50/40 cursor-pointer transition-colors"
        >
          <i className={`fa-solid ${showAddInput ? 'fa-minus' : 'fa-plus'} text-xs`} aria-hidden="true" />
        </button>
      </div>

      {/* Searchable user dropdown (shown only when '+' is clicked) */}
      {showAddInput && (
        <div className="relative max-w-sm">
          <div className="relative">
            <i className="fa-solid fa-magnifying-glass text-slate-400 text-xs absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
            <input
              type="text"
              autoFocus
              value={search}
              onBlur={() => setTimeout(() => setShowAddInput(false), 180)}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search user to add..."
              className="w-full pl-8 pr-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
            />
          </div>

          <div className="absolute z-20 mt-1 w-full bg-white border border-slate-200 rounded-xl shadow-lg max-h-48 overflow-y-auto divide-y divide-slate-100">
            {available.length === 0 ? (
              <div className="px-3 py-2.5 text-xs text-slate-400">No matching users available</div>
            ) : (
              available.map((m) => {
                const uid = m.id || m.userId;
                return (
                  <button
                    key={uid}
                    type="button"
                    onMouseDown={(e) => {
                      e.preventDefault();
                      onAdd(uid, m);
                      setSearch('');
                      setShowAddInput(false);
                    }}
                    className="w-full text-left px-3 py-2 text-xs hover:bg-indigo-50 flex items-center gap-2.5 cursor-pointer"
                  >
                    <span className="w-6 h-6 rounded-full bg-indigo-100 text-indigo-700 text-[10px] font-bold flex items-center justify-center shrink-0">
                      {getInitials(m)}
                    </span>
                    <div className="min-w-0">
                      <div className="font-semibold text-slate-800 truncate">{m.fullName || m.email}</div>
                      {m.email && m.fullName && (
                        <div className="text-[11px] text-slate-400 truncate">{m.email}</div>
                      )}
                    </div>
                  </button>
                );
              })
            )}
          </div>
        </div>
      )}
    </div>
  );
};

const WorkflowPermissionsTab = ({ workflow, onUpdated }) => {
  const notify = useNotification();
  const [membersMap, setMembersMap] = useState({});
  const [savingKey, setSavingKey] = useState(null);
  const [perms, setPerms] = useState({
    approverUserIds: workflow?.approverUserIds || [],
    runnerUserIds: workflow?.runnerUserIds || [],
    editorUserIds: workflow?.editorUserIds || [],
  });

  useEffect(() => {
    setPerms({
      approverUserIds: workflow?.approverUserIds || [],
      runnerUserIds: workflow?.runnerUserIds || [],
      editorUserIds: workflow?.editorUserIds || [],
    });
  }, [workflow]);

  useEffect(() => {
    authApi
      .getMembers('', 0, 100)
      .then((res) => {
        const list = res?.data?.members || res?.data?.content || res?.data || [];
        const map = {};
        (Array.isArray(list) ? list : []).forEach((m) => {
          map[m.id || m.userId] = m;
        });
        setMembersMap(map);
      })
      .catch(() => {});
  }, []);

  const addUser = (groupKey, userId, memberObj) => {
    if (memberObj) {
      setMembersMap((prev) => ({ ...prev, [userId]: memberObj }));
    }
    setPerms((prev) => {
      const list = prev[groupKey] || [];
      if (list.includes(userId)) return prev;
      return { ...prev, [groupKey]: [...list, userId] };
    });
  };

  const removeUser = (groupKey, userId) => {
    setPerms((prev) => ({
      ...prev,
      [groupKey]: (prev[groupKey] || []).filter((id) => id !== userId),
    }));
  };

  const handleSaveSection = async (groupKey) => {
    setSavingKey(groupKey);
    try {
      const res = await workflowApi.update(workflow.id, { [groupKey]: perms[groupKey] });
      notify.success('Permissions updated');
      onUpdated?.(res?.data);
    } catch (e) {
      notify.error('Failed to update permissions: ' + (e?.response?.data?.message || e.message));
    } finally {
      setSavingKey(null);
    }
  };

  return (
    <div className="space-y-5">
      {PERMISSION_GROUPS.map((group) => (
        <PermissionGroupCard
          key={group.key}
          group={group}
          selectedIds={perms[group.key] || []}
          originalIds={workflow?.[group.key] || []}
          creatorId={workflow?.creatorId}
          membersMap={membersMap}
          saving={savingKey === group.key}
          onAdd={(uid, m) => addUser(group.key, uid, m)}
          onRemove={(uid) => removeUser(group.key, uid)}
          onSaveSection={() => handleSaveSection(group.key)}
        />
      ))}
    </div>
  );
};

export default WorkflowPermissionsTab;
