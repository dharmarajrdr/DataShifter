package com.datashifter.pipeline.services.implementations;

import com.datashifter.pipeline.dtos.WorkerNodeDtos.*;
import com.datashifter.pipeline.models.DeploymentGroup;
import com.datashifter.pipeline.models.WorkerNode;
import com.datashifter.pipeline.models.WorkerNodeStatus;
import com.datashifter.pipeline.repositories.WorkerNodeRepository;
import com.datashifter.pipeline.services.interfaces.WorkerNodeService;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WorkerNodeServiceImpl implements WorkerNodeService {

    private static final Duration HEALTH_CHECK_TIMEOUT = Duration.ofSeconds(2);

    private final WorkerNodeRepository workerNodeRepository;
    private final DeploymentMapper deploymentMapper;

    @Override
    @Transactional
    public WorkerNodeResponse registerNode(RegisterWorkerNodeRequest request) {
        if (workerNodeRepository.existsByName(request.getName())) {
            throw new IllegalArgumentException("Worker node with name '" + request.getName() + "' already exists");
        }

        boolean reachable = isNodeReachable(request.getHost(), request.getPort());
        WorkerNodeStatus initialStatus = reachable ? WorkerNodeStatus.ONLINE : WorkerNodeStatus.OFFLINE;

        WorkerNode node = WorkerNode.builder()
                .name(request.getName())
                .host(request.getHost())
                .port(request.getPort())
                .authToken(request.getAuthToken())
                .status(initialStatus)
                .lastHeartbeat(reachable ? Instant.now() : null)
                .build();

        WorkerNode saved = workerNodeRepository.save(node);
        log.info("Registered worker node '{}' ({}:{}) with status {}", saved.getName(), saved.getHost(), saved.getPort(), saved.getStatus());
        return deploymentMapper.toWorkerNodeResponse(saved);
    }

    @Override
    @Transactional(readOnly = true)
    public List<WorkerNodeResponse> listNodes() {
        return workerNodeRepository.findAll().stream()
                .map(deploymentMapper::toWorkerNodeResponse)
                .toList();
    }

    @Override
    @Transactional
    public WorkerNodeResponse updateHeartbeat(UUID id, HeartbeatRequest request) {
        WorkerNode node = workerNodeRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Worker node not found: " + id));

        if (request.getCpuUsage() != null) {
            node.setCpuUsage(request.getCpuUsage());
        }
        if (request.getFreeMemoryMb() != null) {
            node.setFreeMemoryMb(request.getFreeMemoryMb());
        }
        if (request.getTotalMemoryMb() != null) {
            node.setTotalMemoryMb(request.getTotalMemoryMb());
        }
        if (request.getActivePipelines() != null) {
            node.setActivePipelines(request.getActivePipelines());
        }
        node.setStatus(request.getStatus() != null ? request.getStatus() : WorkerNodeStatus.ONLINE);
        node.setLastHeartbeat(Instant.now());

        WorkerNode saved = workerNodeRepository.save(node);
        return deploymentMapper.toWorkerNodeResponse(saved);
    }

    @Override
    @Transactional
    public void deleteNode(UUID id) {
        WorkerNode node = workerNodeRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Worker node not found: " + id));

        for (DeploymentGroup group : node.getDeploymentGroups()) {
            group.getNodes().remove(node);
        }
        node.getDeploymentGroups().clear();

        workerNodeRepository.delete(node);
        log.info("Deleted worker node '{}' ({})", node.getName(), id);
    }

    protected boolean isNodeReachable(String host, int port) {
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(HEALTH_CHECK_TIMEOUT)
                .build();

        for (String path : List.of("/actuator/health", "/health")) {
            try {
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("http://" + host + ":" + port + path))
                        .timeout(HEALTH_CHECK_TIMEOUT)
                        .GET()
                        .build();
                HttpResponse<Void> response = client.send(req, HttpResponse.BodyHandlers.discarding());
                if (response.statusCode() >= 200 && response.statusCode() < 300) {
                    return true;
                }
            } catch (Exception e) {
                log.debug("Health check failed for {}:{}{}: {}", host, port, path, e.getMessage());
            }
        }
        try (java.net.Socket socket = new java.net.Socket()) {
            socket.connect(new java.net.InetSocketAddress(host, port), (int) HEALTH_CHECK_TIMEOUT.toMillis());
            return true;
        } catch (Exception e) {
            log.debug("TCP reachability check failed for {}:{}: {}", host, port, e.getMessage());
            return false;
        }
    }
}
