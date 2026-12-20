package com.datashifter.status.controller;

import com.datashifter.status.model.ServiceStatusDto;
import com.datashifter.status.service.DockerStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

@Slf4j
@RestController
@RequestMapping("/api/v1/status")
@RequiredArgsConstructor
public class StatusController {

    private final DockerStatusService dockerStatusService;

    @GetMapping("/services")
    public ResponseEntity<List<ServiceStatusDto>> getServices() {
        return ResponseEntity.ok(dockerStatusService.listServices());
    }

    @GetMapping(value = "/services/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamServices() {
        return dockerStatusService.subscribeToServices();
    }

    @PostMapping("/services/{name}/restart")
    public ResponseEntity<Void> restartService(
            @PathVariable String name,
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        if (authHeader == null || !authHeader.startsWith("Bearer ") || authHeader.substring(7).isBlank()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        try {
            dockerStatusService.restartService(name);
            return ResponseEntity.accepted().build();
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping("/services/{name}/logs")
    public ResponseEntity<List<String>> getServiceLogs(
            @PathVariable String name,
            @RequestParam(defaultValue = "200") int tail) {
        try {
            return ResponseEntity.ok(dockerStatusService.getRecentLogs(name, tail));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }

    @GetMapping(value = "/services/{name}/logs/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter streamServiceLogs(@PathVariable String name) {
        SseEmitter emitter = new SseEmitter(0L);
        try {
            dockerStatusService.streamLogs(name, emitter);
        } catch (IllegalArgumentException e) {
            emitter.completeWithError(e);
        }
        return emitter;
    }
}
