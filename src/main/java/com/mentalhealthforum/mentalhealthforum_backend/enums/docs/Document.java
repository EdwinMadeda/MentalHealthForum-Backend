package com.mentalhealthforum.mentalhealthforum_backend.enums.docs;

import com.mentalhealthforum.mentalhealthforum_backend.controller.DocumentController;

import com.mentalhealthforum.mentalhealthforum_backend.dto.docs.DocumentMetadata;
import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Enum of the documents served by the {@link DocumentController}.
 *
 * <p><b>Closed set by design.</b> The set of served documents is a code artifact
 * (this enum), not a runtime lookup. This gives us:
 * <ul>
 *   <li><b>Security:</b> no directory traversal — the filename is hardcoded,
 *       never derived from user input.</li>
 *   <li><b>Explicit errors:</b> unknown slugs return 404 with a clear message;
 *       there is no "file not found" ambiguity.</li>
 *   <li><b>Strong typing:</b> the compiler knows what documents exist. Adding
 *       a document is adding an enum constant, which is a deliberate act.</li>
 *   <li><b>Metadata:</b> each document carries its slug, filename, display
 *       name, and description. No separate configuration or map.</li>
 * </ul>
 *
 * <p><b>Adding a new document:</b>
 * <ol>
 *   <li>Draft the Markdown file in {@code src/main/resources/docs/}.</li>
 *   <li>Add an enum constant with the slug, filename, display name, and
 *       description.</li>
 *   <li>Restart the app. The document is served at {@code /api/docs/{slug}}.</li>
 * </ol>
 *
 * <p><b>Rendering format:</b> the controller currently serves raw Markdown
 * ({@code text/markdown; charset=utf-8}). If the frontend wants pre-rendered
 * HTML later, add a {@code ?format=html} query parameter (or a second endpoint)
 * that uses {@code commonmark-java} to convert on read. The Markdown files stay
 * the source of truth either way.
 */
@Getter
public enum Document {

    COMMUNITY_GUIDELINES(
            "community-guidelines",
            "community-guidelines.md",
            "Community Guidelines",
            "How to treat each other — behavioral expectations for all members."
    ),

    CODE_OF_CONDUCT(
            "code-of-conduct",
            "code-of-conduct.md",
            "Code of Conduct",
            "How violations are classified and enforced — moderator and admin references."
    );

    private final String slug;
    private final String filename;
    private final String displayName;
    private final String description;

    Document(String slug, String filename, String displayName, String description) {
        this.slug = slug;
        this.filename = filename;
        this.displayName = displayName;
        this.description = description;
    }

    /**
     * Resolves a URL string to a {@link Document}.
     * Returns {@link Optional#empty()} if the slug is not a known document.
     */
    public static Optional<Document> fromSlug(String slug){
        if(slug == null) return Optional.empty();
        return Arrays.stream(values())
                .filter(document -> document.slug.equals(slug))
                .findFirst();
    }

    public static List<DocumentMetadata> listAll(){
        return Arrays.stream(values())
                .map(DocumentMetadata::from)
                .toList();
    }
}
