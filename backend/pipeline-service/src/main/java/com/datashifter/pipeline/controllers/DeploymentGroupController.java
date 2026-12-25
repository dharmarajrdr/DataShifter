package com.datashifter.pipeline.controllers;

import com.datashifter.common.dtos.ApiResponse;
import com.datashifter.pipeline.dtos.DeploymentGroupDtos.*;
import com.datashifter.pipeline.services.interfaces.DeploymentGroupService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/deployment-groups")
@RequiredArgsConstructor
public class DeploymentGroupController {

    private final DeploymentGroupService deploymentGroupService;

    @GetMapping
    public ApiResponse<List<DeploymentGroupResponse>> listGroups() {
        return ApiResponse.success(deploymentGroupService.listGroups());
    }

    @GetMapping("/{id}")
    public ApiResponse<DeploymentGroupResponse> getGroupById(@PathVariable UUID id) {
        return ApiResponse.success(deploymentGroupService.getGroupById(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<DeploymentGroupResponse> createGroup(@Valid @RequestBody CreateDeploymentGroupRequest request) {
        return ApiResponse.success(deploymentGroupService.createGroup(request), "Deployment group created");
    }

    @PutMapping("/{id}")
    public ApiResponse<DeploymentGroupResponse> updateGroup(
            @PathVariable UUID id,
            @RequestBody UpdateDeploymentGroupRequest request) {
        return ApiResponse.success(deploymentGroupService.updateGroup(id, request), "Deployment group updated");
    }

    @PutMapping("/{id}/settings")
    public ApiResponse<DeploymentGroupResponse> updateSettings(
            @PathVariable UUID id,
            @RequestBody UpdateDeploymentGroupSettingsRequest request) {
        return ApiResponse.success(deploymentGroupService.updateSettings(id, request), "Deployment group settings updated");
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteGroup(@PathVariable UUID id) {
        deploymentGroupService.deleteGroup(id);
    }
}
