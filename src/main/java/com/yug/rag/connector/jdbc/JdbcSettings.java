package com.yug.rag.connector.jdbc;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record JdbcSettings(
        @NotBlank String url,
        @NotBlank String username,
        @NotBlank String password,
        @NotBlank String query,
        @NotBlank @Pattern(regexp = "[A-Za-z_][A-Za-z0-9_]*") String idColumn,
        @NotBlank @Pattern(regexp = "[A-Za-z_][A-Za-z0-9_]*") String updatedAtColumn) {
}