package com.mentalhealthforum.mentalhealthforum_backend.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.mentalhealthforum.mentalhealthforum_backend.dto.userProfileAndIdentity.adminUser.UserAuditSnapshot;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ModerationAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditAction;
import com.mentalhealthforum.mentalhealthforum_backend.enums.UserAuditReasonKey;
import com.mentalhealthforum.mentalhealthforum_backend.utils.JsonUtils;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
@Table("moderation_log")
public class ModerationLogEntity {

    @Id
    @Column("id")
    private UUID id; // DB-generated UUID Primary Key

    @Column
    ModerationAction action;

    @Column("performed_by")
    private UUID performedBy;  // Keycloak ID of the moderator who performed the action

    @Column("performed_at")
    private Instant performedAt;

    @Column("target_user_id")
    private UUID targetUserId;

    @Column("target_post_id")
    private UUID targetPostId;

    @Column("target_thread_id")
    private UUID targetThreadId;

    @Column("target_category_id")
    private UUID targetCategoryId;

    @Column("report_id")
    private UUID reportId;

    @Column("user_audit_log_id")
    private UUID userAuditLogId;

    @Column("metadata")
    private JsonNode metadata;


//    public ModerationLogEntity(
//            ModerationAction action,
//            UUID performedBy,
//            UUID targetUserId,
//            UUID targetPostId,
//            UUID targetThreadId,
//            UUID targetCategoryId,
//            UUID reportId,
//            UUID userAuditLogId,
//            Object payload
//    ){
//        this.action = action;
//        this.performedBy = performedBy;
//        this.targetUserId = targetUserId;
//        this.targetPostId = targetPostId;
//        this.targetThreadId = targetThreadId;
//        this.targetCategoryId = targetCategoryId;
//        this.reportId = reportId;
//        this.userAuditLogId = userAuditLogId;
//        this.performedAt = Instant.now();
//
//        setMetadataFromObject(payload);
//    }

    // --- Getter/setter using JsonUtils ---

    public <T> T metadataAs(Class<T> type) {
        if(metadata == null || metadata.isNull()){
            return null;
        }
        return JsonUtils.jsonNodeToObject(metadata, type);
    }

    public void setMetadataFromObject(Object payload){
        this.metadata = payload == null? null: JsonUtils.objectToJsonNode(payload);
    }

}
