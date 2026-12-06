package com.datashifter.auth.services;

import com.datashifter.auth.repositories.*;
import com.datashifter.common.dtos.AuthDtos.*;
import com.datashifter.common.enums.Permissions;
import com.datashifter.common.exceptions.DatashifterException;
import com.datashifter.common.models.*;
import com.datashifter.common.utils.JwtUtil;
import com.datashifter.common.utils.PermissionResolver;
import com.datashifter.common.utils.PermissionResolver.PermissionOverride;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.*;

@Component
@RequiredArgsConstructor
@Slf4j
class AuthProfileHelper {

    private final UserRepository userRepository;
    private final OrgRepository orgRepository;
    private final RoleRepository roleRepository;
    private final InvitationRepository invitationRepository;
    private final JwtUtil jwtUtil;
    private final StringRedisTemplate redisTemplate;

    Set<String> getEffectivePermissions(AppUser user) {
        if (user.getRole() == null) return Set.of();

        List<String> rolePerms = user.getRole().getPermissions().stream()
                .map(RolePermission::getPermission)
                .toList();

        List<PermissionOverride> overrides = user.getPermissionOverrides().stream()
                .map(up -> new PermissionOverride(up.getPermission(), up.getType()))
                .toList();

        return PermissionResolver.resolve(rolePerms, overrides);
    }

    AppUser handleNewOrgSignup(Account account, SignupRequest request) {
        String slug = request.getOrgName().toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");

        String baseSlug = slug;
        int counter = 1;
        while (orgRepository.existsBySlug(slug)) {
            slug = baseSlug + "-" + counter++;
        }

        Organization org = Organization.builder()
                .name(request.getOrgName())
                .slug(slug)
                .createdBy(account)
                .build();
        orgRepository.save(org);

        Role adminRole = seedDefaultRoles(org.getId());

        AppUser user = AppUser.builder()
                .account(account)
                .organization(org)
                .role(adminRole)
                .fullName(request.getFullName())
                .displayInitials(computeInitials(request.getFullName()))
                .avatarColor(randomAvatarColor())
                .isActive(true)
                .build();
        userRepository.save(user);

        log.info("New org created: {} (slug: {})", request.getOrgName(), slug);
        return user;
    }

    AppUser handleInviteSignup(Account account, SignupRequest request) {
        Invitation invite = invitationRepository.findByToken(request.getInviteToken())
                .orElseThrow(() -> new DatashifterException("Invalid invite token"));

        if (!"PENDING".equals(invite.getStatus())) {
            throw new DatashifterException("Invite has already been " + invite.getStatus().toLowerCase());
        }
        if (invite.getExpiresAt() != null && invite.getExpiresAt().isBefore(Instant.now())) {
            invite.setStatus("EXPIRED");
            invitationRepository.save(invite);
            throw new DatashifterException("Invite has expired");
        }

        Organization org = invite.getOrganization();
        Role role = invite.getRoleId() != null
                ? roleRepository.findById(invite.getRoleId()).orElse(null)
                : roleRepository.findByOrgIdAndName(org.getId(), "Viewer").orElse(null);
        if (role != null && Permissions.AGENT_ROLE_NAME.equalsIgnoreCase(role.getName())) {
            role = roleRepository.findByOrgIdAndName(org.getId(), "Viewer").orElse(null);
        }
        final Role assignedRole = role;

        AppUser user = userRepository.findByAccount_IdAndOrganization_Id(account.getId(), org.getId())
                .map(existing -> {
                    existing.setIsActive(true);
                    existing.setRole(assignedRole);
                    existing.setFullName(request.getFullName());
                    existing.setDisplayInitials(computeInitials(request.getFullName()));
                    return existing;
                })
                .orElseGet(() -> AppUser.builder()
                        .account(account)
                        .organization(org)
                        .role(assignedRole)
                        .fullName(request.getFullName())
                        .displayInitials(computeInitials(request.getFullName()))
                        .avatarColor(randomAvatarColor())
                        .isActive(true)
                        .build());
        userRepository.save(user);
        try {
            redisTemplate.delete("auth:revoked:user:" + user.getId());
        } catch (Exception e) {
            log.warn("Failed to delete revocation key in Redis for user {}: {}", user.getId(), e.getMessage());
        }

        invite.setStatus("ACCEPTED");
        invitationRepository.save(invite);

        log.info("User joined org {} via invite", org.getName());
        return user;
    }

    Role seedDefaultRoles(String orgId) {
        Role admin = Role.builder().orgId(orgId).name("Admin").description("Full access").isSystem(true).build();
        roleRepository.save(admin);
        for (String perm : Permissions.ALL) {
            admin.getPermissions().add(RolePermission.builder().roleId(admin.getId()).permission(perm).build());
        }
        roleRepository.save(admin);

        Role editor = Role.builder().orgId(orgId).name("Editor").description("Create and manage pipelines").isSystem(true).build();
        roleRepository.save(editor);
        for (String perm : Permissions.EDITOR) {
            editor.getPermissions().add(RolePermission.builder().roleId(editor.getId()).permission(perm).build());
        }
        roleRepository.save(editor);

        Role viewer = Role.builder().orgId(orgId).name("Viewer").description("Read-only access").isSystem(true).build();
        roleRepository.save(viewer);
        for (String perm : Permissions.VIEWER) {
            viewer.getPermissions().add(RolePermission.builder().roleId(viewer.getId()).permission(perm).build());
        }
        roleRepository.save(viewer);

        Role agent = Role.builder()
                .orgId(orgId)
                .name(Permissions.AGENT_ROLE_NAME)
                .description("Controls what actions Beetel AI Agent can perform across the organization")
                .isSystem(true)
                .build();
        roleRepository.save(agent);
        for (String perm : Permissions.AGENT) {
            agent.getPermissions().add(RolePermission.builder().roleId(agent.getId()).permission(perm).build());
        }
        roleRepository.save(agent);

        return admin;
    }

    TokenResponse generateTokenResponse(Account account, AppUser user) {
        Set<String> perms = getEffectivePermissions(user);
        String roleName = user.getRole() != null ? user.getRole().getName() : null;
        String orgId = user.getOrganization().getId();

        String accessToken = jwtUtil.generateAccessToken(
                user.getId(), account.getId(), account.getEmail(), orgId, roleName, perms);
        String refreshToken = jwtUtil.generateRefreshToken(account.getId());

        List<OrgMembership> orgs = userRepository.findByAccount_Id(account.getId()).stream()
                .filter(AppUser::getIsActive)
                .map(u -> OrgMembership.builder()
                        .orgId(u.getOrganization().getId())
                        .orgName(u.getOrganization().getName())
                        .userId(u.getId())
                        .roleName(u.getRole() != null ? u.getRole().getName() : null)
                        .build())
                .toList();

        return TokenResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .expiresIn(jwtUtil.getAccessTokenExpiryMs() / 1000)
                .tokenType("Bearer")
                .user(toUserResponse(user))
                .organizations(orgs)
                .build();
    }

    UserResponse toUserResponse(AppUser user) {
        Account account = user.getAccount();
        Organization org = user.getOrganization();
        String roleName = user.getRole() != null ? user.getRole().getName() : null;

        return UserResponse.builder()
                .id(user.getId())
                .accountId(account.getId())
                .email(account.getEmail())
                .fullName(user.getFullName())
                .displayInitials(user.getDisplayInitials())
                .avatarColor(user.getAvatarColor())
                .orgId(org.getId())
                .orgName(org.getName())
                .roleId(user.getRole() != null ? user.getRole().getId() : null)
                .roleName(roleName)
                .effectivePermissions(getEffectivePermissions(user))
                .active(user.getIsActive())
                .emailVerified(account.getEmailVerified())
                .orgOwner(org.getCreatedBy() != null && org.getCreatedBy().getId().equals(account.getId()))
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .timezone(user.getTimezone())
                .build();
    }

    String computeInitials(String fullName) {
        if (fullName == null || fullName.isBlank()) return "?";
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        return (parts[0].charAt(0) + "" + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    private String randomAvatarColor() {
        String[] colors = {"#534AB7", "#1D9E75", "#D85A30", "#D4537E", "#378ADD", "#639922", "#BA7517"};
        return colors[new Random().nextInt(colors.length)];
    }
}
