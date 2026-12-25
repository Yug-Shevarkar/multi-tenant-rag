package com.yug.rag.search;

import java.util.UUID;

public record SearchResult(UUID chunkId, UUID documentId, String content, String metadata,
                           double score, double similarity) {
}