package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class HtmlTemplateService {
    private final String jdbcUrl;
    private final ObjectMapper mapper;

    public HtmlTemplateService(ObjectMapper mapper, @Value("${app.data-dir:data}") String dataDirectory) throws Exception {
        this.mapper = mapper;
        Path dataDir = Path.of(dataDirectory);
        Files.createDirectories(dataDir);
        this.jdbcUrl = "jdbc:sqlite:" + dataDir.resolve("pdf_templates.sqlite").toAbsolutePath();
        initializeSchema();
    }

    public List<HtmlTemplateRecord> list() throws Exception {
        List<HtmlTemplateRecord> templates = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, name, created_at, updated_at
                     FROM html_templates
                     ORDER BY updated_at DESC
                     """);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                templates.add(mapRecord(rs, false));
            }
        }
        return templates;
    }

    public HtmlTemplateRecord get(String id) throws Exception {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, name, template_json, created_at, updated_at
                     FROM html_templates
                     WHERE id = ?
                     """)) {
            statement.setString(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? mapRecord(rs, true) : null;
            }
        }
    }

    public HtmlTemplateRecord create(String name, JsonNode template) throws Exception {
        validate(name, template);
        String id = UUID.randomUUID().toString();
        Instant now = Instant.now();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO html_templates (id, name, template_json, created_at, updated_at)
                     VALUES (?, ?, ?, ?, ?)
                     """)) {
            statement.setString(1, id);
            statement.setString(2, name.trim());
            statement.setString(3, mapper.writeValueAsString(template));
            statement.setString(4, now.toString());
            statement.setString(5, now.toString());
            statement.executeUpdate();
        }
        return get(id);
    }

    public HtmlTemplateRecord update(String id, String name, JsonNode template) throws Exception {
        validate(name, template);
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     UPDATE html_templates
                     SET name = ?, template_json = ?, updated_at = ?
                     WHERE id = ?
                     """)) {
            statement.setString(1, name.trim());
            statement.setString(2, mapper.writeValueAsString(template));
            statement.setString(3, Instant.now().toString());
            statement.setString(4, id);
            if (statement.executeUpdate() == 0) return null;
        }
        return get(id);
    }

    public boolean delete(String id) throws Exception {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM html_templates WHERE id = ?")) {
            statement.setString(1, id);
            return statement.executeUpdate() > 0;
        }
    }

    private void validate(String name, JsonNode template) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Template name is required.");
        if (template == null || !template.isObject()) throw new IllegalArgumentException("Template JSON object is required.");
        if (!template.has("pages") || !template.get("pages").isArray()) {
            throw new IllegalArgumentException("Template must contain pages[].");
        }
    }

    private HtmlTemplateRecord mapRecord(ResultSet rs, boolean includeTemplate) throws Exception {
        HtmlTemplateRecord record = new HtmlTemplateRecord();
        record.id = rs.getString("id");
        record.name = rs.getString("name");
        record.createdAt = rs.getString("created_at");
        record.updatedAt = rs.getString("updated_at");
        if (includeTemplate) record.template = mapper.readTree(rs.getString("template_json"));
        return record;
    }

    private void initializeSchema() throws Exception {
        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS html_templates (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        template_json TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL
                    )
                    """);
        }
    }

    private Connection connect() throws Exception {
        return DriverManager.getConnection(jdbcUrl);
    }

    public static class HtmlTemplateRecord {
        public String id;
        public String name;
        public JsonNode template;
        public String createdAt;
        public String updatedAt;
    }
}
