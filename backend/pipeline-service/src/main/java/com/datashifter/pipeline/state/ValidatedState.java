package com.datashifter.pipeline.state;

public class ValidatedState implements LifecycleState {

    public static final ValidatedState INSTANCE = new ValidatedState();

    @Override
    public String getName() {
        return "VALIDATED";
    }

    @Override
    public LifecycleState validate() {
        return this;
    }

    @Override
    public LifecycleState deploy() {
        return DeployedState.INSTANCE;
    }
}
