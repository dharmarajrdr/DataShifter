package com.datashifter.pipeline.state;

/**
 * State Pattern interface for Pipeline and Workflow lifecycles.
 * Each concrete state enforces valid transitions and throws {@link IllegalStateException}
 * for any disallowed transition.
 */
public interface LifecycleState {

    String getName();

    default boolean canEdit() {
        return true;
    }

    default LifecycleState validate() {
        throw new IllegalStateException("Cannot validate from state: " + getName());
    }

    default LifecycleState deploy() {
        throw new IllegalStateException("Cannot deploy from state: " + getName());
    }

    default LifecycleState undeploy() {
        throw new IllegalStateException("Cannot undeploy from state: " + getName());
    }

    default LifecycleState start() {
        throw new IllegalStateException("Cannot start from state: " + getName());
    }

    default LifecycleState stop() {
        throw new IllegalStateException("Cannot stop from state: " + getName());
    }

    default LifecycleState complete() {
        throw new IllegalStateException("Cannot complete from state: " + getName());
    }

    default LifecycleState fail() {
        throw new IllegalStateException("Cannot fail from state: " + getName());
    }
}
