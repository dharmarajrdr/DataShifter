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
@Table(name = "deployment_groups")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EqualsAndHashCode(of = "id")
@ToString(exclude = "nodes")
public class DeploymentGroup {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, unique = true)
    private String name;

    private String description;

    @Column(name = "is_default", nullable = false)
    @Builder.Default
    private boolean isDefault = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "communication_mode", nullable = false)
    @Builder.Default
    private CommunicationMode communicationMode = CommunicationMode.PULL;

    @Column(name = "selection_strategy", nullable = false)
    @Builder.Default
    private String selectionStrategy = "WEIGHTED_LOAD";

    @Column(name = "max_cpu_percent")
    private Double maxCpuPercent;

    @Column(name = "min_free_memory_percent")
    private Double minFreeMemoryPercent;

    @ManyToMany
    @JoinTable(
        name = "deployment_group_nodes",
        joinColumns = @JoinColumn(name = "deployment_group_id"),
        inverseJoinColumns = @JoinColumn(name = "worker_node_id")
    )
    @Builder.Default
    private Set<WorkerNode> nodes = new HashSet<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;
}
