package com.datashifter.pipeline.state;

public class CompletedState implements LifecycleState {

    public static final CompletedState INSTANCE = new CompletedState();

    @Override
    public String getName() {
        return "COMPLETED";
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
