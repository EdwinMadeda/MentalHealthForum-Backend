package com.mentalhealthforum.mentalhealthforum_backend.controller;

import com.mentalhealthforum.mentalhealthforum_backend.dto.PaginatedResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.StandardSuccessResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.ViewerContext;
import com.mentalhealthforum.mentalhealthforum_backend.dto.forumCategoriesHierarchicalAndTagged.CategoryTagResponse;
import com.mentalhealthforum.mentalhealthforum_backend.enums.listings.TagSortField;
import com.mentalhealthforum.mentalhealthforum_backend.service.CategoryTagService;
import com.mentalhealthforum.mentalhealthforum_backend.service.JwtClaimsExtractor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/forum/tags")
public class PublicTagController {

    private final CategoryTagService categoryTagService;
    private final JwtClaimsExtractor jwtClaimsExtractor;

    public PublicTagController(
            CategoryTagService categoryTagService, JwtClaimsExtractor jwtClaimsExtractor) {
        this.categoryTagService = categoryTagService;
        this.jwtClaimsExtractor = jwtClaimsExtractor;
    }

    // ==================== TAG QUERIES ====================

    @GetMapping
    public Mono<ResponseEntity<StandardSuccessResponse<PaginatedResponse<CategoryTagResponse>>>> getAllTags(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0")  int page,
            @RequestParam(defaultValue = "20")  int size,
            @RequestParam(required = false, name = "search") String search,
            @RequestParam(defaultValue = "NAME", name = "sort_by")  TagSortField sortBy,
            @RequestParam(required = false, name = "sort_direction")  String sortDirection
    ) {
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return categoryTagService.getAllTags(page, size, search, sortBy, sortDirection, viewerContext)
                .map(response ->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Tags retrieved successfully", response)));
    }

    @GetMapping("{tagId}")
    public Mono<ResponseEntity<StandardSuccessResponse<CategoryTagResponse>>> getTagById(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID tagId
       ) {
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return categoryTagService.getTagById(tagId, viewerContext)
                .map(tag -> ResponseEntity.ok(
                        new StandardSuccessResponse<>("Tag retrieved successfully", tag)
                ));
    }

    @GetMapping("/by-slug/{slug}")
    public Mono<ResponseEntity<StandardSuccessResponse<CategoryTagResponse>>> getTagBySlug(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String slug
    ) {
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return categoryTagService.getTagBySlug(slug, viewerContext)
                .map(tag -> ResponseEntity.ok(
                        new StandardSuccessResponse<>("Tag retrieved successfully", tag)
                ));
    }


    @GetMapping("/categories/{categoryId}")
    public Mono<ResponseEntity<StandardSuccessResponse<List<CategoryTagResponse>>>> getTagsForCategory(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable UUID categoryId) {
        ViewerContext viewerContext = jwtClaimsExtractor.extractViewerContext(jwt);
        return categoryTagService.getEnrichedTagsForCategory(categoryId, viewerContext)
                .collectList()
                .map(tags ->
                        ResponseEntity.ok(new StandardSuccessResponse<>("Tags retrieved successfully", tags)));
    }



}
