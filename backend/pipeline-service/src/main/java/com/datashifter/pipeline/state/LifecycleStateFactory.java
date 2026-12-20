package com.datashifter.pipeline.state;

import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;

/**
 * Factory mapping {@link PipelineStatus} and {@link WorkflowStatus} to {@link LifecycleState}.
 */
public final class LifecycleStateFactory {

    private LifecycleStateFactory() {}

    public static LifecycleState fromPipelineStatus(PipelineStatus status) {
        if (status == null) {
            return DraftState.INSTANCE;
        }
        return switch (status) {
            case DRAFT, NOT_VALIDATED, INVALID -> DraftState.INSTANCE;
            case VALIDATED -> ValidatedState.INSTANCE;
            case DEPLOYED -> DeployedState.INSTANCE;
            case RUNNING -> RunningState.INSTANCE;
            case STOPPED, PAUSED -> StoppedState.INSTANCE;
            case COMPLETED -> CompletedState.INSTANCE;
            case FAILED, ERRORED -> FailedState.INSTANCE;
        };
    }

    public static LifecycleState fromWorkflowStatus(WorkflowStatus status) {
        if (status == null) {
            return DraftState.INSTANCE;
        }
        return switch (status) {
            case DRAFT -> DraftState.INSTANCE;
            case VALIDATED, READY -> ValidatedState.INSTANCE;
            case DEPLOYED -> DeployedState.INSTANCE;
            case RUNNING -> RunningState.INSTANCE;
            case STOPPED, PAUSED -> StoppedState.INSTANCE;
            case COMPLETED -> CompletedState.INSTANCE;
            case FAILED, ERRORED -> FailedState.INSTANCE;
        };
    }

    public static PipelineStatus toPipelineStatus(LifecycleState state) {
        return PipelineStatus.valueOf(state.getName());
    }

    public static WorkflowStatus toWorkflowStatus(LifecycleState state) {
        return WorkflowStatus.valueOf(state.getName());
    }
}
