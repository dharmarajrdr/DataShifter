package com.datashifter.pipeline.services.interfaces;

import com.datashifter.common.models.DlqEvent;

import java.util.List;
import java.util.UUID;

public interface DlqService {

    List<DlqEvent> listEvents(String pipelineId);

    int reprocessEvents(String pipelineId, List<UUID> eventIds);

    void clearEvents(String pipelineId);

    DlqEvent discardEvent(String pipelineId, UUID eventId);
}
