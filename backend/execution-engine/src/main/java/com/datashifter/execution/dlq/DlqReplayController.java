package com.datashifter.execution.dlq;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Internal endpoint for synchronous DLQ event replay against target databases.
 */
@RestController
@RequestMapping("/api/v1/internal/dlq")
@RequiredArgsConstructor
public class DlqReplayController {

    private final DlqReplayService dlqReplayService;

    @PostMapping("/replay")
    public ResponseEntity<DlqReplayService.ReplayResponse> replay(@RequestBody DlqReplayService.ReplayRequest request) {
        return ResponseEntity.ok(dlqReplayService.replay(request));
    }
}
