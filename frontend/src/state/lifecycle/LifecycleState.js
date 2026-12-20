/**
 * Base class for Pipeline & Workflow lifecycle states.
 */
export class LifecycleState {
  constructor(name, allowedTransitions = []) {
    this.name = name;
    this.allowedTransitions = allowedTransitions;
  }

  canEdit() {
    return false;
  }

  canDeploy() {
    return false;
  }

  canUndeploy() {
    return false;
  }

  canStart() {
    return false;
  }

  getAvailableActions() {
    return [];
  }

  canTransitionTo(targetState) {
    if (!targetState) return false;
    const normalized = String(targetState).toUpperCase();
    return this.allowedTransitions.includes(normalized);
  }
}

export default LifecycleState;
