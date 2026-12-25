package com.yug.rag.connector;

import java.time.Instant;
import java.util.Map;

public record SourceRecord(String id, Instant updatedAt, Map<String, Object> fields) {
}