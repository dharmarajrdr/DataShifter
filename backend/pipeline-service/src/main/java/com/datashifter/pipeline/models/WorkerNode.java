package com.datashifter.pipeline.models;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(name = "worker_nodes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "id")
@ToString(exclude = "deploymentGroups")
public class WorkerNode {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(nullable = false)
    private String host;

    @Column(nullable = false)
    private Integer port;

    @Column(name = "auth_token")
    private String authToken;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    @Builder.Default
    private WorkerNodeStatus status = WorkerNodeStatus.OFFLINE;

    @Column(name = "cpu_usage")
    private Double cpuUsage;

    @Column(name = "free_memory_mb")
    private Long freeMemoryMb;

    @Column(name = "total_memory_mb")
    private Long totalMemoryMb;

    @Column(name = "active_pipelines")
    private Integer activePipelines;

    @Column(name = "last_heartbeat")
    private Instant lastHeartbeat;

    @ManyToMany(mappedBy = "nodes")
    @Builder.Default
    private Set<DeploymentGroup> deploymentGroups = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
