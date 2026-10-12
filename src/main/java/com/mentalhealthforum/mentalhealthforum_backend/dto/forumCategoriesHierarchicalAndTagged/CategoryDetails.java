package com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ContentWarningType;
import lombok.Builder;
import lombok.Data;

import java.util.UUID;

@Data
@Builder
public class CategoryDetails {
    private UUID id;
    private String slug;
    private String name;
    private String description;
    private String colorTheme;
    private ContentWarningType contentWarningType;

    // Derived flags
    private Boolean isParent;
    private Boolean isChild;

    // Privacy marker
    private Boolean canView;

    // Optional: populated only in individual-item contexts
    private CategoryDetails parentCategory;

    public static CategoryDetails defaultCategory() {
        return CategoryDetails.builder()
                .id(null)
                .slug(null)
                .name(null)
                .description(null)
                .colorTheme(null)
                .contentWarningType(null)
                .isParent(null)
                .isChild(null)
                .canView(null)
                .parentCategory(null)
                .build();
    }
}
