package com.mentalhealthforum.mentalhealthforum_backend.service.impl;

import com.mentalhealthforum.mentalhealthforum_backend.dto.docs.DocumentMetadata;
import com.mentalhealthforum.mentalhealthforum_backend.enums.ErrorCode;
import com.mentalhealthforum.mentalhealthforum_backend.enums.docs.Document;
import com.mentalhealthforum.mentalhealthforum_backend.exception.error.ApiException;
import com.mentalhealthforum.mentalhealthforum_backend.service.DocumentService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Reads Markdown documents from the classpath.
 *
 * <p>Documents live in {@code src/main/resources/docs/} and are packaged into
 * the application jar. The service reads them via
 * {@link ClassLoader#getResourceAsStream(String)}, which works both in the IDE
 * (from the file system) and in production (from the jar). <b>Do not use
 * {@code File}-based IO</b> — it breaks when the app is packaged as a jar.
 *
 * <p><b>Missing documents.</b> If a document declared in {@link Document}
 * is not present at runtime, the service throws an {@link ApiException} with
 * {@code ErrorCode.RESOURCE_NOT_FOUND}. This is a deployment error — a
 * document was declared but not shipped — and should be caught in testing.
 */
@Service
public class DocumentServiceImpl implements DocumentService {

    private static final Logger log = LoggerFactory.getLogger(DocumentServiceImpl.class);

    private static final String DOC_CLASSPATH_PREFIX = "docs/";

    @Override
    public Mono<String> readDocument(String slug){
        return Mono.fromCallable(() -> {
            Document document = Document.fromSlug(slug)
                    .orElseThrow(() -> {
                        log.warn("Unknown document slug requested: '{}'", slug);
                        return new ApiException(
                                "Document is not available.",
                                ErrorCode.RESOURCE_NOT_FOUND);
                        });

            String resourcePath = DOC_CLASSPATH_PREFIX + document.getFilename();
            try (InputStream is = getClass().getClassLoader().getResourceAsStream(resourcePath)){
                if(is == null){
                    // Declared in the enum but not packaged - deployment error.
                    log.error("Document '{}' is declared in Document but not packaged at '{}'. " +
                            "This is a deployment error — verify the file is in src/main/resources/{}.",
                            document.getSlug(), resourcePath, resourcePath);

                    throw new ApiException(
                            "Document is not available.",
                            ErrorCode.RESOURCE_NOT_FOUND
                    );
                }
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    @Override
    public List<DocumentMetadata> listAll() {
        return Document.listAll();
    }
}
