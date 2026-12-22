import { AlertTriangle, CheckCircle, Columns, Download, ExternalLink, Lock, Pause, Play, PowerOff, Rocket, RotateCcw, Settings, Square } from 'lucide-react';
import { LifecycleStateFactory } from '../../state/lifecycle';

const STATUS_BADGES = {
  RUNNING: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PAUSED: 'bg-amber-50 text-amber-700 border-amber-200',
  COMPLETED: 'bg-brand-50 text-brand-700 border-brand-200',
  ERRORED: 'bg-red-50 text-red-700 border-red-200',
  FAILED: 'bg-red-50 text-red-700 border-red-200',
  DEPLOYED: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  STOPPED: 'bg-slate-100 text-slate-700 border-slate-300',
  VALIDATED: 'bg-sky-50 text-sky-700 border-sky-200',
  NOT_VALIDATED: 'bg-amber-50 text-amber-800 border-amber-200',
  DRAFT: 'bg-slate-100 text-slate-700 border-slate-300',
  INVALID: 'bg-rose-50 text-rose-700 border-rose-200',
};

export const MonitorHeader = ({
  pipelineName = 'Pipeline', status = 'RUNNING', isCdc = false, isLockedToWorkflow = false,
  workflowId, workflowName, onAction, onNavigate, canViewErrors = true, canEditSettings = true,
  canRun = true, canPause = true, canStop = true, canEdit = true,
  actionLoading, exportLoading, errorCount = 0,
}) => {
  const lifecycleState = LifecycleStateFactory.getState(status);
  const isEditingLocked = !lifecycleState.canEdit();

  return (
  <header id="monitor-header" className="bg-white border-b border-surface-200 px-6 py-4 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4 flex-shrink-0">
    <div id="monitor-header-left" className="flex items-center gap-3">
      <h1 id="monitor-pipeline-title" className="text-lg font-semibold text-content-primary tracking-tight">{pipelineName}</h1>
      <span id="monitor-status-pill" className={`text-xs font-semibold px-2.5 py-0.5 rounded-full border inline-flex items-center gap-1.5 ${STATUS_BADGES[status] || STATUS_BADGES.RUNNING}`}>
        {status === 'RUNNING' && <span id="monitor-pulse-dot" className="w-2 h-2 rounded-full bg-emerald-500 animate-pulse" />}
        <span id="monitor-status-text">{status}</span>
      </span>
      {isCdc && <span id="monitor-cdc-badge" data-testid="cdc-streaming-badge" className="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-teal-50 text-teal-700 border border-teal-200">CDC Stream Active</span>}
      {isLockedToWorkflow && (
        <button id="badge-workflow-lock" type="button" onClick={() => onNavigate(`/workflows/${workflowId || ''}/monitor`)} title="Locked to workflow" className="inline-flex items-center gap-1 px-2.5 py-0.5 text-xs font-medium rounded-full bg-indigo-50 text-indigo-700 border border-indigo-200 hover:bg-indigo-100 transition-colors cursor-pointer">
          <Lock id="icon-workflow-lock" className="w-3 h-3 text-indigo-600" />
          <span>Workflow: {workflowName || 'View Workflow'}</span>
          <ExternalLink className="w-2.5 h-2.5 text-indigo-400" />
        </button>
      )}
    </div>
    <div id="monitor-header-actions" className="flex items-center gap-2 flex-wrap">
      {['NOT_VALIDATED', 'DRAFT', 'INVALID'].includes(status) && (
        <button id="btn-action-validate" type="button" onClick={() => onAction('VALIDATE')} disabled={!!actionLoading || !canEdit} title={!canEdit ? 'No edit permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-brand-600 hover:bg-brand-hover rounded-lg transition-colors disabled:opacity-50">
          <CheckCircle id="icon-validate" className="w-3.5 h-3.5" /><span>{actionLoading === 'VALIDATE' ? 'Validating...' : 'Validate'}</span>
        </button>
      )}
      {!isLockedToWorkflow && lifecycleState.canDeploy() && (
        <button id="btn-action-deploy" type="button" onClick={() => onAction('DEPLOY')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No deploy permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg transition-colors disabled:opacity-50">
          <Rocket id="icon-deploy" className="w-3.5 h-3.5" /><span>{actionLoading === 'DEPLOY' ? 'Deploying...' : 'Deploy'}</span>
        </button>
      )}
      {!isLockedToWorkflow && status === 'DEPLOYED' && (
        <button id="btn-action-start" type="button" onClick={() => onAction('START')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No run permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-emerald-600 hover:bg-emerald-700 rounded-lg transition-colors disabled:opacity-50">
          <Play id="icon-start" className="w-3.5 h-3.5" /><span>{actionLoading === 'START' ? 'Starting...' : 'Start'}</span>
        </button>
      )}
      {!isLockedToWorkflow && lifecycleState.canUndeploy() && (
        <button id="btn-action-undeploy" type="button" onClick={() => onAction('UNDEPLOY')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No undeploy permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-red-700 bg-red-50 hover:bg-red-100 border border-red-200 rounded-lg transition-colors disabled:opacity-50">
          <PowerOff id="icon-undeploy" className="w-3.5 h-3.5" /><span>{actionLoading === 'UNDEPLOY' ? 'Undeploying...' : 'Undeploy'}</span>
        </button>
      )}
      {!isLockedToWorkflow && status === 'RUNNING' && (
        <button id="btn-action-pause" type="button" onClick={() => onAction('PAUSE')} disabled={!!actionLoading || !canPause} title={!canPause ? 'No pause permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-amber-800 bg-amber-50 hover:bg-amber-100 border border-amber-200 rounded-lg transition-colors disabled:opacity-50">
          <Pause id="icon-pause" className="w-3.5 h-3.5" /><span>{actionLoading === 'PAUSE' ? 'Pausing...' : 'Pause'}</span>
        </button>
      )}
      {!isLockedToWorkflow && status === 'PAUSED' && (
        <button id="btn-action-resume" type="button" onClick={() => onAction('RESUME')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No run permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-brand-600 hover:bg-brand-hover rounded-lg transition-colors disabled:opacity-50">
          <Play id="icon-resume" className="w-3.5 h-3.5" /><span>{actionLoading === 'RESUME' ? 'Resuming...' : 'Resume'}</span>
        </button>
      )}
      {!isLockedToWorkflow && (status === 'RUNNING' || status === 'PAUSED') && (
        <button id="btn-action-stop" type="button" onClick={() => onAction('STOP')} disabled={!!actionLoading || !canStop} title={!canStop ? 'No stop permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-status-danger bg-red-50 hover:bg-red-100 border border-red-200 rounded-lg transition-colors disabled:opacity-50">
          <Square id="icon-stop" className="w-3.5 h-3.5" /><span>{actionLoading === 'STOP' ? 'Stopping...' : 'Stop'}</span>
        </button>
      )}
      {!isLockedToWorkflow && status === 'COMPLETED' && (
        <button id="btn-action-rerun" type="button" onClick={() => onAction('START')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No run permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-medium text-content-primary bg-white hover:bg-surface-50 border border-surface-300 rounded-lg shadow-subtle transition-colors disabled:opacity-50">
          <RotateCcw id="icon-rerun" className="w-3.5 h-3.5" /><span>{actionLoading === 'START' ? 'Re-running...' : 'Re-run'}</span>
        </button>
      )}
      {!isLockedToWorkflow && status === 'ERRORED' && (
        <button id="btn-action-retry" type="button" onClick={() => onAction('START')} disabled={!!actionLoading || !canRun} title={!canRun ? 'No run permission' : undefined} className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-brand-600 hover:bg-brand-hover rounded-lg transition-colors disabled:opacity-50">
          <RotateCcw id="icon-retry" className="w-3.5 h-3.5" /><span>{actionLoading === 'START' ? 'Retrying...' : 'Retry'}</span>
        </button>
      )}
      <button 
        id="btn-monitor-errors" 
        type="button" 
        onClick={() => onNavigate('errors')} 
        // className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-semibold  bg-red-50 hover:bg-red-100 border border-red-200 rounded-lg shadow-subtle transition-colors"
        className="inline-flex h-8 w-8 items-center justify-center text-status-danger hover:bg-red-100 bg-red-50 border border-red-200 rounded-lg shadow-subtle transition-colors disabled:opacity-50"
      >
        <AlertTriangle id="icon-error-logs" className="w-4 h-4" />
      </button>
      <button
        id="btn-monitor-mapping"
        type="button"
        onClick={() => onNavigate('mapping')}
        title={isEditingLocked ? `Editing locked while ${status}` : 'Column mapping'}
        aria-label="Column mapping"
        className="inline-flex h-8 w-8 items-center justify-center text-content-secondary hover:text-content-primary bg-white hover:bg-surface-50 border border-surface-300 rounded-lg shadow-subtle transition-colors disabled:opacity-50"
      >
        <Columns className="w-4 h-4" />
      </button>
      <button
        id="btn-monitor-settings"
        type="button"
        disabled={!canEditSettings}
        onClick={() => onNavigate('settings')}
        title={isEditingLocked ? `Editing locked while ${status}` : 'Settings'}
        aria-label="Settings"
        className="inline-flex h-8 w-8 items-center justify-center text-content-secondary hover:text-content-primary bg-white hover:bg-surface-50 border border-surface-300 rounded-lg shadow-subtle transition-colors disabled:opacity-50"
      >
        <Settings className="w-4 h-4" />
      </button>
      <button 
        id="btn-action-export" 
        type="button" onClick={() => onAction('EXPORT')} 
        disabled={exportLoading || !status || ['DRAFT', 'NOT_VALIDATED', 'INVALID'].includes(status)} 
        title={['DRAFT', 'NOT_VALIDATED', 'INVALID'].includes(status) ? 'Validate before export' : undefined} 
        className="inline-flex h-8 w-8 items-center justify-center text-content-secondary hover:text-content-primary bg-white hover:bg-surface-50 border border-surface-300 rounded-lg shadow-subtle transition-colors disabled:opacity-50"
      >
        <Download id="icon-export" className="w-4 h-4" />
      </button>
    </div>
  </header>
  );
};

export default MonitorHeader;
