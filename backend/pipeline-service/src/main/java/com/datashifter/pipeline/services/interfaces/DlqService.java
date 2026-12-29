package com.datashifter.pipeline.services.interfaces;

import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.models.DlqEvent;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface DlqService {

    List<DlqEvent> listEvents(String pipelineId);

    Page<DlqEvent> listEvents(String pipelineId, int page, int size, DlqStatus status);

    Map<String, Object> getCounts(String pipelineId);

    Map<String, Object> reprocessEvents(String pipelineId, List<UUID> eventIds);

    void clearEvents(String pipelineId);

    DlqEvent discardEvent(String pipelineId, UUID eventId);
}
