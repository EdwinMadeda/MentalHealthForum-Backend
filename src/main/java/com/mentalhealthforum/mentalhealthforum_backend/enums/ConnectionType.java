package com.mentalhealthforum.mentalhealthforum_backend.enums;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Getter;

@Getter
public enum ConnectionType {

    INCOMING(
            "Received Requests",
              "Connection requests sent to you by other members."
    ),
    OUTGOING(
            "Sent Requests",
             "Connection requests initiated by you to other members."
    ),
    ALL(
            "All Connections",
             "Includes all connection requests regardless of origin."
    );

    private final String displayName;
    private final String description;

    ConnectionType(String displayName, String description) {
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
