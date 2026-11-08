package com.mentalhealthforum.mentalhealthforum_backend.controller;

import com.mentalhealthforum.mentalhealthforum_backend.dto.StandardSuccessResponse;
import com.mentalhealthforum.mentalhealthforum_backend.dto.docs.DocumentMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.enums.docs.Document;
import com.mentalhealthforum.mentalhealthforum_backend.service.DocumentService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Serves the Markdown documents declared in {@link Document}.
 *
 * <p><b>Public endpoint.</b> The community guidelines and code of conduct are
 * not secrets — they're the social contract. Members should be able to read
 * them before signing up. No authentication required.
 *
 * <p><b>Serving format:</b> raw Markdown content, wrapped in the standard
 * success envelope. The response is {@code application/json} with the Markdown
 * as a string in the {@code data} field. The frontend extracts {@code data}
 * and renders it.
 *
 * <p><b>If the frontend wants pre-rendered HTML later</b>, add a
 * {@code ?format=html} query parameter that uses {@code commonmark-java}
 * to convert on read. The Markdown files stay the source of truth either way;
 * the conversion is a presentation concern.
 *
 * <p><b>Endpoint:</b> {@code GET /api/docs/{slug}}.
 * <ul>
 *   <li>200 — document found, body is JSON with Markdown in {@code data}.</li>
 *   <li>404 — unknown slug (not in {@link Document}).</li>
 *   <li>500 — declared document is not packaged (deployment error; details in logs).</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/docs")
public class DocumentController {

    private final DocumentService documentService;

    public DocumentController(DocumentService documentService) {
        this.documentService = documentService;
    }

    @GetMapping(value = "/{slug}")
    public Mono<ResponseEntity<StandardSuccessResponse<String>>> getDocument(@PathVariable String slug){
        return documentService.readDocument(slug)
                .map(content -> ResponseEntity.ok(
                            new StandardSuccessResponse<>(
                                    "Document retrieved successfully",
                                    content
                            )
                        )
                );
    }

    @GetMapping
    public Mono<ResponseEntity<StandardSuccessResponse<List<DocumentMetadata>>>> listDocuments(){
        return Mono.just(ResponseEntity.ok(
                new StandardSuccessResponse<>("Documents retrieved successfully", documentService.listAll()))
        );
    }


}
