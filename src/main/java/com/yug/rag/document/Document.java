package com.yug.rag.document;

import java.util.UUID;

public record Document(UUID id, UUID dataSourceId, String externalId, String contentHash) {
}