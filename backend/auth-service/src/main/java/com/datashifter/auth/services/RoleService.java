package com.datashifter.auth.services;

import com.datashifter.auth.repositories.*;
import com.datashifter.common.dtos.AuthDtos.*;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.exceptions.ResourceNotFoundException;
import com.datashifter.common.models.*;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class RoleService {

    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    @Tool(description = "List all roles in an organization")
    public List<RoleResponse> getAllByOrg(
            @ToolParam(description = "Organization ID") String orgId) {
        return roleRepository.findByOrgId(orgId).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    @Tool(description = "Get a role by ID")
    public RoleResponse getById(
            @ToolParam(description = "Role ID") String id) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role", id));
        return toResponse(role);
    }

    @Transactional
    @Tool(description = "Create a new role in an organization")
    public RoleResponse create(
            @ToolParam(description = "Organization ID") String orgId,
            @ToolParam(description = "Role creation details") CreateRoleRequest request) {
        if (request.getName() != null && Permissions.AGENT_ROLE_NAME.equalsIgnoreCase(request.getName().trim())) {
            throw new DatashifterException("Role name 'Agent' is reserved for the system AI Agent");
        }
        if (roleRepository.existsByOrgIdAndName(orgId, request.getName())) {
            throw new DatashifterException("Role already exists: " + request.getName());
        }
        Role role = Role.builder()
                .orgId(orgId)
                .name(request.getName())
                .description(request.getDescription())
                .isSystem(false)
                .build();
        roleRepository.save(role);

        if (request.getPermissions() != null) {
            for (String perm : request.getPermissions()) {
                role.getPermissions().add(RolePermission.builder()
                        .roleId(role.getId()).permission(perm).build());
            }
            roleRepository.save(role);
        }

        log.info("Role created: {} in org {}", role.getName(), orgId);
        return toResponse(role);
    }

    @Transactional
    @Tool(description = "Update an existing role's name, description, or permissions")
    public RoleResponse update(
            @ToolParam(description = "Role ID") String id,
            @ToolParam(description = "Updated role details") UpdateRoleRequest request) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role", id));

        if (request.getName() != null && !request.getName().equals(role.getName())) {
            if (role.getIsSystem()) throw new DatashifterException("Cannot rename system role: " + role.getName());
            if (Permissions.AGENT_ROLE_NAME.equalsIgnoreCase(request.getName().trim())) {
                throw new DatashifterException("Role name 'Agent' is reserved for the system AI Agent");
            }
            if (roleRepository.existsByOrgIdAndName(role.getOrgId(), request.getName())) {
                throw new DatashifterException("Role name taken: " + request.getName());
            }
            role.setName(request.getName());
        }
        if (request.getDescription() != null) role.setDescription(request.getDescription());

        if (request.getPermissions() != null) {
            boolean isAgentRole = Permissions.AGENT_ROLE_NAME.equalsIgnoreCase(role.getName());
            role.getPermissions().clear();
            roleRepository.saveAndFlush(role); // flush deletes before re-inserting
            for (String perm : request.getPermissions()) {
                if (isAgentRole && perm != null && perm.startsWith("org:")) {
                    continue;
                }
                role.getPermissions().add(RolePermission.builder()
                        .roleId(role.getId()).permission(perm).build());
            }
        }

        roleRepository.save(role);
        log.info("Role updated: {}", role.getName());
        return toResponse(role);
    }

    @Transactional
    @Tool(description = "Delete a role by ID")
    public void delete(
            @ToolParam(description = "Role ID") String id) {
        Role role = roleRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Role", id));
        if (role.getIsSystem()) throw new DatashifterException("Cannot delete system role: " + role.getName());

        List<AppUser> usersWithRole = userRepository.findByRole_Id(id);
        if (!usersWithRole.isEmpty()) {
            throw new DatashifterException("Cannot delete role with " + usersWithRole.size() + " assigned members. Reassign them first.");
        }

        roleRepository.delete(role);
        log.info("Role deleted: {}", role.getName());
    }

    private RoleResponse toResponse(Role role) {
        int memberCount = userRepository.findByRole_Id(role.getId()).size();
        return RoleResponse.builder()
                .id(role.getId())
                .name(role.getName())
                .description(role.getDescription())
                .system(role.getIsSystem())
                .permissions(role.getPermissions().stream().map(RolePermission::getPermission).toList())
                .memberCount(memberCount)
                .build();
    }
}