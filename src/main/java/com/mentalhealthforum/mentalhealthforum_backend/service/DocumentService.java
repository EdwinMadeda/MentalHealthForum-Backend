package com.mentalhealthforum.mentalhealthforum_backend.service;

import com.mentalhealthforum.mentalhealthforum_backend.dto.docs.DocumentMetadata;
import reactor.core.publisher.Mono;

import java.util.List;

public interface DocumentService {
    Mono<String> readDocument(String slug);

    List<DocumentMetadata> listAll();
}
