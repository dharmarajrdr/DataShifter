package com.datashifter.pipeline.repositories;

import com.datashifter.pipeline.models.WorkerNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface WorkerNodeRepository extends JpaRepository<WorkerNode, UUID> {
    Optional<WorkerNode> findByName(String name);
    boolean existsByName(String name);
}
