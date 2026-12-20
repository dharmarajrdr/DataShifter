import { DraftState } from './DraftState';
import { ValidatedState } from './ValidatedState';
import { DeployedState } from './DeployedState';
import { RunningState } from './RunningState';
import { StoppedState } from './StoppedState';
import { CompletedState } from './CompletedState';
import { FailedState } from './FailedState';

const STATE_MAP = {
  DRAFT: DraftState,
  NOT_VALIDATED: DraftState,
  INVALID: DraftState,
  VALIDATED: ValidatedState,
  READY: ValidatedState,
  DEPLOYED: DeployedState,
  RUNNING: RunningState,
  STOPPED: StoppedState,
  PAUSED: StoppedState,
  COMPLETED: CompletedState,
  FAILED: FailedState,
  ERRORED: FailedState,
};

export class LifecycleStateFactory {
  /**
   * Resolve a status string into its corresponding LifecycleState instance.
   * Defaults to DraftState when status is unknown or omitted.
   */
  static getState(status) {
    const key = status ? String(status).toUpperCase() : 'DRAFT';
    const StateClass = STATE_MAP[key] || DraftState;
    return new StateClass();
  }
}

export default LifecycleStateFactory;
