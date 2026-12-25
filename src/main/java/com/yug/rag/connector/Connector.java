package com.yug.rag.connector;

import java.time.Instant;
import java.util.List;

public interface Connector {

    void testConnection();

    List<String> schema();

    List<SourceRecord> fetch(Instant since);

    default String origin() {
        return "database";
    }
}