package com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser;

import java.util.List;

/**
 * Wrapper grouping the two dimensions of "what can I do with this user?":
 *
 * <ul>
 *   <li>{@link AssignableGroup} — groups the admin can assign the user to</li>
 *   <li>{@link AvailableAction} — non-group operations (enable, disable, revoke)</li>
 * </ul>
 *
 * <p>The wrapper exists so response DTOs carry a single {@code available}
 * field rather than two parallel sibling fields. Keeps the "availability"
 * concept semantically grouped.
 */
public record GroupsAndActions(
        List<AssignableGroup> groups,
        List<AvailableAction> actions
) {
    public static GroupsAndActions empty() {
        return new GroupsAndActions(List.of(), List.of());
    }
}
