import { LifecycleState } from './LifecycleState';

export class StoppedState extends LifecycleState {
  constructor() {
    super('STOPPED', ['RUNNING', 'VALIDATED', 'DRAFT']);
  }

  canUndeploy() {
    return true;
  }

  canStart() {
    return true;
  }

  getAvailableActions() {
    return ['START', 'UNDEPLOY', 'EDIT'];
  }
}

export default StoppedState;
