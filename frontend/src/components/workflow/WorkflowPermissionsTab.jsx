import React, { useEffect, useState } from 'react';
import { Button } from '../common';
import { workflowApi } from '../../services/api';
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

const WorkflowPermissionsTab = ({ workflow, onUpdated }) => {
  const notify = useNotification();
  const [members, setMembers] = useState([]);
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
    workflowApi
      .getOrgMembers()
      .then((res) => setMembers(res?.data || []))
      .catch(() => setMembers([]));
  }, []);

  const toggleUser = (groupKey, userId) => {
    setPerms((prev) => {
      const list = prev[groupKey] || [];
      const exists = list.includes(userId);
      return {
        ...prev,
        [groupKey]: exists ? list.filter((id) => id !== userId) : [...list, userId],
      };
    });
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
      {PERMISSION_GROUPS.map((group) => {
        const selected = perms[group.key] || [];
        return (
          <div key={group.key} className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs space-y-3">
            <div>
              <h3 className="text-sm font-semibold text-slate-900">{group.title}</h3>
              <p className="text-xs text-slate-500 mt-0.5">{group.desc}</p>
            </div>

            {members.length === 0 ? (
              <div className="text-xs text-slate-400">No organization members found.</div>
            ) : (
              <div className="divide-y divide-slate-100 border border-slate-200 rounded-xl overflow-hidden">
                {members.map((m) => {
                  const uid = m.id || m.userId;
                  const checked = selected.includes(uid);
                  return (
                    <label
                      key={uid}
                      className="flex items-center justify-between px-4 py-2.5 text-xs cursor-pointer hover:bg-slate-50"
                    >
                      <div>
                        <span className="font-semibold text-slate-800">{m.fullName || m.email}</span>
                        {m.email && m.fullName && (
                          <span className="ml-2 text-slate-400">{m.email}</span>
                        )}
                      </div>
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleUser(group.key, uid)}
                        className="h-4 w-4 rounded border-slate-300 text-indigo-600 focus:ring-indigo-500"
                      />
                    </label>
                  );
                })}
              </div>
            )}
          </div>
        );
      })}

      <div className="flex justify-end">
        <Button variant="primary" disabled={saving} onClick={handleSave}>
          {saving ? 'Saving...' : 'Save Permissions'}
        </Button>
      </div>
    </div>
  );
};

export default WorkflowPermissionsTab;
