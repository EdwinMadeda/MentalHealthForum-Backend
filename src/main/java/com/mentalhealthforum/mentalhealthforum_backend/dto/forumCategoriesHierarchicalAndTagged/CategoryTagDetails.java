package com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged;

import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class CategoryTagDetails {
    private UUID id;
    private String name;
    private String slug;
    private String description;

    public static CategoryTagDetails defaultCategoryTag() {
        return CategoryTagDetails.builder()
                .id(null)
                .name(null)
                .slug(null)
                .description(null)
                .build();
    }
}
