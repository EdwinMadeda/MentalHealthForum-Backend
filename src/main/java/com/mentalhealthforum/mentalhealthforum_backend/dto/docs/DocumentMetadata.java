package com.mentalhealthforum.mentalhealthforum_backend.dto.docs;

import com.mentalhealthforum.mentalhealthforum_backend.enums.docs.Document;

/**
 * Metadata for a document. Returned by {@code GET /api/docs} for a
 * "documents available" listing.
 *
 * <p>Document content is <b>not</b> included — it's fetched separately via
 * {@code GET /api/docs/{slug}}. This keeps the listing lightweight.
 *
 * @param slug the URL slug (e.g., "community-guidelines")
 * @param displayName the human-readable title (e.g., "Community Guidelines")
 * @param description a short description (e.g., "How we treat each other...")
 */
public record DocumentMetadata(
        String slug,
        String displayName,
        String description
) {
    public static DocumentMetadata from(Document document){
        return new DocumentMetadata(
                document.getSlug(),
                document.getDisplayName(),
                document.getDescription()
        );
    }
}
