package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

import java.util.Arrays;
import java.util.Collection;
import java.util.Objects;

@Getter
public enum RealmRole {
    FORUM_MEMBER(
            "forum_member",
            "Standard community member with access to core discussion boards and public forums.",
            "Forum Member"
    ),
    TRUSTED_MEMBER(
            "trusted_member",
            "Long-standing or verified member granted expanded interaction and posting privileges.",
            "Trusted Member"
    ),
    PEER_SUPPORTER(
            "peer_supporter",
            "Trained community member authorized to provide peer support and guidance to others.",
            "Peer Supporter"
    ),
    MODERATOR(
            "moderator",
            "Responsible for reviewing flags, managing user reports, and enforcing community guidelines.",
            "Moderator"
    ),
    ADMIN(
            "admin",
            "System administrator with full user management, role assignment, and platform configuration privileges.",
            "Admin"
    ),
    SUPER_ADMIN(
            "super_admin",
            "Highest-level system owner with unrestricted access to all platform settings, features, and administrative controls.",
            "Super Admin"
    );

    private final String roleName;
    private final String roleDescription;
    private final String displayName;

    RealmRole(String roleName, String roleDescription, String displayName) {
        this.roleName = roleName;
        this.roleDescription = roleDescription;
        this.displayName = displayName;
    }

    // Reusable self-mapping method for uniform DTO responses
    public EnumDetailResponse toDetail() {
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.roleDescription)
                .build();
    }

    public static RealmRole fromRoleName(String roleName){
        for(RealmRole role: values()){
            if(role.roleName.equals(roleName)){
                return role;
            }
        }
        return null;
    }

    // Converts a collection of realmRole names to an array of realmRole enums
    public static RealmRole[] fromRoleNames(Collection<String> roleNames){
        if(roleNames == null || roleNames.isEmpty()){
            return new RealmRole[0];
        }

        return roleNames.stream()
                .map(RealmRole::fromRoleName)
                .filter(Objects::nonNull)
                .toArray(RealmRole[]::new);
    }

    public static String[] toRoleNames(RealmRole[] roles){
        if(roles == null || roles.length == 0){
            return null;
        }

         return Arrays.stream(roles)
                 .map(RealmRole::getRoleName)
                 .toArray(String[]::new);

    }

    public static boolean isValidRole(String roleName){
        return fromRoleName(roleName) != null;
    }
}
