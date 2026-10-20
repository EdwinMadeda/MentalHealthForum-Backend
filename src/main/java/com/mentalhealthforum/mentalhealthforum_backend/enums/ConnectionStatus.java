package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

/**
 * Tracks directional connection request state machines between members.

 * State Machine & Privacy Policies:
 * - PENDING: Initial state when initiated_by ID matches current requesting user.
 * - ACCEPTED: Establishes bidirectional relation used by CONNECTED_ONLY visibility filters.
 * - DECLINED: Silent rejection state. Hides state from initiator UI to avoid social feedback friction.
 */
@Getter
public enum ConnectionStatus {
    PENDING(
            "Pending",
            "Connection request sent and awaiting response."
    ),
    ACCEPTED(
            "Connected",
            "Mutual connection established between members."
    ),
    DECLINED(
            "Declined",
            "Connection request was not accepted."
    );

    private final String displayName;
    private final String description;

    ConnectionStatus(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public EnumDetailResponse toDetail(){
        return EnumDetailResponse.builder()
                .name(this.name())
                .displayName(this.displayName)
                .description(this.description)
                .build();
    }

}
