import { LifecycleState } from './LifecycleState';

export class ValidatedState extends LifecycleState {
  constructor() {
    super('VALIDATED', ['DEPLOYED', 'DRAFT', 'VALIDATED']);
  }

  canEdit() {
    return true;
  }

  canDeploy() {
    return true;
  }

  getAvailableActions() {
    return ['DEPLOY', 'EDIT', 'VALIDATE'];
  }
}

export default ValidatedState;
