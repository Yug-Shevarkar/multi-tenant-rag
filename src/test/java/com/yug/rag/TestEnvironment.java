package com.yug.rag;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.util.List;
import java.util.Map;

public class TestEnvironment implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final DockerImageName IMAGE =
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres");

    private static PostgreSQLContainer app;

    // one pair of containers for the whole test run
    private static synchronized void start() {
        if (app != null) {
            return;
        }
        PostgreSQLContainer legacy = new PostgreSQLContainer(IMAGE);
        legacy.withDatabaseName("legacy").withUsername("legacy_admin").withPassword("admin");
        legacy.withCopyFileToContainer(MountableFile.forHostPath("sample-data/tickets.sql"),
                "/docker-entrypoint-initdb.d/tickets.sql");
        legacy.setPortBindings(List.of("15434:5432"));
        legacy.start();

        PostgreSQLContainer database = new PostgreSQLContainer(IMAGE);
        database.withDatabaseName("ragdb").withUsername("rag").withPassword("test-owner");
        database.start();
        app = database;
    }

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        start();
        Map<String, Object> values = Map.ofEntries(
                Map.entry("spring.datasource.url", app.getJdbcUrl()),
                Map.entry("spring.datasource.username", "rag_app"),
                Map.entry("spring.datasource.password", "test-app"),
                Map.entry("spring.datasource.hikari.maximum-pool-size", "5"),
                Map.entry("spring.flyway.user", "rag"),
                Map.entry("spring.flyway.password", "test-owner"),
                Map.entry("spring.flyway.placeholders.app_password", "test-app"),
                Map.entry("spring.ai.model.chat", "none"),
                Map.entry("spring.ai.model.embedding.text", "none"),
                Map.entry("spring.ai.google.genai.api-key", "test-key"),
                Map.entry("spring.ai.google.genai.embedding.api-key", "test-key"),
                Map.entry("app.jwt.secret", "test-secret-test-secret-test-secret-1234"),
                Map.entry("app.crypto.key", "test-data-key"),
                Map.entry("app.crypto.salt", "0123456789abcdef0123456789abcdef"),
                Map.entry("app.connectors.allowed-targets", "localhost:15434"));
        context.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", values));
    }
}