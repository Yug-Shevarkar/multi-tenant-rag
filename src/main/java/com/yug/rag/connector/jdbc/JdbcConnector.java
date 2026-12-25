package com.yug.rag.connector.jdbc;

import com.yug.rag.connector.Connector;
import com.yug.rag.connector.SourceRecord;

import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class JdbcConnector implements Connector {

    private static final int MAX_ROWS = 1000;

    private final JdbcSettings settings;

    public JdbcConnector(JdbcSettings settings) {
        this.settings = settings;
    }

    @Override
    public void testConnection() {
        schema();
    }

    @Override
    public List<String> schema() {
        String sql = "SELECT * FROM (" + settings.query() + ") src WHERE 1 = 0";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet rows = statement.executeQuery()) {
            ResultSetMetaData meta = rows.getMetaData();
            List<String> columns = new ArrayList<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                columns.add(meta.getColumnLabel(i));
            }
            return columns;
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read from the data source", e);
        }
    }

    @Override
    public List<SourceRecord> fetch(Instant since) {
        String updated = settings.updatedAtColumn();
        String sql = "SELECT * FROM (" + settings.query() + ") src WHERE src." + updated
                + " > ? ORDER BY src." + updated;
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.from(since));
            statement.setMaxRows(MAX_ROWS);
            try (ResultSet rows = statement.executeQuery()) {
                ResultSetMetaData meta = rows.getMetaData();
                List<SourceRecord> records = new ArrayList<>();
                while (rows.next()) {
                    Map<String, Object> fields = new LinkedHashMap<>();
                    for (int i = 1; i <= meta.getColumnCount(); i++) {
                        fields.put(meta.getColumnLabel(i), rows.getString(i));
                    }
                    records.add(new SourceRecord(rows.getString(settings.idColumn()),
                            rows.getTimestamp(updated).toInstant(), fields));
                }
                return records;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Could not read from the data source", e);
        }
    }

    private Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection(
                settings.url(), settings.username(), settings.password());
        connection.setReadOnly(true);
        return connection;
    }
}