package com.datashifter.pipeline.state;

public class RunningState implements LifecycleState {

    public static final RunningState INSTANCE = new RunningState();

    @Override
    public String getName() {
        return "RUNNING";
    }

    @Override
    public boolean canEdit() {
        return false;
    }

    @Override
    public LifecycleState stop() {
        return StoppedState.INSTANCE;
    }

    @Override
    public LifecycleState complete() {
        return CompletedState.INSTANCE;
    }

    @Override
    public LifecycleState fail() {
        return FailedState.INSTANCE;
    }
}
