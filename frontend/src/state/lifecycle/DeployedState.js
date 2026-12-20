import { LifecycleState } from './LifecycleState';

export class DeployedState extends LifecycleState {
  constructor() {
    super('DEPLOYED', ['RUNNING', 'VALIDATED', 'DRAFT']);
  }

  canUndeploy() {
    return true;
  }

  canStart() {
    return true;
  }

  getAvailableActions() {
    return ['START', 'UNDEPLOY'];
  }
}

export default DeployedState;
