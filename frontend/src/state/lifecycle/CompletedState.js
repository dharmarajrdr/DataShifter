import { LifecycleState } from './LifecycleState';

export class CompletedState extends LifecycleState {
  constructor() {
    super('COMPLETED', ['RUNNING', 'VALIDATED', 'DRAFT']);
  }

  canEdit() {
    return true;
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

export default CompletedState;
