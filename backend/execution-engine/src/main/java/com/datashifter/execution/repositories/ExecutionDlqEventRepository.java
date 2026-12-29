package com.datashifter.execution.repositories;

import com.datashifter.common.models.DlqEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface ExecutionDlqEventRepository extends JpaRepository<DlqEvent, UUID> {
}
