package com.datashifter.pipeline.services.interfaces;

import com.datashifter.pipeline.dtos.DeploymentGroupDtos.*;

import java.util.List;
import java.util.UUID;

public interface DeploymentGroupService {
    List<DeploymentGroupResponse> listGroups();
    DeploymentGroupResponse getGroupById(UUID id);
    DeploymentGroupResponse createGroup(CreateDeploymentGroupRequest request);
    DeploymentGroupResponse updateGroup(UUID id, UpdateDeploymentGroupRequest request);
    DeploymentGroupResponse updateSettings(UUID id, UpdateDeploymentGroupSettingsRequest request);
    void deleteGroup(UUID id);
}
