import { BadgeCheck, Cpu, HardDrive, Info, Layers, Plus, Server, Settings, Trash2 } from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { ConnectNodeModal } from '../components/deployment-groups/ConnectNodeModal';
import { DeploymentGroupModal } from '../components/deployment-groups/DeploymentGroupModal';
import { DeploymentGroupSettingsDrawer } from '../components/deployment-groups/DeploymentGroupSettingsDrawer';
import { useNotification } from '../contexts/NotificationContext';
import {
  createDeploymentGroup,
  deleteDeploymentGroup,
  deleteWorkerNode,
  getDeploymentGroups,
  getWorkerNodes,
  registerWorkerNode,
  updateDeploymentGroup,
  updateDeploymentGroupSettings,
} from '../services/deploymentGroupApi';
import ErrorPage from './ErrorPage';

const STATUS_BADGE_STYLES = {
  ONLINE: 'bg-emerald-100 text-emerald-700',
  OFFLINE: 'bg-red-100 text-red-700',
  DEGRADED: 'bg-amber-100 text-amber-700',
};

const isDefaultGroup = (group) => Boolean(group?.isDefault) || group?.name === 'Default';

export const DeploymentGroupsPage = () => {
  const notification = useNotification();
  const [groups, setGroups] = useState([]);
  const [nodes, setNodes] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);

  const [groupModalOpen, setGroupModalOpen] = useState(false);
  const [editingGroup, setEditingGroup] = useState(null);
  const [settingsGroup, setSettingsGroup] = useState(null);
  const [connectModalOpen, setConnectModalOpen] = useState(false);
  const [nodeToDelete, setNodeToDelete] = useState(null);
  const [submitting, setSubmitting] = useState(false);

  const fetchData = useCallback(async () => {
    try {
      setLoading(true);
      setLoadError(null);
      const [groupsRes, nodesRes] = await Promise.all([
        getDeploymentGroups(),
        getWorkerNodes(),
      ]);
      setGroups(Array.isArray(groupsRes) ? groupsRes : groupsRes?.groups || []);
      setNodes(Array.isArray(nodesRes) ? nodesRes : nodesRes?.nodes || []);
    } catch (err) {
      const msg = err?.message || 'Failed to load deployment groups and worker nodes';
      setLoadError(msg);
      notification?.error?.(msg);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    fetchData();
  }, [fetchData]);

  const handleSaveGroup = async (payload) => {
    try {
      setSubmitting(true);
      if (editingGroup) {
        await updateDeploymentGroup(editingGroup.id, payload);
        notification?.success?.(`Updated deployment group "${payload.name}"`);
      } else {
        await createDeploymentGroup(payload);
        notification?.success?.(`Created deployment group "${payload.name}"`);
      }
      setGroupModalOpen(false);
      setEditingGroup(null);
      await fetchData();
    } catch (err) {
      notification?.error?.(err?.message || 'Failed to save deployment group');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeleteGroup = async (group) => {
    if (isDefaultGroup(group)) return;
    try {
      await deleteDeploymentGroup(group.id);
      notification?.success?.(`Deleted deployment group "${group.name}"`);
      await fetchData();
    } catch (err) {
      notification?.error?.(err?.message || 'Failed to delete deployment group');
    }
  };

  const handleConnectNode = async (payload) => {
    try {
      setSubmitting(true);
      await registerWorkerNode(payload);
      notification?.success?.(`Connected worker node "${payload.name}"`);
      setConnectModalOpen(false);
      await fetchData();
    } catch (err) {
      notification?.error?.(err?.message || 'Failed to connect worker node');
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeleteNode = async (node) => {
    try {
      await deleteWorkerNode(node.id);
      notification?.success?.(`Removed worker node "${node.name}"`);
      await fetchData();
    } catch (err) {
      notification?.error?.(err?.message || 'Failed to remove worker node');
    }
  };

  const handleSaveSettings = async (payload) => {
    if (!settingsGroup) return;
    try {
      setSubmitting(true);
      await updateDeploymentGroupSettings(settingsGroup.id, {
        selectionStrategy: payload.selectionStrategy,
        maxCpuPercent: payload.maxCpuPercent,
        minFreeMemoryPercent: payload.minFreeMemoryPercent,
      });
      if (!isDefaultGroup(settingsGroup) && payload.name) {
        await updateDeploymentGroup(settingsGroup.id, {
          name: payload.name,
          description: payload.description,
          communicationMode: payload.communicationMode,
          nodeIds: payload.nodeIds,
        });
      }
      notification?.success?.(`Updated settings for "${settingsGroup.name}"`);
      setSettingsGroup(null);
      await fetchData();
    } catch (err) {
      notification?.error?.(err?.message || 'Failed to update deployment group settings');
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <div className="w-full max-w-7xl mx-auto space-y-6" data-testid="deployment-groups-page">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-slate-900">Deployment Groups</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage execution-engine worker nodes and group them for pipeline routing.
          </p>
        </div>
        <div className="flex items-center gap-3">
          <button
            type="button"
            onClick={() => setConnectModalOpen(true)}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
          >
            <Server className="h-4 w-4" />
            Connect Node
          </button>
          <button
            type="button"
            onClick={() => {
              setEditingGroup(null);
              setGroupModalOpen(true);
            }}
            className="btn-create"
          >
            <Plus className="h-4 w-4" />
            New Deployment Group
          </button>
        </div>
      </div>

      {loadError && groups.length === 0 && nodes.length === 0 && !loading ? (
        <ErrorPage
          status={503}
          title="Deployment Groups Unavailable"
          description="Unable to reach the Pipeline Service. Please check if the service is running and try again."
          details={loadError}
          onRetry={fetchData}
        />
      ) : loading ? (
        <div data-testid="deployment-groups-skeleton" className="space-y-6 animate-pulse">
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
            {Array.from({ length: 3 }).map((_, i) => (
              <div key={i} className="h-36 rounded-xl border border-slate-200 bg-slate-200/70" />
            ))}
          </div>
          <div className="h-48 rounded-xl border border-slate-200 bg-slate-200/70" />
        </div>
      ) : (
        <>
          {/* Deployment Groups Section */}
          <section className="space-y-4" aria-labelledby="groups-heading">
            <div className="flex items-center gap-2">
              <Layers className="h-5 w-5 text-blue-600" />
              <h2 id="groups-heading" className="text-lg font-semibold text-slate-900">
                Deployment Groups ({groups.length})
              </h2>
            </div>

            {groups.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-300 p-8 text-center text-sm text-slate-500">
                No deployment groups configured.
              </div>
            ) : (
              <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
                {[...groups]
                  .sort((a, b) => {
                    const aDef = isDefaultGroup(a);
                    const bDef = isDefaultGroup(b);
                    if (aDef !== bDef) return aDef ? -1 : 1;
                    return (a.name || '').localeCompare(b.name || '');
                  })
                  .map((group) => {
                  const isDefault = isDefaultGroup(group);
                  const nodeCount = Array.isArray(group.nodes)
                    ? group.nodes.length
                    : Array.isArray(group.nodeIds)
                      ? group.nodeIds.length
                      : group.nodeCount ?? 0;

                  const onlineCount = Array.isArray(group.nodes)
                    ? group.nodes.filter((n) => n.status === 'ONLINE').length
                    : 0;
                  const strategyLabel = {
                    WEIGHTED_LOAD: 'Weighted Load',
                    LEAST_APPS: 'Least Apps',
                    LEAST_CPU: 'Least CPU',
                    LEAST_MEMORY: 'Least Memory',
                  }[group.selectionStrategy || 'WEIGHTED_LOAD'] || 'Weighted Load';

                  return (
                    <div
                      key={group.id}
                      data-testid={`deployment-group-card-${group.name}`}
                      className="group flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-3 shadow-sm transition-all hover:border-slate-300 hover:shadow-md"
                    >
                      <div>
                        <div className="flex items-start justify-between gap-3">
                          <div className="flex items-center gap-2.5 min-w-0">
                            <div className={`flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${isDefault ? 'bg-indigo-50 text-indigo-600' : 'bg-slate-100 text-slate-600'}`}>
                              <Layers className="h-4 w-4" />
                            </div>
                            <div className="min-w-0">
                              <div className="flex items-center gap-1.5">
                                <h3 className="truncate text-base font-semibold text-slate-900">
                                  {group.name}
                                </h3>
                                {isDefault && (
                                  <BadgeCheck
                                    className="h-4 w-4 shrink-0 text-brand"
                                    title="System Default (Verified)"
                                    aria-label="System Default"
                                  />
                                )}
                                {!isDefault && group.description && (
                                  <span title={group.description} className="text-slate-400 hover:text-slate-600">
                                    <Info className="h-3.5 w-3.5" />
                                  </span>
                                )}
                              </div>
                              <div className="flex items-center gap-2 text-xs font-medium text-slate-600 mt-0.5">
                                <span className={`h-2 w-2 rounded-full ${onlineCount > 0 ? 'bg-emerald-500' : 'bg-slate-300'}`} />
                                <span>
                                  {nodeCount} {nodeCount === 1 ? 'node' : 'nodes'}
                                  {` · ${strategyLabel}`}
                                </span>
                              </div>
                            </div>
                          </div>
                          <div className="flex items-center gap-1">
                            <button
                              type="button"
                              onClick={() => setSettingsGroup(group)}
                              aria-label={`Settings ${group.name}`}
                              title="Group Settings"
                              className="rounded-lg p-1.5 text-slate-400 transition-colors hover:bg-slate-100 hover:text-slate-700"
                            >
                              <Settings className="h-4 w-4" />
                            </button>
                          </div>
                        </div>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </section>

          {/* Worker Nodes Section */}
          <section className="space-y-4" aria-labelledby="nodes-heading">
            <div className="flex items-center gap-2">
              <Server className="h-5 w-5 text-emerald-600" />
              <h2 id="nodes-heading" className="text-lg font-semibold text-slate-900">
                Worker Nodes ({nodes.length})
              </h2>
            </div>

            {nodes.length === 0 ? (
              <div className="rounded-xl border border-dashed border-slate-300 p-8 text-center text-sm text-slate-500">
                No execution-engine worker nodes registered. Click &ldquo;Connect Node&rdquo; to add one.
              </div>
            ) : (
              <div className="overflow-x-auto rounded-xl border border-slate-200 bg-white shadow-sm">
                <table className="w-full text-left text-sm">
                  <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500">
                    <tr>
                      <th className="px-4 py-3 font-medium">Node</th>
                      <th className="px-4 py-3 font-medium">Host : Port</th>
                      <th className="px-4 py-3 font-medium">Status</th>
                      <th className="px-4 py-3 font-medium">CPU %</th>
                      <th className="px-4 py-3 font-medium">Free Memory</th>
                      <th className="px-4 py-3 font-medium">Active Pipelines</th>
                      <th className="px-4 py-3 text-right font-medium">Actions</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {nodes.map((node) => {
                      const statusKey = (node.status || 'OFFLINE').toUpperCase();
                      const badgeClass =
                        STATUS_BADGE_STYLES[statusKey] || STATUS_BADGE_STYLES.OFFLINE;

                      return (
                        <tr
                          key={node.id}
                          data-testid={`worker-node-row-${node.name}`}
                          className="hover:bg-slate-50"
                        >
                          <td className="px-4 py-3 font-medium text-slate-900">
                            {node.name}
                          </td>
                          <td className="px-4 py-3 font-mono text-xs text-slate-600">
                            {node.host}:{node.port}
                          </td>
                          <td className="px-4 py-3">
                            <span className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-medium ${badgeClass}`}>
                              {statusKey}
                            </span>
                          </td>
                          <td className="px-4 py-3 text-slate-700">
                            <span className="inline-flex items-center gap-1">
                              <Cpu className="h-3.5 w-3.5 text-slate-400" />
                              {Math.ceil(node.cpuUsage ?? node.cpuUsagePercent ?? 0)}%
                            </span>
                          </td>
                          <td className="px-4 py-3 text-slate-700">
                            <span className="inline-flex items-center gap-1">
                              <HardDrive className="h-3.5 w-3.5 text-slate-400" />
                              {node.freeMemoryMb != null ? `${node.freeMemoryMb} MB` : '—'}
                            </span>
                          </td>
                          <td className="px-4 py-3 text-slate-700">
                            {node.activePipelines ?? 0}
                          </td>
                          <td className="px-4 py-3 text-right">
                            <button
                              type="button"
                              onClick={() => setNodeToDelete(node)}
                              aria-label={`Remove ${node.name}`}
                              className="rounded-lg p-1.5 text-red-500 hover:bg-red-50 hover:text-red-700"
                            >
                              <Trash2 className="h-4 w-4" />
                            </button>
                          </td>
                        </tr>
                      );
                    })}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}

      <DeploymentGroupModal
        isOpen={groupModalOpen}
        onClose={() => {
          setGroupModalOpen(false);
          setEditingGroup(null);
        }}
        onSubmit={handleSaveGroup}
        initialGroup={editingGroup}
        workerNodes={nodes}
        submitting={submitting}
      />

      <ConnectNodeModal
        isOpen={connectModalOpen}
        onClose={() => setConnectModalOpen(false)}
        onSubmit={handleConnectNode}
        submitting={submitting}
      />

      <DeploymentGroupSettingsDrawer
        isOpen={Boolean(settingsGroup)}
        onClose={() => setSettingsGroup(null)}
        onSubmit={handleSaveSettings}
        onDelete={async (group) => {
          setSettingsGroup(null);
          await handleDeleteGroup(group);
        }}
        group={settingsGroup}
        workerNodes={nodes}
        submitting={submitting}
      />

      {nodeToDelete && (
        <div
          role="dialog"
          aria-modal="true"
          aria-labelledby="delete-node-modal-title"
          className="fixed inset-0 !mt-0 z-50 flex items-center justify-center bg-black/50 p-4"
        >
          <div className="w-full max-w-md rounded-xl border border-slate-200 bg-white p-6 shadow-xl">
            <h2 id="delete-node-modal-title" className="text-lg font-semibold text-slate-900">
              Remove Worker Node
            </h2>
            <p className="mt-2 text-sm text-slate-600">
              Are you sure you want to remove worker node <span className="font-semibold text-slate-900">{nodeToDelete.name}</span> ({nodeToDelete.host}:{nodeToDelete.port})?
            </p>
            <div className="mt-5 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => setNodeToDelete(null)}
                className="rounded-lg border border-slate-300 px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="button"
                onClick={async () => {
                  const target = nodeToDelete;
                  setNodeToDelete(null);
                  await handleDeleteNode(target);
                }}
                className="rounded-lg bg-red-600 px-4 py-2 text-sm font-medium text-white hover:bg-red-700"
              >
                Remove Node
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};

export default DeploymentGroupsPage;
