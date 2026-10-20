package com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged;

import com.mentalhealthforum.mentalhealthforum_backend.dto.EnumDetailResponse;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class CategoryResponse {

    private UUID id;
    private String name;
    private String slug;
    private String description;
    private String colorTheme;
    private CategoryDetails parentCategory;
    private EnumDetailResponse contentWarningType;
    private String contentWarningCustomText;
    private Boolean isActive;
    private Integer sortOrder;
    private Instant createdAt;

    // Computed fields
    private Boolean isParent;
    private Boolean isChild;
    private  Boolean isFocused;

    // Tags (flattened)
    private List<CategoryTagDetails> tags;

    // Thread metadata
    private Long threadCount;  // How many threads in this category

    Boolean canView;
}
