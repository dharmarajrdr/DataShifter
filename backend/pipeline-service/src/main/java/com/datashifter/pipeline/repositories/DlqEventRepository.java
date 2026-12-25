package com.datashifter.pipeline.repositories;

import com.datashifter.common.models.DlqEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface DlqEventRepository extends JpaRepository<DlqEvent, UUID> {

    List<DlqEvent> findByPipelineIdOrderByCreatedAtDesc(String pipelineId);

    void deleteByPipelineId(String pipelineId);

    void deleteByExpiresAtBefore(Instant expiresAt);
}
