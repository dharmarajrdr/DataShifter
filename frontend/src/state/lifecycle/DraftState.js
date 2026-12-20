import { LifecycleState } from './LifecycleState';

export class DraftState extends LifecycleState {
  constructor() {
    super('DRAFT', ['VALIDATED', 'DRAFT']);
  }

  canEdit() {
    return true;
  }

  getAvailableActions() {
    return ['VALIDATE', 'EDIT'];
  }
}

export default DraftState;
