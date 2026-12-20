import {
  LifecycleStateFactory,
  DraftState,
  ValidatedState,
  DeployedState,
  RunningState,
  StoppedState,
  CompletedState,
  FailedState,
} from './index';

describe('LifecycleState Pattern', () => {
  test('LifecycleStateFactory resolves all lifecycle states', () => {
    expect(LifecycleStateFactory.getState('DRAFT')).toBeInstanceOf(DraftState);
    expect(LifecycleStateFactory.getState('VALIDATED')).toBeInstanceOf(ValidatedState);
    expect(LifecycleStateFactory.getState('DEPLOYED')).toBeInstanceOf(DeployedState);
    expect(LifecycleStateFactory.getState('RUNNING')).toBeInstanceOf(RunningState);
    expect(LifecycleStateFactory.getState('STOPPED')).toBeInstanceOf(StoppedState);
    expect(LifecycleStateFactory.getState('COMPLETED')).toBeInstanceOf(CompletedState);
    expect(LifecycleStateFactory.getState('FAILED')).toBeInstanceOf(FailedState);
  });

  test('DRAFT cannot transition to COMPLETED or DEPLOYED', () => {
    const draft = LifecycleStateFactory.getState('DRAFT');
    expect(draft.canTransitionTo('COMPLETED')).toBe(false);
    expect(draft.canTransitionTo('DEPLOYED')).toBe(false);
    expect(draft.canTransitionTo('VALIDATED')).toBe(true);
    expect(draft.canEdit()).toBe(true);
    expect(draft.canDeploy()).toBe(false);
    expect(draft.canUndeploy()).toBe(false);
    expect(draft.canStart()).toBe(false);
    expect(draft.getAvailableActions()).toEqual(['VALIDATE', 'EDIT']);
  });

  test('VALIDATED can deploy and edit, but cannot start or undeploy', () => {
    const validated = LifecycleStateFactory.getState('VALIDATED');
    expect(validated.canEdit()).toBe(true);
    expect(validated.canDeploy()).toBe(true);
    expect(validated.canUndeploy()).toBe(false);
    expect(validated.canStart()).toBe(false);
    expect(validated.canTransitionTo('DEPLOYED')).toBe(true);
    expect(validated.getAvailableActions()).toEqual(['DEPLOY', 'EDIT', 'VALIDATE']);
  });

  test('DEPLOYED locks editing and allows start and undeploy', () => {
    const deployed = LifecycleStateFactory.getState('DEPLOYED');
    expect(deployed.canEdit()).toBe(false);
    expect(deployed.canDeploy()).toBe(false);
    expect(deployed.canUndeploy()).toBe(true);
    expect(deployed.canStart()).toBe(true);
    expect(deployed.canTransitionTo('RUNNING')).toBe(true);
    expect(deployed.canTransitionTo('VALIDATED')).toBe(true);
    expect(deployed.getAvailableActions()).toEqual(['START', 'UNDEPLOY']);
  });

  test('RUNNING locks editing and disallows deploy, undeploy, and start', () => {
    const running = LifecycleStateFactory.getState('RUNNING');
    expect(running.canEdit()).toBe(false);
    expect(running.canDeploy()).toBe(false);
    expect(running.canUndeploy()).toBe(false);
    expect(running.canStart()).toBe(false);
    expect(running.canTransitionTo('STOPPED')).toBe(true);
    expect(running.canTransitionTo('COMPLETED')).toBe(true);
    expect(running.canTransitionTo('FAILED')).toBe(true);
    expect(running.getAvailableActions()).toEqual(['PAUSE', 'STOP']);
  });

  test.each(['STOPPED', 'COMPLETED', 'FAILED'])('%s allows start, undeploy, and edit', (status) => {
    const state = LifecycleStateFactory.getState(status);
    expect(state.canEdit()).toBe(true);
    expect(state.canDeploy()).toBe(false);
    expect(state.canUndeploy()).toBe(true);
    expect(state.canStart()).toBe(true);
    expect(state.getAvailableActions()).toEqual(['START', 'UNDEPLOY', 'EDIT']);
  });
});
