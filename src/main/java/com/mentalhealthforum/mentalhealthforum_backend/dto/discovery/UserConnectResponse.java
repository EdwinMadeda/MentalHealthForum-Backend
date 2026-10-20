package com.mentalhealthforum.mentalhealthforum_backend.dto.discovery;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ConnectionStatus;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ConnectionType;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
public class UserConnectResponse {

    // Connection metadata
    private UUID id;
    private EnumDetailResponse connectionStatus;
    private Boolean notificationEnabled;
    private Instant createdAt;

    // --- THE MAIN HIGHLIGHT ---
    private UserDetails otherUser;

    // --- UNDERLYING PARTICIPANTS (Metadata) ---
    private ConnectionParticipants participants;

    // Viewer perspective
    private EnumDetailResponse connectionType;

}
