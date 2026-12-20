import { LifecycleState } from './LifecycleState';

export class RunningState extends LifecycleState {
  constructor() {
    super('RUNNING', ['STOPPED', 'COMPLETED', 'FAILED', 'PAUSED']);
  }

  getAvailableActions() {
    return ['PAUSE', 'STOP'];
  }
}

export default RunningState;
