package com.datashifter.pipeline.state;

public class StoppedState implements LifecycleState {

    public static final StoppedState INSTANCE = new StoppedState();

    @Override
    public String getName() {
        return "STOPPED";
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
