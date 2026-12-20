package com.datashifter.pipeline.repositories;

import com.datashifter.pipeline.models.DeploymentGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface DeploymentGroupRepository extends JpaRepository<DeploymentGroup, UUID> {
    Optional<DeploymentGroup> findByName(String name);
    boolean existsByName(String name);
    Optional<DeploymentGroup> findByIsDefaultTrue();
}
