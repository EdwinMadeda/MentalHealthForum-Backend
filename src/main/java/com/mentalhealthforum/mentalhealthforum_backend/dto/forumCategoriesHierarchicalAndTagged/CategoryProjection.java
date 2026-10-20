package com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged;

import com.mentalhealthforum.mentalhealthforum_backend.enums.ContentWarningType;

import java.util.UUID;

public record CategoryProjection(
        UUID id,
        String name,
        String slug,
        String description,
        String color_theme,
        String content_warning_type,

        // Parent fields (nullable)
        UUID parent_id,
        String parent_name,
        String parent_slug,
        String parent_color_theme,

        Boolean is_category_visible
) {


    /**
     * For listing contexts — flat, no nested parent.
     * Includes isParent/isChild flags for UI branching.
     */
    public CategoryDetails toCategoryDetails(){

        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedCategoryDetails();
        }

        return CategoryDetails.builder()
                .id(id)
                .slug(slug)
                .name(name)
                .description(description)
                .colorTheme(color_theme)
                .contentWarningType(ContentWarningType.fromString(content_warning_type))
                .canView(true)
                .isParent(parent_id == null)
                .isChild(parent_id != null)
                .build();
    }

    /**
     * For individual-item contexts — nests parent for breadcrumbs.
     * Avoids a second fetch when the parent is needed.
     */
    public CategoryDetails toCategoryDetailsWithParent(){

        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedCategoryDetails();
        }

        CategoryDetails.CategoryDetailsBuilder builder = CategoryDetails.builder()
                .id(id)
                .slug(slug)
                .name(name)
                .description(description)
                .colorTheme(color_theme)
                .contentWarningType(ContentWarningType.fromString(content_warning_type))
                .canView(true)
                .isParent(parent_id == null)
                .isChild(parent_id != null);

        if(parent_id != null){
            builder.parentCategory(CategoryDetails.builder()
                            .id(parent_id)
                            .name(parent_name)
                            .slug(parent_slug)
                            .colorTheme(parent_color_theme)
                            .canView(true)
                    .build());
        }

        return builder.build();
    }

    public CategoryDetails toMinimalCategoryDetails() {
        if(!Boolean.TRUE.equals(is_category_visible)){
            return toRestrictedCategoryDetails();
        }

        return CategoryDetails.builder()
                .id(id)
                .slug(slug)
                .name(name)
                .colorTheme(color_theme)
                .canView(true)
                .isParent(parent_id == null)
                .isChild(parent_id != null)
                .build();
    }

    public static final CategoryProjection EMPTY = new CategoryProjection(
            null, null, null, null, null, null,
            null, null, null, null, null
    );

    public CategoryDetails toRestrictedCategoryDetails() {
        return CategoryDetails.builder()
                .id(id)
                .name("[Content Unavailable]")
                .canView(false)
                .build();
    }

}
