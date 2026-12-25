package com.yug.rag.connector.file;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.SourceRecord;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class FileConnector implements Connector {

    private final FileSettings settings;
    private final Path file;

    public FileConnector(FileSettings settings, Path tenantFolder) {
        this.settings = settings;
        this.file = tenantFolder.resolve(settings.fileName());
    }

    @Override
    public void testConnection() {
        schema();
    }

    @Override
    public String origin() {
        return settings.fileName();
    }

    @Override
    public List<String> schema() {
        if (settings.format() == FileSettings.Format.FIXED) {
            if (settings.columns() == null || settings.columns().isEmpty()) {
                throw new IllegalStateException("Fixed-width files need a column layout");
            }
            return settings.columns().stream().map(FileSettings.Column::name).toList();
        }
        List<List<String>> rows = parseCsv(read());
        if (rows.isEmpty()) {
            throw new IllegalStateException("File is empty");
        }
        return rows.get(0).stream().map(String::trim).toList();
    }

    @Override
    public List<SourceRecord> fetch(Instant since) {
        Instant modified = modified();
        if (!modified.isAfter(since)) {
            return List.of();
        }
        List<String> names = schema();
        List<SourceRecord> records = new ArrayList<>();
        for (List<String> values : rows()) {
            Map<String, Object> fields = new LinkedHashMap<>();
            for (int i = 0; i < names.size(); i++) {
                fields.put(names.get(i), i < values.size() ? values.get(i).trim() : "");
            }
            Object id = fields.get(settings.idColumn());
            if (id == null || id.toString().isEmpty()) {
                throw new IllegalStateException("A row has no value in column " + settings.idColumn());
            }
            records.add(new SourceRecord(id.toString(), modified, fields));
        }
        return records;
    }

    private List<List<String>> rows() {
        if (settings.format() == FileSettings.Format.CSV) {
            List<List<String>> all = parseCsv(read());
            return all.subList(1, all.size());
        }
        return read().lines().filter(line -> !line.isBlank()).map(this::slice).toList();
    }

    private List<String> slice(String line) {
        return settings.columns().stream().map(column -> {
            int from = Math.min(Math.max(column.start() - 1, 0), line.length());
            int to = Math.min(from + Math.max(column.length(), 0), line.length());
            return line.substring(from, to);
        }).toList();
    }

    // handles quoted values, commas inside quotes and doubled quotes
    static List<List<String>> parseCsv(String text) {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quoted) {
                if (c != '"') {
                    value.append(c);
                } else if (i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    value.append('"');
                    i++;
                } else {
                    quoted = false;
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                row.add(value.toString());
                value.setLength(0);
            } else if (c == '\n') {
                row.add(value.toString());
                value.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else if (c != '\r') {
                value.append(c);
            }
        }
        if (!value.isEmpty() || !row.isEmpty()) {
            row.add(value.toString());
            rows.add(row);
        }
        rows.removeIf(r -> r.size() == 1 && r.get(0).isBlank());
        return rows;
    }

    private String read() {
        try {
            byte[] bytes = Files.readAllBytes(file);
            String text;
            try {
                text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                // older Windows exports are often not UTF-8
                text = new String(bytes, Charset.forName("windows-1252"));
            }
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (IOException e) {
            throw new IllegalStateException("Could not read file " + settings.fileName(), e);
        }
    }

    private Instant modified() {
        try {
            return Files.getLastModifiedTime(file).toInstant();
        } catch (IOException e) {
            throw new IllegalStateException("Could not read file " + settings.fileName(), e);
        }
    }
}