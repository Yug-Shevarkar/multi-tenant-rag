package com.yug.rag.datasource;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.SourceRecord;
import com.yug.rag.connector.file.FileSettings;
import com.yug.rag.connector.jdbc.JdbcSettings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/data-sources")
public class DataSourceController {

    public record CreateRequest(@NotBlank @Size(max = 100) String name, @NotNull @Valid JdbcSettings settings) {
    }

    public record FileRequest(@NotBlank @Size(max = 100) String name, @NotNull @Valid FileSettings settings) {
    }

    // never return the config, it holds the password
    public record SourceView(UUID id, String name, String type) {
        static SourceView of(SourceConfig s) {
            return new SourceView(s.getId(), s.getName(), s.getType());
        }
    }

    private final DataSourceService service;

    public DataSourceController(DataSourceService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SourceView create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateRequest request) {
        return SourceView.of(service.register(tenant(jwt), request.name(), request.settings()));
    }

    @PostMapping("/upload")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, String> upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
        return Map.of("fileName", service.upload(tenant(jwt), file));
    }

    @PostMapping("/files")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceView createFile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody FileRequest request) {
        return SourceView.of(service.registerFile(tenant(jwt), request.name(), request.settings()));
    }

    @GetMapping
    public List<SourceView> list(@AuthenticationPrincipal Jwt jwt) {
        return service.list(tenant(jwt)).stream().map(SourceView::of).toList();
    }

    @PostMapping("/{id}/test")
    public Map<String, Object> test(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        Connector connector = service.connector(tenant(jwt), id);
        return Map.of("status", "OK", "columns", connector.schema());
    }

    @GetMapping("/{id}/preview")
    public List<SourceRecord> preview(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return service.connector(tenant(jwt), id).fetch(Instant.EPOCH).stream().limit(5).toList();
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> failed(IllegalStateException e) {
        return Map.of("error", e.getMessage());
    }

    private UUID tenant(Jwt jwt) {
        return UUID.fromString(jwt.getClaimAsString("tenant_id"));
    }
}