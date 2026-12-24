import { Play, PowerOff, Rocket } from 'lucide-react';

export const DeployButton = ({ onClick, disabled, loading, id = 'btn-action-deploy' }) => (
  <button
    id={id}
    type="button"
    onClick={onClick}
    disabled={disabled}
    className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-indigo-600 hover:bg-indigo-700 rounded-lg transition-colors disabled:opacity-50"
  >
    <Rocket className="w-3.5 h-3.5" />
    <span>{loading ? 'Deploying...' : 'Deploy'}</span>
  </button>
);

export const UndeployButton = ({ onClick, disabled, loading, id = 'btn-action-undeploy' }) => (
  <button
    id={id}
    type="button"
    onClick={onClick}
    disabled={disabled}
    className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-amber-700 bg-amber-50 hover:bg-amber-100 border border-amber-200 rounded-lg transition-colors disabled:opacity-50"
  >
    <PowerOff className="w-3.5 h-3.5" />
    <span>{loading ? 'Undeploying...' : 'Undeploy'}</span>
  </button>
);

export const StartButton = ({ onClick, disabled, loading, id = 'btn-action-start' }) => (
  <button
    id={id}
    type="button"
    onClick={onClick}
    disabled={disabled}
    className="inline-flex items-center gap-1 px-3 py-1.5 text-xs font-semibold text-white bg-emerald-600 hover:bg-emerald-700 rounded-lg transition-colors disabled:opacity-50"
  >
    <Play className="w-3.5 h-3.5" />
    <span>{loading ? 'Starting...' : 'Start'}</span>
  </button>
);
