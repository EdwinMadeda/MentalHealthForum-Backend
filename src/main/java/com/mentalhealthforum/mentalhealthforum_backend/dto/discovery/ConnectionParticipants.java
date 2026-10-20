package com.mentalhealthforum.mentalhealthforum_backend.dto.discovery;

import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.user.UserDetails;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ConnectionParticipants {
    // Initiator (who sent the request)
    private UserDetails initiatedBy;

    // Recipient (who received the request)
    private UserDetails recipient;
}
