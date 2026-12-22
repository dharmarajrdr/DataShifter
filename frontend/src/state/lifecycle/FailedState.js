import { LifecycleState } from './LifecycleState';

export class FailedState extends LifecycleState {
  constructor() {
    super('FAILED', ['RUNNING', 'VALIDATED', 'DRAFT']);
  }

  canEdit() {
    return false;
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

export default FailedState;
