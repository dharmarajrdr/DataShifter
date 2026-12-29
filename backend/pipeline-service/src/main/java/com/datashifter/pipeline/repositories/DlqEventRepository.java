package com.datashifter.pipeline.repositories;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface DlqEventRepository extends JpaRepository<DlqEvent, UUID> {

    List<DlqEvent> findByPipelineIdOrderByCreatedAtDesc(String pipelineId);

    Page<DlqEvent> findByPipelineIdAndStatusNotInOrderByCreatedAtDesc(
            String pipelineId, Collection<DlqStatus> excludedStatuses, Pageable pageable);

    Page<DlqEvent> findByPipelineIdAndStatusOrderByCreatedAtDesc(
            String pipelineId, DlqStatus status, Pageable pageable);

    @Query("SELECT e.status, COUNT(e) FROM DlqEvent e WHERE e.pipelineId = :pipelineId AND e.status NOT IN :excluded GROUP BY e.status")
    List<Object[]> countGroupedByStatus(@Param("pipelineId") String pipelineId, @Param("excluded") Collection<DlqStatus> excluded);

    void deleteByPipelineId(String pipelineId);

    void deleteByExpiresAtBefore(Instant expiresAt);
}
