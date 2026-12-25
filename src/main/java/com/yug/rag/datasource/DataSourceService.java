package com.yug.rag.datasource;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.jdbc.JdbcConnector;
import com.yug.rag.connector.jdbc.JdbcSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class DataSourceService {

    // no URL parameters allowed: some driver options are dangerous
    private static final Pattern URL = Pattern.compile("jdbc:postgresql://([A-Za-z0-9.-]+:\\d+)/[A-Za-z0-9_]+");

    private final SourceConfigRepository sources;
    private final JsonMapper json;
    private final TextEncryptor encryptor;
    private final Set<String> allowedTargets;

    public DataSourceService(SourceConfigRepository sources, JsonMapper json,
                             @Value("${app.crypto.key}") String key,
                             @Value("${app.crypto.salt}") String salt,
                             @Value("${app.connectors.allowed-targets}") Set<String> allowedTargets) {
        this.sources = sources;
        this.json = json;
        this.encryptor = Encryptors.delux(key, salt);
        this.allowedTargets = allowedTargets;
    }

    public SourceConfig register(UUID tenantId, String name, JdbcSettings settings) {
        Matcher url = URL.matcher(settings.url());
        if (!url.matches() || !allowedTargets.contains(url.group(1))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Database address is not allowed");
        }
        String encrypted = encryptor.encrypt(json.writeValueAsString(settings));
        return sources.save(new SourceConfig(tenantId, name, "JDBC", encrypted));
    }

    public List<SourceConfig> list(UUID tenantId) {
        return sources.findByTenantId(tenantId);
    }

    public Connector connector(UUID tenantId, UUID sourceId) {
        SourceConfig source = sources.findByIdAndTenantId(sourceId, tenantId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        String decrypted = encryptor.decrypt(source.getConfig());
        return new JdbcConnector(json.readValue(decrypted, JdbcSettings.class));
    }
}