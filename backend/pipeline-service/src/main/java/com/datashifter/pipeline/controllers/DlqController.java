package com.datashifter.pipeline.controllers;

import com.datashifter.common.dtos.ApiResponse;
import com.datashifter.common.enums.DlqStatus;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.models.DlqEvent;
import com.datashifter.common.security.RequiresPermission;
import com.datashifter.pipeline.services.interfaces.DlqService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/pipelines/{pipelineId}/dlq")
@RequiredArgsConstructor
public class DlqController {

    private final DlqService dlqService;

    @GetMapping
    @RequiresPermission(Permissions.PIPELINE_VIEW)
    public ApiResponse<Page<DlqEvent>> listEvents(
            @PathVariable String pipelineId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) DlqStatus status) {
        return ApiResponse.success(dlqService.listEvents(pipelineId, page, size, status));
    }

    @PostMapping("/reprocess")
    @RequiresPermission(Permissions.PIPELINE_RUN)
    public ApiResponse<Map<String, Integer>> reprocessEvents(
            @PathVariable String pipelineId,
            @RequestBody(required = false) ReprocessRequest request) {
        List<UUID> eventIds = request != null ? request.getEventIds() : null;
        int count = dlqService.reprocessEvents(pipelineId, eventIds);
        return ApiResponse.success(Map.of("reprocessedCount", count), "Reprocessed " + count + " DLQ events");
    }

    @PostMapping("/clear")
    @RequiresPermission(Permissions.PIPELINE_EDIT)
    public ApiResponse<Void> clearEvents(@PathVariable String pipelineId) {
        dlqService.clearEvents(pipelineId);
        return ApiResponse.success(null, "DLQ cleared");
    }

    @PostMapping("/{eventId}/discard")
    @RequiresPermission(Permissions.PIPELINE_EDIT)
    public ApiResponse<DlqEvent> discardEvent(
            @PathVariable String pipelineId,
            @PathVariable UUID eventId) {
        return ApiResponse.success(dlqService.discardEvent(pipelineId, eventId), "DLQ event discarded");
    }

    @Data
    public static class ReprocessRequest {
        private List<UUID> eventIds;
    }
}
