package com.datashifter.status.service;

import com.datashifter.status.model.ServiceStatusDto;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.InspectContainerResponse;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.ContainerPort;
import com.github.dockerjava.api.model.Event;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.Statistics;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
@RequiredArgsConstructor
public class DockerStatusService {

    private final DockerClient dockerClient;
    private final StatusMapper statusMapper;

    private final AtomicReference<List<ServiceStatusDto>> cachedServices = new AtomicReference<>(List.of());
    private final CopyOnWriteArrayList<SseEmitter> subscribers = new CopyOnWriteArrayList<>();
    private final ScheduledExecutorService refreshScheduler = Executors.newScheduledThreadPool(2);
    private volatile ResultCallback.Adapter<Event> eventsCallback;

    @PostConstruct
    public void init() {
        refreshAndBroadcast();
        refreshScheduler.scheduleWithFixedDelay(this::refreshAndBroadcast, 2, 2, TimeUnit.SECONDS);
        subscribeToDockerEvents();
    }

    @PreDestroy
    public void shutdown() {
        if (eventsCallback != null) {
            closeQuietly(eventsCallback);
        }
        refreshScheduler.shutdownNow();
    }

    public List<ServiceStatusDto> listServices() {
        return cachedServices.get();
    }

    public SseEmitter subscribeToServices() {
        SseEmitter emitter = new SseEmitter(0L);
        subscribers.add(emitter);

        emitter.onCompletion(() -> subscribers.remove(emitter));
        emitter.onTimeout(() -> {
            subscribers.remove(emitter);
            emitter.complete();
        });
        emitter.onError(ex -> subscribers.remove(emitter));

        try {
            emitter.send(SseEmitter.event().name("services").data(cachedServices.get()));
        } catch (IOException e) {
            subscribers.remove(emitter);
            emitter.completeWithError(e);
        }

        return emitter;
    }

    public void restartService(String name) {
        Container container = findContainerByName(name)
                .orElseThrow(() -> new IllegalArgumentException("Container not found: " + name));

        List<ServiceStatusDto> updated = cachedServices.get().stream()
                .map(dto -> dto.name().equalsIgnoreCase(name)
                        ? new ServiceStatusDto(dto.name(), dto.port(), "starting", "0s", 0.0, 0.0, dto.group())
                        : dto)
                .toList();
        cachedServices.set(updated);
        broadcastServices(updated);

        dockerClient.restartContainerCmd(container.getId()).exec();
    }

    private void refreshAndBroadcast() {
        try {
            List<ServiceStatusDto> fresh = fetchServicesFromDocker();
            List<ServiceStatusDto> previous = cachedServices.getAndSet(fresh);
            if (!fresh.equals(previous)) {
                broadcastServices(fresh);
            }
        } catch (Exception e) {
            log.warn("Failed to refresh service statuses: {}", e.getMessage());
        }
    }

    private void broadcastServices(List<ServiceStatusDto> services) {
        for (SseEmitter emitter : subscribers) {
            try {
                emitter.send(SseEmitter.event().name("services").data(services));
            } catch (IOException e) {
                subscribers.remove(emitter);
                emitter.completeWithError(e);
            } catch (Exception e) {
                subscribers.remove(emitter);
            }
        }
    }

    private void subscribeToDockerEvents() {
        ResultCallback.Adapter<Event> callback = new ResultCallback.Adapter<>() {
            @Override
            public void onNext(Event event) {
                refreshScheduler.execute(DockerStatusService.this::refreshAndBroadcast);
            }

            @Override
            public void onError(Throwable throwable) {
                log.warn("Docker events stream error: {}", throwable.getMessage());
            }
        };
        this.eventsCallback = callback;
        dockerClient.eventsCmd()
                .withEventFilter("start", "stop", "die", "kill", "restart", "health_status")
                .exec(callback);
    }

    private List<ServiceStatusDto> fetchServicesFromDocker() {
        List<Container> containers = dockerClient.listContainersCmd()
                .withShowAll(true)
                .exec();

        Instant now = Instant.now();
        return containers.parallelStream().map(container -> {
            String name = extractName(container);
            Integer port = extractPort(container);

            String state = container.getState();
            Long exitCode = null;
            String healthStatus = null;
            Instant startedAt = null;

            try {
                InspectContainerResponse inspect = dockerClient.inspectContainerCmd(container.getId()).exec();
                if (inspect.getState() != null) {
                    if (inspect.getState().getStatus() != null) {
                        state = inspect.getState().getStatus();
                    }
                    exitCode = inspect.getState().getExitCodeLong();
                    if (inspect.getState().getHealth() != null) {
                        healthStatus = inspect.getState().getHealth().getStatus();
                    }
                    if (inspect.getState().getStartedAt() != null && !inspect.getState().getStartedAt().isBlank()) {
                        startedAt = Instant.parse(inspect.getState().getStartedAt());
                    }
                }
            } catch (Exception e) {
                log.debug("Failed to inspect container {}: {}", name, e.getMessage());
            }

            String mappedStatus = statusMapper.mapStatus(state, exitCode, healthStatus, startedAt, now);
            String uptime = statusMapper.formatUptime(startedAt, now, mappedStatus);
            String group = statusMapper.determineGroup(name);

            double cpuPercent = 0.0;
            double memoryMb = 0.0;
            if (StatusMapper.STATUS_RUNNING.equals(mappedStatus) || StatusMapper.STATUS_STARTED.equals(mappedStatus)) {
                Statistics stats = fetchStatsOnce(container.getId());
                cpuPercent = statusMapper.calculateCpuPercent(stats);
                memoryMb = statusMapper.calculateMemoryMb(stats);
            }

            return new ServiceStatusDto(name, port, mappedStatus, uptime, cpuPercent, memoryMb, group);
        })
        .sorted(Comparator.comparing(ServiceStatusDto::group).thenComparing(ServiceStatusDto::name))
        .toList();
    }

    public List<String> getRecentLogs(String name, int tail) {
        Container container = findContainerByName(name)
                .orElseThrow(() -> new IllegalArgumentException("Container not found: " + name));

        List<String> lines = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch latch = new CountDownLatch(1);

        try (ResultCallback.Adapter<Frame> callback = new ResultCallback.Adapter<>() {
            @Override
            public void onNext(Frame frame) {
                String line = new String(frame.getPayload(), StandardCharsets.UTF_8).stripTrailing();
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }

            @Override
            public void onComplete() {
                latch.countDown();
            }

            @Override
            public void onError(Throwable throwable) {
                latch.countDown();
            }
        }) {
            dockerClient.logContainerCmd(container.getId())
                    .withStdOut(true)
                    .withStdErr(true)
                    .withTail(tail)
                    .withTimestamps(true)
                    .exec(callback);

            latch.await(5, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn("Error reading logs for {}: {}", name, e.getMessage());
        }

        return lines;
    }

    public void streamLogs(String name, SseEmitter emitter) {
        Container container = findContainerByName(name)
                .orElseThrow(() -> new IllegalArgumentException("Container not found: " + name));

        ResultCallback.Adapter<Frame> callback = new ResultCallback.Adapter<>() {
            @Override
            public void onNext(Frame frame) {
                String line = new String(frame.getPayload(), StandardCharsets.UTF_8).stripTrailing();
                if (!line.isEmpty()) {
                    try {
                        emitter.send(SseEmitter.event().name("log").data(line));
                    } catch (IOException e) {
                        closeQuietly(this);
                        emitter.completeWithError(e);
                    }
                }
            }

            @Override
            public void onComplete() {
                emitter.complete();
            }

            @Override
            public void onError(Throwable throwable) {
                emitter.completeWithError(throwable);
            }
        };

        emitter.onCompletion(() -> closeQuietly(callback));
        emitter.onTimeout(() -> {
            closeQuietly(callback);
            emitter.complete();
        });
        emitter.onError(ex -> closeQuietly(callback));

        dockerClient.logContainerCmd(container.getId())
                .withStdOut(true)
                .withStdErr(true)
                .withFollowStream(true)
                .withTail(100)
                .withTimestamps(true)
                .exec(callback);
    }

    private Optional<Container> findContainerByName(String name) {
        return dockerClient.listContainersCmd()
                .withShowAll(true)
                .exec()
                .stream()
                .filter(c -> extractName(c).equalsIgnoreCase(name))
                .findFirst();
    }

    private Statistics fetchStatsOnce(String containerId) {
        AtomicReference<Statistics> ref = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        try (ResultCallback.Adapter<Statistics> callback = new ResultCallback.Adapter<>() {
            @Override
            public void onNext(Statistics stats) {
                ref.set(stats);
                latch.countDown();
            }

            @Override
            public void onError(Throwable throwable) {
                latch.countDown();
            }

            @Override
            public void onComplete() {
                latch.countDown();
            }
        }) {
            dockerClient.statsCmd(containerId).withNoStream(true).exec(callback);
            latch.await(2, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.debug("Failed to fetch stats for {}: {}", containerId, e.getMessage());
        }
        return ref.get();
    }

    private String extractName(Container container) {
        if (container.getNames() != null && container.getNames().length > 0) {
            String raw = container.getNames()[0];
            return raw.startsWith("/") ? raw.substring(1) : raw;
        }
        return container.getId().substring(0, Math.min(12, container.getId().length()));
    }

    private Integer extractPort(Container container) {
        if (container.getPorts() == null) {
            return null;
        }
        for (ContainerPort port : container.getPorts()) {
            if (port.getPublicPort() != null) {
                return port.getPublicPort();
            }
        }
        for (ContainerPort port : container.getPorts()) {
            if (port.getPrivatePort() != null) {
                return port.getPrivatePort();
            }
        }
        return null;
    }

    private void closeQuietly(Closeable closeable) {
        try {
            closeable.close();
        } catch (IOException ignored) {
        }
    }
}
