import { useCallback, useEffect, useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router-dom';
import { BarLoader, Button, ConfirmationModal, PageHeader, SkeletonLoader } from '../components/common';
import WorkflowPermissionsTab from '../components/workflow/WorkflowPermissionsTab';
import { BORDER_RADIUS, COLORS, FONT, SPACING } from '../constants/design';
import { FRBC, FRSC } from '../constants/layouts';
import { SETTINGS } from '../constants/literals';
import { useAuth } from '../contexts/AuthContext';
import { LifecycleStateFactory } from '../state/lifecycle';
import { useNotification } from '../contexts/NotificationContext';
import { namespaceApi, workflowApi } from '../services/api';
import { ForbiddenPage } from './ErrorPage';

const SectionTitle = ({ title, subtitle }) => (
  <div style={{ marginBottom: SPACING.md }}>
    <p style={{ fontSize: FONT.size.base, fontWeight: FONT.weight.medium }}>{title}</p>
    <p style={{ fontSize: FONT.size.sm, color: COLORS.text.secondary, marginTop: '2px' }}>{subtitle}</p>
  </div>
);

const Divider = () => (
  <div style={{ height: '1px', background: COLORS.border.light, margin: `${SPACING.xl} 0` }} />
);

const WorkflowSettings = () => {
  const { hasPermission, user } = useAuth();
  const canViewWorkflow = hasPermission('workflow:view');
  const canEditWorkflow = hasPermission('workflow:edit');
  const canDeleteWorkflow = hasPermission('workflow:delete');

  const [accessDenied, setAccessDenied] = useState(false);
  const [workflow, setWorkflow] = useState(null);
  const [namespaces, setNamespaces] = useState([]);
  const [saving, setSaving] = useState(false);
  const [hasChanges, setHasChanges] = useState(false);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [deletePipelines, setDeletePipelines] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [cloning, setCloning] = useState(false);

  const { workflowId } = useParams();
  const navigate = useNavigate();
  const location = useLocation();
  const activeTab = location.pathname.endsWith('/permissions') ? 'permissions' : 'general';
  const notification = useNotification();

  const fetchSettings = useCallback(() => {
    if (!canViewWorkflow) return;
    Promise.all([
      workflowApi.getById(workflowId),
      namespaceApi.getAll().catch(() => ({ data: [] })),
    ])
      .then(([wfRes, nsRes]) => {
        setWorkflow({
          ...wfRes.data,
          name: wfRes.data?.name || '',
          description: wfRes.data?.description || '',
          namespaceId: wfRes.data?.namespaceId || '',
        });
        setNamespaces(nsRes.data || []);
      })
      .catch((err) => {
        if (err?.response?.status === 403) {
          setAccessDenied(true);
        }
      });
  }, [workflowId, canViewWorkflow]);

  useEffect(() => {
    fetchSettings();
  }, [fetchSettings]);

  if (!canViewWorkflow) {
    return (
      <ForbiddenPage
        missingPermission="workflow:view"
        message="You don't have permission to view workflows."
      />
    );
  }

  if (accessDenied || (!canEditWorkflow && !canDeleteWorkflow)) {
    return (
      <ForbiddenPage
        missingPermission="workflow:edit"
        message="You don't have permission to manage workflow settings."
      />
    );
  }

  if (!workflow) {
    return (
      <div>
        <BarLoader />
        <div className="w-full grid grid-cols-1 md:grid-cols-2 gap-4 mt-6">
          <SkeletonLoader variant="card" count={4} />
        </div>
      </div>
    );
  }

  const isRunningOrPaused = workflow.status === 'RUNNING' || workflow.status === 'PAUSED';

  const update = (key, value) => {
    setWorkflow((prev) => ({ ...prev, [key]: value }));
    setHasChanges(true);
  };

  const handleSave = async () => {
    if (isRunningOrPaused) {
      notification.warning('Pause or stop the workflow before updating settings');
      return;
    }
    if (!hasChanges || saving || !canEditWorkflow) return;
    if (!workflow.name.trim()) {
      notification.warning('Workflow name is required');
      return;
    }
    setSaving(true);
    try {
      await workflowApi.update(workflowId, {
        name: workflow.name.trim(),
        description: workflow.description || '',
        namespaceId: workflow.namespaceId || '',
      });
      setHasChanges(false);
      notification.success('Workflow settings saved successfully');
    } catch (e) {
      notification.error(
        'Save failed: ' + (e?.response?.data?.message || e.message || 'Unknown error')
      );
    } finally {
      setSaving(false);
    }
  };

  const handleClone = async () => {
    setCloning(true);
    try {
      const res = await workflowApi.clone(workflowId);
      const cloned = res?.data;
      notification.success(`Workflow cloned as "${cloned?.name || workflow.name + ' (Copy)'}"`);
      if (cloned?.id) {
        navigate(`/workflows/${cloned.id}/settings`);
      }
    } catch (e) {
      notification.error('Failed to clone workflow: ' + (e?.response?.data?.message || e.message));
    } finally {
      setCloning(false);
    }
  };

  const confirmDeleteWorkflow = async () => {
    if (!canDeleteWorkflow || isRunningOrPaused || deleting) return;
    setDeleting(true);
    try {
      await workflowApi.delete(workflowId, deletePipelines);
      setShowDeleteConfirm(false);
      notification.success(`Workflow "${workflow.name}" deleted`);
      navigate('/workflows');
    } catch (e) {
      notification.error(
        'Failed to delete workflow: ' + (e?.response?.data?.message || e.message)
      );
    } finally {
      setDeleting(false);
    }
  };

  return (
    <div>
      <PageHeader
        breadcrumbs={[
          { label: workflow.name || 'Workflow', onClick: () => navigate(`/workflows/${workflowId}/monitor`) },
          { label: SETTINGS.title },
        ]}
        actions={
          <div style={{ ...FRSC, gap: SPACING.xs }}>
            {workflow?.status && !LifecycleStateFactory.getState(workflow.status).canEdit() ? (
              <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>
                Can&apos;t edit workflow while it&apos;s {workflow.status.toLowerCase()}
              </span>
            ) : (
              <>
                {hasChanges && !isRunningOrPaused && (
                  <span style={{ fontSize: FONT.size.xs, color: COLORS.text.tertiary }}>
                    Unsaved changes
                  </span>
                )}
                {isRunningOrPaused && (
                  <span style={{ fontSize: FONT.size.xs, color: COLORS.status.warning }}>
                    Workflow is {workflow.status.toLowerCase()}
                  </span>
                )}
                <Button
                  onClick={handleSave}
                  disabled={saving || !hasChanges || isRunningOrPaused || !canEditWorkflow}
                >
                  {saving ? 'Saving...' : SETTINGS.save}
                </Button>
              </>
            )}
          </div>
        }
        headerStyles={{
          display: 'flex',
          flexDirection: 'row',
          alignItems: 'flex-start',
          justifyContent: 'space-between',
          gap: SPACING.sm,
        }}
      />

      <div style={{ maxWidth: '100%', maxHeight: 'calc(100vh - 100px)', overflowY: 'auto' }}>
        <div style={{ maxWidth: '55%' }}>
          <div className="flex items-center gap-2 border-b border-slate-200 mb-6">
            <button
              type="button"
              onClick={() => navigate(`/workflows/${workflowId}/settings/general`)}
              className={`px-4 py-2 text-xs font-semibold border-b-2 cursor-pointer ${
                activeTab === 'general' ? 'border-indigo-600 text-indigo-600' : 'border-transparent text-slate-500 hover:text-slate-700'
              }`}
            >
              General
            </button>
            <button
              type="button"
              onClick={() => navigate(`/workflows/${workflowId}/settings/permissions`)}
              className={`px-4 py-2 text-xs font-semibold border-b-2 cursor-pointer ${
                activeTab === 'permissions' ? 'border-indigo-600 text-indigo-600' : 'border-transparent text-slate-500 hover:text-slate-700'
              }`}
            >
              Permissions
            </button>
          </div>
          {activeTab === 'permissions' ? (
            <WorkflowPermissionsTab
              workflow={workflow}
              onUpdated={(updated) => { if (updated) setWorkflow(updated); }}
            />
          ) : (
            <>
          {/* ============================================================ */}
          {/* GENERAL */}
          {/* ============================================================ */}
          <div style={{ marginBottom: SPACING.md }}>
            <label
              style={{
                fontSize: FONT.size.sm,
                color: COLORS.text.secondary,
                display: 'block',
                marginBottom: SPACING.xxs,
              }}
            >
              Workflow name
            </label>
            <input
              value={workflow.name}
              disabled={!canEditWorkflow || isRunningOrPaused}
              onChange={(e) => update('name', e.target.value)}
              style={{
                width: '100%',
                padding: `${SPACING.xs} 10px`,
                border: `1px solid ${COLORS.border.light}`,
                borderRadius: BORDER_RADIUS.md,
                fontSize: FONT.size.md,
                boxSizing: 'border-box',
              }}
            />
          </div>
          <div style={{ marginBottom: SPACING.md }}>
            <label
              style={{
                fontSize: FONT.size.sm,
                color: COLORS.text.secondary,
                display: 'block',
                marginBottom: SPACING.xxs,
              }}
            >
              {SETTINGS.general.description}
            </label>
            <input
              value={workflow.description}
              disabled={!canEditWorkflow || isRunningOrPaused}
              onChange={(e) => update('description', e.target.value)}
              style={{
                width: '100%',
                padding: `${SPACING.xs} 10px`,
                border: `1px solid ${COLORS.border.light}`,
                borderRadius: BORDER_RADIUS.md,
                fontSize: FONT.size.md,
                boxSizing: 'border-box',
              }}
            />
          </div>
          <div style={{ marginBottom: SPACING.md }}>
            <label
              style={{
                fontSize: FONT.size.sm,
                color: COLORS.text.secondary,
                display: 'block',
                marginBottom: SPACING.xxs,
              }}
            >
              Namespace
            </label>
            <select
              value={workflow.namespaceId || ''}
              disabled={!canEditWorkflow || isRunningOrPaused}
              onChange={(e) => update('namespaceId', e.target.value)}
              style={{
                width: '100%',
                padding: `${SPACING.xs} 10px`,
                border: `1px solid ${COLORS.border.light}`,
                borderRadius: BORDER_RADIUS.md,
                fontSize: FONT.size.md,
                background: '#fff',
                boxSizing: 'border-box',
              }}
            >
              <option value="">Default</option>
              {namespaces.map((ns) => (
                <option key={ns.id} value={ns.id}>
                  {ns.name}
                </option>
              ))}
            </select>
          </div>

          <Divider />

          {/* ============================================================ */}
          {/* DANGER ZONE */}
          {/* ============================================================ */}
          <div className="bg-white border border-slate-200 rounded-xl p-6 shadow-xs mb-6">
            <h3 className="text-sm font-semibold text-slate-900">Clone workflow</h3>
            <p className="text-xs text-slate-500 mt-1 mb-4">
              Create a complete copy of this workflow, including all pipelines, table mappings, filters, and edge data validation rules.
            </p>
            <Button variant="secondary" disabled={cloning} onClick={handleClone}>
              {cloning ? 'Cloning...' : 'Clone this Workflow'}
            </Button>
          </div>

          <SectionTitle
            title="Danger zone"
            subtitle="Irreversible and destructive actions for this workflow."
          />
          <div
            style={{
              ...FRBC,
              padding: `${SPACING.sm} ${SPACING.md}`,
              background: COLORS.status.errorLight,
              border: `1px solid ${COLORS.status.error}`,
              borderRadius: BORDER_RADIUS.md,
              marginBottom: SPACING.xl,
              gap: SPACING.md,
            }}
          >
            <div>
              <p
                style={{
                  fontSize: FONT.size.md,
                  fontWeight: FONT.weight.medium,
                  color: COLORS.status.errorDark,
                }}
              >
                Delete workflow
              </p>
              <p
                style={{
                  fontSize: FONT.size.xs,
                  color: COLORS.text.secondary,
                  marginTop: '2px',
                }}
              >
                {isRunningOrPaused
                  ? 'Stop the workflow before deleting it.'
                  : 'Permanently delete this workflow. All pipelines inside this workflow will be unlocked for standalone execution, and the pipelines themselves will NOT be deleted.'}
              </p>
            </div>
            <Button
              variant="danger"
              size="sm"
              disabled={!canDeleteWorkflow || isRunningOrPaused || deleting}
              title={
                !canDeleteWorkflow
                  ? 'You do not have permission to delete workflows'
                  : isRunningOrPaused
                    ? 'Cannot delete a running or paused workflow'
                    : 'Delete this workflow'
              }
              onClick={() => setShowDeleteConfirm(true)}
            >
              {deleting ? 'Deleting...' : 'Delete Workflow'}
            </Button>
          </div>
            </>
          )}
        </div>
      </div>

      {/* Delete workflow confirmation modal */}
      {(() => {
        const hasForeignPipeline = (workflow?.nodes || []).some(
          (n) => (n.pipelineCreatedBy || n.createdBy) && user?.id
            && (n.pipelineCreatedBy || n.createdBy) !== user.id
            && (n.pipelineCreatedBy || n.createdBy) !== user.email
        );
        return (
          <ConfirmationModal
            isOpen={showDeleteConfirm}
            title="Delete Workflow"
            message={
              deletePipelines
                ? `Are you sure you want to delete workflow "${workflow.name}" and all pipelines inside it? This action cannot be undone.`
                : `Are you sure you want to delete workflow "${workflow.name}"? All pipelines inside this workflow will be unlocked for standalone execution, and the pipelines themselves will NOT be deleted.`
            }
            color={COLORS.status.error}
            onClose={() => { if (!deleting) { setShowDeleteConfirm(false); setDeletePipelines(false); } }}
            actions={[
              { label: 'Cancel', variant: 'secondary', onClick: () => { setShowDeleteConfirm(false); setDeletePipelines(false); } },
              {
                label: deleting ? 'Deleting...' : 'Yes, delete',
                variant: 'danger',
                onClick: confirmDeleteWorkflow,
              },
            ]}
          >
            {!hasForeignPipeline && (
              <label className="mt-3 flex items-center gap-2 text-xs text-slate-700 cursor-pointer select-none">
                <input
                  id="checkbox-delete-workflow-pipelines"
                  type="checkbox"
                  checked={deletePipelines}
                  onChange={(e) => setDeletePipelines(e.target.checked)}
                  disabled={deleting}
                  className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500 disabled:opacity-50"
                />
                <span>Delete all pipelines related to this workflow</span>
              </label>
            )}
          </ConfirmationModal>
        );
      })()}
    </div>
  );
};

export default WorkflowSettings;
