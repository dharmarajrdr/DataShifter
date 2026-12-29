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

    @GetMapping("/counts")
    @RequiresPermission(Permissions.PIPELINE_VIEW)
    public ApiResponse<Map<String, Object>> getCounts(@PathVariable String pipelineId) {
        return ApiResponse.success(dlqService.getCounts(pipelineId));
    }

    @PostMapping("/reprocess")
    @RequiresPermission(Permissions.PIPELINE_RUN)
    public ApiResponse<Map<String, Object>> reprocessEvents(
            @PathVariable String pipelineId,
            @RequestBody(required = false) ReprocessRequest request) {
        List<UUID> eventIds = request != null ? request.getEventIds() : null;
        Map<String, Object> result = dlqService.reprocessEvents(pipelineId, eventIds);
        return ApiResponse.success(result, "DLQ replay initiated (" + result.get("mode") + ")");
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
