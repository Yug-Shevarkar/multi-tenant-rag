package com.yug.rag.connector.file;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

import java.util.List;

public record FileSettings(
        @NotBlank @Pattern(regexp = "[A-Za-z0-9_-]+\\.(csv|txt)") String fileName,
        @NotNull Format format,
        @NotBlank String idColumn,
        List<Column> columns) {

    public enum Format { CSV, FIXED }

    // start is 1-based; only used for FIXED files
    public record Column(String name, int start, int length) {
    }
}