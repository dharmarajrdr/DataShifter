package com.datashifter.pipeline.state;

public class DeployedState implements LifecycleState {

    public static final DeployedState INSTANCE = new DeployedState();

    @Override
    public String getName() {
        return "DEPLOYED";
    }

    @Override
    public boolean canEdit() {
        return false;
    }

    @Override
    public LifecycleState start() {
        return RunningState.INSTANCE;
    }

    @Override
    public LifecycleState undeploy() {
        return ValidatedState.INSTANCE;
    }
}
