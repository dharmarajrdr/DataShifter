package com.datashifter.pipeline.state;

public class DraftState implements LifecycleState {

    public static final DraftState INSTANCE = new DraftState();

    @Override
    public String getName() {
        return "DRAFT";
    }

    @Override
    public LifecycleState validate() {
        return ValidatedState.INSTANCE;
    }
}
