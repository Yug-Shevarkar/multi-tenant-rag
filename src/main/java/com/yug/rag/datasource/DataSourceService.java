package com.yug.rag.datasource;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.file.FileConnector;
import com.yug.rag.connector.file.FileSettings;
import com.yug.rag.connector.jdbc.JdbcConnector;
import com.yug.rag.connector.jdbc.JdbcSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DataSourceService {

    // no URL parameters allowed: some driver options are dangerous
    private static final Pattern URL = Pattern.compile("jdbc:postgresql://([A-Za-z0-9.-]+:\\d+)/[A-Za-z0-9_]+");
    // no slashes, so a file name cannot leave the tenant's folder
    private static final Pattern FILE_NAME = Pattern.compile("[A-Za-z0-9_-]+\\.(csv|txt)");

    private final SourceConfigRepository sources;
    private final JsonMapper json;
    private final TextEncryptor encryptor;
    private final Set<String> allowedTargets;
    private final Path fileRoot;

    public DataSourceService(SourceConfigRepository sources, JsonMapper json,
                             @Value("${app.crypto.key}") String key,
                             @Value("${app.crypto.salt}") String salt,
                             @Value("${app.connectors.allowed-targets}") Set<String> allowedTargets,
                             @Value("${app.connectors.file-root:data/uploads}") String fileRoot) {
        this.sources = sources;
        this.json = json;
        this.encryptor = Encryptors.delux(key, salt);
        this.allowedTargets = allowedTargets;
        this.fileRoot = Path.of(fileRoot);
    }

    public SourceConfig register(UUID tenantId, String name, JdbcSettings settings) {
        Matcher url = URL.matcher(settings.url());
        if (!url.matches() || !allowedTargets.contains(url.group(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Database address is not allowed");
        }
        return save(tenantId, name, "JDBC", settings);
    }

    public SourceConfig registerFile(UUID tenantId, String name, FileSettings settings) {
        Connector connector = new FileConnector(settings, folder(tenantId));
        if (!connector.schema().contains(settings.idColumn())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "ID column not found in the file");
        }
        return save(tenantId, name, "FILE", settings);
    }

    public String upload(UUID tenantId, MultipartFile file) {
        String name = file.getOriginalFilename();
        if (name == null || !FILE_NAME.matcher(name).matches()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use a simple .csv or .txt file name");
        }
        try (InputStream in = file.getInputStream()) {
            Path folder = Files.createDirectories(folder(tenantId));
            Files.copy(in, folder.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            return name;
        } catch (IOException e) {
            throw new IllegalStateException("Could not save the file", e);
        }
    }

    public List<SourceConfig> list(UUID tenantId) {
        return sources.findByTenantId(tenantId);
    }

    public SourceConfig find(UUID tenantId, UUID sourceId) {
        return sources.findByIdAndTenantId(sourceId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public Connector connector(UUID tenantId, UUID sourceId) {
        SourceConfig source = find(tenantId, sourceId);
        String settings = encryptor.decrypt(source.getConfig());
        if ("FILE".equals(source.getType())) {
            return new FileConnector(json.readValue(settings, FileSettings.class), folder(tenantId));
        }
        return new JdbcConnector(json.readValue(settings, JdbcSettings.class));
    }

    private SourceConfig save(UUID tenantId, String name, String type, Object settings) {
        String encrypted = encryptor.encrypt(json.writeValueAsString(settings));
        return sources.save(new SourceConfig(tenantId, name, type, encrypted));
    }

    private Path folder(UUID tenantId) {
        return fileRoot.resolve(tenantId.toString());
    }
}