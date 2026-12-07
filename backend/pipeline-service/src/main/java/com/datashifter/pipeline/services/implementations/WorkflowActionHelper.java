package com.datashifter.pipeline.services.implementations;

import com.datashifter.common.dtos.WorkflowDtos.WorkflowAction;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.enums.PipelineStatus;
import com.datashifter.common.enums.WorkflowStatus;
import com.datashifter.common.events.KafkaTopics;
import com.datashifter.common.events.PipelineEvents.PipelineCommandEvent;
import com.datashifter.common.events.PipelineEvents.PipelineJobEvent;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.Pipeline;
import com.datashifter.common.models.Workflow;
import com.datashifter.common.models.WorkflowEdge;
import com.datashifter.common.models.WorkflowNode;
import com.datashifter.common.repositories.CommonWorkflowRepository;
import com.datashifter.common.security.UserContext;
import com.datashifter.common.services.SubscriptionLimitChecker;
import com.datashifter.pipeline.repositories.PipelineRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
public class WorkflowActionHelper {

    private final CommonWorkflowRepository workflowRepository;
    private final PipelineRepository pipelineRepository;
    private final EntityManager entityManager;
    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final StringRedisTemplate redisTemplate;
    private final SubscriptionLimitChecker limitChecker;

    public void startOrRerunWorkflow(
            Workflow workflow,
            WorkflowAction actionType,
            List<WorkflowNode> nodes,
            List<WorkflowEdge> edges,
            Map<String, Pipeline> pipelineMap,
            WorkflowCanvasHelper.TopologyAnalysis topology) {
        UserContext.assertPermission(Permissions.WORKFLOW_RUN);
        if (workflow.getStatus() == WorkflowStatus.RUNNING) {
            throw new DatashifterException("Workflow is already running.");
        }
        if (nodes.isEmpty()) {
            throw new DatashifterException("Workflow must have at least one pipeline before starting.");
        }
        if (topology.chainCount != 1 || topology.orderedNodes.size() != nodes.size()) {
            throw new DatashifterException(String.format(
                    "Before running a workflow, there must be only one connected chain of pipelines (currently %d chains).",
                    topology.chainCount));
        }
        if (!topology.validationErrors.isEmpty()) {
            throw new DatashifterException(String.join(" ", topology.validationErrors));
        }

        String orgId = UserContext.getCurrentOrgId();
        long runningCount = pipelineRepository.findByOrgId(orgId).stream()
                .filter(p -> p.getStatus() == PipelineStatus.RUNNING)
                .count();
        limitChecker.assertCanRunParallel(orgId, runningCount);

        Map<String, List<String>> outgoingMap = new HashMap<>();
        Map<String, List<String>> incomingMap = new HashMap<>();
        for (WorkflowEdge e : edges) {
            outgoingMap.computeIfAbsent(e.getSourcePipelineId(), k -> new ArrayList<>()).add(e.getTargetPipelineId());
            incomingMap.computeIfAbsent(e.getTargetPipelineId(), k -> new ArrayList<>()).add(e.getSourcePipelineId());
        }

        List<String> targetPipelineIds = new ArrayList<>();
        Set<String> downstreamIds = new HashSet<>();

        if (actionType == WorkflowAction.START) {
            targetPipelineIds.add(topology.orderedNodes.get(0).getPipelineId());
            for (int i = 1; i < topology.orderedNodes.size(); i++) {
                downstreamIds.add(topology.orderedNodes.get(i).getPipelineId());
            }
        } else {
            Set<String> erroredSet = new LinkedHashSet<>();
            for (WorkflowNode n : topology.orderedNodes) {
                Pipeline p = pipelineMap.get(n.getPipelineId());
                if (p != null && p.getStatus() == PipelineStatus.ERRORED) {
                    erroredSet.add(n.getPipelineId());
                }
            }
            for (String errPid : erroredSet) {
                if (!hasAncestorInSet(errPid, incomingMap, erroredSet)) {
                    targetPipelineIds.add(errPid);
                }
            }
            if (targetPipelineIds.isEmpty()) {
                for (WorkflowNode n : topology.orderedNodes) {
                    String pid = n.getPipelineId();
                    Pipeline p = pipelineMap.get(pid);
                    if (p == null || p.getStatus() == PipelineStatus.COMPLETED) continue;
                    List<String> preds = incomingMap.getOrDefault(pid, List.of());
                    boolean allPredsCompleted = preds.stream().allMatch(predId -> {
                        Pipeline pred = pipelineMap.get(predId);
                        return pred != null && pred.getStatus() == PipelineStatus.COMPLETED;
                    });
                    if (allPredsCompleted) {
                        targetPipelineIds.add(pid);
                    }
                }
            }
            if (targetPipelineIds.isEmpty()) {
                targetPipelineIds.add(topology.orderedNodes.get(0).getPipelineId());
            }
            Deque<String> queue = new ArrayDeque<>(targetPipelineIds);
            while (!queue.isEmpty()) {
                String curr = queue.poll();
                for (String child : outgoingMap.getOrDefault(curr, List.of())) {
                    if (!targetPipelineIds.contains(child) && downstreamIds.add(child)) {
                        queue.add(child);
                    }
                }
            }
        }

        Set<String> targetSet = new LinkedHashSet<>(targetPipelineIds);
        for (WorkflowNode node : topology.orderedNodes) {
            String pid = node.getPipelineId();
            Pipeline p = pipelineMap.get(pid);
            if (p == null) continue;

            if (actionType == WorkflowAction.START || downstreamIds.contains(pid)) {
                clearPipelineCheckpoints(pid);
                p.setStatus(PipelineStatus.VALIDATED);
                pipelineRepository.save(p);
            } else if (targetSet.contains(pid)) {
                if (actionType == WorkflowAction.RERUN_FAILED_STAGE) {
                    clearPipelineCheckpoints(pid);
                } else {
                    entityManager.createQuery("DELETE FROM ErrorLog e WHERE e.pipelineId = :pipelineId")
                            .setParameter("pipelineId", pid)
                            .executeUpdate();
                    if (redisTemplate.opsForHash() != null) {
                        redisTemplate.opsForHash().put("pipeline:" + pid + ":stats", "errorsSkipped", "0");
                    }
                }
                p.setStatus(PipelineStatus.VALIDATED);
                pipelineRepository.save(p);
            }
        }

        List<Pipeline> startedPipelines = new ArrayList<>();
        for (String targetPid : targetSet) {
            Pipeline targetPipeline = pipelineMap.get(targetPid);
            if (targetPipeline == null) {
                throw new DatashifterException("Target pipeline not found for workflow execution.");
            }
            targetPipeline.setStatus(PipelineStatus.RUNNING);
            pipelineRepository.save(targetPipeline);
            startedPipelines.add(targetPipeline);
        }

        workflow.setStatus(WorkflowStatus.RUNNING);
        workflow.setCurrentPipelineId(startedPipelines.get(0).getId());
        workflowRepository.save(workflow);

        String jobAction = (actionType == WorkflowAction.RERUN_FROM_CHECKPOINT) ? "RESUME" : "START";
        for (Pipeline startedPipeline : startedPipelines) {
            kafkaTemplate.send(KafkaTopics.PIPELINE_JOBS,
                    PipelineJobEvent.builder()
                            .pipelineId(startedPipeline.getId())
                            .action(jobAction)
                            .timestamp(Instant.now())
                            .build());
            log.info("Workflow '{}' ({}) triggered action {} on pipeline '{}' ({}) with jobAction={}",
                    workflow.getName(), workflow.getId(), actionType,
                    startedPipeline.getName(), startedPipeline.getId(), jobAction);
        }
    }

    public void pauseWorkflow(Workflow workflow, Map<String, Pipeline> pipelineMap) {
        UserContext.assertPermission(Permissions.WORKFLOW_PAUSE);
        if (workflow.getStatus() != WorkflowStatus.RUNNING) {
            throw new DatashifterException("Only a running workflow can be paused.");
        }
        workflow.setStatus(WorkflowStatus.PAUSED);
        workflowRepository.save(workflow);

        Set<String> pausedIds = new HashSet<>();
        for (Pipeline p : pipelineMap.values()) {
            if (p.getStatus() == PipelineStatus.RUNNING) {
                p.setStatus(PipelineStatus.PAUSED);
                pipelineRepository.save(p);
                pausedIds.add(p.getId());
                kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                        PipelineCommandEvent.builder()
                                .pipelineId(p.getId())
                                .command("PAUSE")
                                .timestamp(Instant.now())
                                .build());
            }
        }
        String activePipelineId = workflow.getCurrentPipelineId();
        if (activePipelineId != null && !pausedIds.contains(activePipelineId)) {
            pipelineRepository.findById(activePipelineId).ifPresent(p -> {
                if (p.getStatus() == PipelineStatus.RUNNING) {
                    p.setStatus(PipelineStatus.PAUSED);
                    pipelineRepository.save(p);
                    kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                            PipelineCommandEvent.builder()
                                    .pipelineId(activePipelineId)
                                    .command("PAUSE")
                                    .timestamp(Instant.now())
                                    .build());
                }
            });
        }
        log.info("Paused workflow '{}' ({})", workflow.getName(), workflow.getId());
    }

    public void resumeWorkflow(Workflow workflow, Map<String, Pipeline> pipelineMap) {
        UserContext.assertPermission(Permissions.WORKFLOW_RUN);
        if (workflow.getStatus() != WorkflowStatus.PAUSED) {
            throw new DatashifterException("Only a paused workflow can be resumed.");
        }
        workflow.setStatus(WorkflowStatus.RUNNING);
        workflowRepository.save(workflow);

        Set<String> resumedIds = new HashSet<>();
        for (Pipeline p : pipelineMap.values()) {
            if (p.getStatus() == PipelineStatus.PAUSED) {
                p.setStatus(PipelineStatus.RUNNING);
                pipelineRepository.save(p);
                resumedIds.add(p.getId());
                kafkaTemplate.send(KafkaTopics.PIPELINE_JOBS,
                        PipelineJobEvent.builder()
                                .pipelineId(p.getId())
                                .action("RESUME")
                                .timestamp(Instant.now())
                                .build());
            }
        }
        String activePipelineId = workflow.getCurrentPipelineId();
        if (activePipelineId != null && !resumedIds.contains(activePipelineId)) {
            pipelineRepository.findById(activePipelineId).ifPresent(p -> {
                p.setStatus(PipelineStatus.RUNNING);
                pipelineRepository.save(p);
                kafkaTemplate.send(KafkaTopics.PIPELINE_JOBS,
                        PipelineJobEvent.builder()
                                .pipelineId(activePipelineId)
                                .action("RESUME")
                                .timestamp(Instant.now())
                                .build());
            });
        }
        log.info("Resumed workflow '{}' ({})", workflow.getName(), workflow.getId());
    }

    public void stopWorkflow(Workflow workflow, Map<String, Pipeline> pipelineMap) {
        UserContext.assertPermission(Permissions.WORKFLOW_STOP);
        if (workflow.getStatus() != WorkflowStatus.RUNNING
                && workflow.getStatus() != WorkflowStatus.PAUSED) {
            throw new DatashifterException("Workflow is not currently running or paused.");
        }
        String activePipelineId = workflow.getCurrentPipelineId();
        workflow.setStatus(WorkflowStatus.STOPPED);
        workflow.setCurrentPipelineId(null);
        workflowRepository.save(workflow);

        Set<String> stoppedIds = new HashSet<>();
        for (Pipeline p : pipelineMap.values()) {
            if (p.getStatus() == PipelineStatus.RUNNING || p.getStatus() == PipelineStatus.PAUSED) {
                p.setStatus(PipelineStatus.ERRORED);
                pipelineRepository.save(p);
                stoppedIds.add(p.getId());
                kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                        PipelineCommandEvent.builder()
                                .pipelineId(p.getId())
                                .command("STOP")
                                .timestamp(Instant.now())
                                .build());
            }
        }
        if (activePipelineId != null && !stoppedIds.contains(activePipelineId)) {
            pipelineRepository.findById(activePipelineId).ifPresent(p -> {
                if (p.getStatus() == PipelineStatus.RUNNING || p.getStatus() == PipelineStatus.PAUSED) {
                    p.setStatus(PipelineStatus.ERRORED);
                    pipelineRepository.save(p);
                    kafkaTemplate.send(KafkaTopics.PIPELINE_COMMANDS,
                            PipelineCommandEvent.builder()
                                    .pipelineId(activePipelineId)
                                    .command("STOP")
                                    .timestamp(Instant.now())
                                    .build());
                }
            });
        }
        log.info("Stopped workflow '{}' ({})", workflow.getName(), workflow.getId());
    }

    private boolean hasAncestorInSet(String startPid, Map<String, List<String>> incomingMap, Set<String> targetSet) {
        Set<String> visited = new HashSet<>();
        Deque<String> queue = new ArrayDeque<>(incomingMap.getOrDefault(startPid, List.of()));
        while (!queue.isEmpty()) {
            String curr = queue.poll();
            if (!visited.add(curr)) continue;
            if (targetSet.contains(curr)) {
                return true;
            }
            queue.addAll(incomingMap.getOrDefault(curr, List.of()));
        }
        return false;
    }

    public void clearPipelineCheckpoints(String pipelineId) {
        entityManager.createQuery("DELETE FROM ChunkCursor c WHERE c.pipelineId = :pipelineId")
                .setParameter("pipelineId", pipelineId)
                .executeUpdate();
        entityManager.createQuery("DELETE FROM ErrorLog e WHERE e.pipelineId = :pipelineId")
                .setParameter("pipelineId", pipelineId)
                .executeUpdate();
        var checkpointKeys = redisTemplate.keys("pipeline:" + pipelineId + ":table:*:checkpoint");
        if (checkpointKeys != null && !checkpointKeys.isEmpty()) {
            redisTemplate.delete(checkpointKeys);
        }
        redisTemplate.delete("pipeline:" + pipelineId + ":stats");
    }
}
