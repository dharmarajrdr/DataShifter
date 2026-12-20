package com.datashifter.pipeline.state;

public class FailedState implements LifecycleState {

    public static final FailedState INSTANCE = new FailedState();

    @Override
    public String getName() {
        return "FAILED";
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
