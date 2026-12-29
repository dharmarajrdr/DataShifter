package com.datashifter.monitor.repositories;

import com.datashifter.common.models.ErrorLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ErrorLogRepository extends JpaRepository<ErrorLog, String> {
    Optional<ErrorLog> findByIdAndPipelineId(String id, String pipelineId);

    @Query("SELECT e FROM ErrorLog e WHERE e.pipelineId = :pipelineId AND (e.id = :errorId OR e.errorId = :errorId)")
    Optional<ErrorLog> findByIdOrErrorIdAndPipelineId(@Param("errorId") String errorId, @Param("pipelineId") String pipelineId);
    Page<ErrorLog> findByPipelineId(String pipelineId, Pageable pageable);
    long countByPipelineId(String pipelineId);
    void deleteByPipelineId(String pipelineId);

    @Query("SELECT e.errorType, COUNT(e) FROM ErrorLog e WHERE e.pipelineId = ?1 GROUP BY e.errorType")
    List<Object[]> countByErrorType(String pipelineId);

    Page<ErrorLog> findByPipelineIdIn(List<String> pipelineIds, Pageable pageable);
    long countByPipelineIdIn(List<String> pipelineIds);
    void deleteByPipelineIdIn(List<String> pipelineIds);

    @Query("SELECT e.errorType, COUNT(e) FROM ErrorLog e WHERE e.pipelineId IN ?1 GROUP BY e.errorType")
    List<Object[]> countByErrorTypeIn(List<String> pipelineIds);
}