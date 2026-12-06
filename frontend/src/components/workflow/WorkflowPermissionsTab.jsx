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

const PermissionGroupCard = ({ group, selectedIds, creatorId, membersMap, onAdd, onRemove }) => {
  const [search, setSearch] = useState('');
  const [open, setOpen] = useState(false);
  const [results, setResults] = useState([]);

  useEffect(() => {
    if (!open) return;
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
  }, [search, open]);

  const available = results.filter((m) => !selectedIds.includes(m.id || m.userId));

  return (
    <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs space-y-4">
      <div>
        <h3 className="text-sm font-semibold text-slate-900">{group.title}</h3>
        <p className="text-xs text-slate-500 mt-0.5">{group.desc}</p>
      </div>

      {/* Authorized user avatars row */}
      <div className="flex flex-wrap items-center gap-2">
        {selectedIds.length === 0 ? (
          <span className="text-xs text-slate-400">No users assigned.</span>
        ) : (
          <>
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
          </>
        )}
      </div>

      {/* Searchable user dropdown */}
      <div className="relative max-w-sm">
        <div className="relative">
          <i className="fa-solid fa-magnifying-glass text-slate-400 text-xs absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
          <input
            type="text"
            value={search}
            onFocus={() => setOpen(true)}
            onBlur={() => setTimeout(() => setOpen(false), 180)}
            onChange={(e) => { setSearch(e.target.value); setOpen(true); }}
            placeholder="Search user to add..."
            className="w-full pl-8 pr-3 py-2 text-xs border border-slate-300 rounded-lg focus:outline-none focus:ring-2 focus:ring-indigo-500/20 focus:border-indigo-500"
          />
        </div>

        {open && (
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
                      setOpen(false);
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
        )}
      </div>
    </div>
  );
};

const WorkflowPermissionsTab = ({ workflow, onUpdated }) => {
  const notify = useNotification();
  const [membersMap, setMembersMap] = useState({});
  const [saving, setSaving] = useState(false);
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

  const handleSave = async () => {
    setSaving(true);
    try {
      const res = await workflowApi.update(workflow.id, perms);
      notify.success('Workflow permissions updated');
      onUpdated?.(res?.data);
    } catch (e) {
      notify.error('Failed to update permissions: ' + (e?.response?.data?.message || e.message));
    } finally {
      setSaving(false);
    }
  };

  return (
    <div className="space-y-5">
      {PERMISSION_GROUPS.map((group) => (
        <PermissionGroupCard
          key={group.key}
          group={group}
          selectedIds={perms[group.key] || []}
          creatorId={workflow?.creatorId}
          membersMap={membersMap}
          onAdd={(uid, m) => addUser(group.key, uid, m)}
          onRemove={(uid) => removeUser(group.key, uid)}
        />
      ))}

      <div className="flex justify-end">
        <Button variant="primary" disabled={saving} onClick={handleSave}>
          {saving ? 'Saving...' : 'Save Permissions'}
        </Button>
      </div>
    </div>
  );
};

export default WorkflowPermissionsTab;
