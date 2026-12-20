package com.datashifter.pipeline.state;

import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class LifecycleStateTest {

    @Test
    void validTransitionsFollowLifecycle() {
        LifecycleState draft = DraftState.INSTANCE;
        LifecycleState validated = draft.validate();
        assertEquals("VALIDATED", validated.getName());

        LifecycleState deployed = validated.deploy();
        assertEquals("DEPLOYED", deployed.getName());

        LifecycleState running = deployed.start();
        assertEquals("RUNNING", running.getName());

        LifecycleState stopped = running.stop();
        assertEquals("STOPPED", stopped.getName());
        assertEquals("RUNNING", stopped.start().getName());
        assertEquals("VALIDATED", stopped.undeploy().getName());

        LifecycleState completed = running.complete();
        assertEquals("COMPLETED", completed.getName());
        assertEquals("RUNNING", completed.start().getName());
        assertEquals("VALIDATED", completed.undeploy().getName());

        LifecycleState failed = running.fail();
        assertEquals("FAILED", failed.getName());
        assertEquals("RUNNING", failed.start().getName());
        assertEquals("VALIDATED", failed.undeploy().getName());

        assertEquals("VALIDATED", deployed.undeploy().getName());
    }

    @Test
    void invalidTransitionsThrowIllegalStateException() {
        assertThrows(IllegalStateException.class, () -> DraftState.INSTANCE.deploy());
        assertThrows(IllegalStateException.class, () -> DraftState.INSTANCE.complete());
        assertThrows(IllegalStateException.class, () -> DraftState.INSTANCE.start());
        assertThrows(IllegalStateException.class, () -> ValidatedState.INSTANCE.start());
        assertThrows(IllegalStateException.class, () -> DeployedState.INSTANCE.complete());
        assertThrows(IllegalStateException.class, () -> RunningState.INSTANCE.deploy());
        assertThrows(IllegalStateException.class, () -> RunningState.INSTANCE.undeploy());
    }

    @Test
    void canEditEnforcesReadOnlyLockWhenDeployedOrRunning() {
        assertTrue(DraftState.INSTANCE.canEdit());
        assertTrue(ValidatedState.INSTANCE.canEdit());
        assertFalse(DeployedState.INSTANCE.canEdit());
        assertFalse(RunningState.INSTANCE.canEdit());
        assertTrue(StoppedState.INSTANCE.canEdit());
        assertTrue(CompletedState.INSTANCE.canEdit());
        assertTrue(FailedState.INSTANCE.canEdit());
    }

    @Test
    void factoryMapsPipelineAndWorkflowStatuses() {
        assertSame(DraftState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.DRAFT));
        assertSame(ValidatedState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.VALIDATED));
        assertSame(DeployedState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.DEPLOYED));
        assertSame(RunningState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.RUNNING));
        assertSame(StoppedState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.STOPPED));
        assertSame(CompletedState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.COMPLETED));
        assertSame(FailedState.INSTANCE, LifecycleStateFactory.fromPipelineStatus(PipelineStatus.FAILED));

        assertSame(DraftState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.DRAFT));
        assertSame(ValidatedState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.VALIDATED));
        assertSame(DeployedState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.DEPLOYED));
        assertSame(RunningState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.RUNNING));
        assertSame(StoppedState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.STOPPED));
        assertSame(CompletedState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.COMPLETED));
        assertSame(FailedState.INSTANCE, LifecycleStateFactory.fromWorkflowStatus(WorkflowStatus.FAILED));
    }
}
