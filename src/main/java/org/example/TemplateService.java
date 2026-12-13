package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

@Service
public class TemplateService {
    private final Path dataDir;
    private final Path legacyTemplateDir;
    private final String jdbcUrl;
    private final ObjectMapper mapper;

    public TemplateService(@Value("${app.data-dir:data}") String dataDirectory) throws Exception {
        this.mapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .enable(SerializationFeature.INDENT_OUTPUT);
        this.dataDir = Path.of(dataDirectory);
        this.legacyTemplateDir = dataDir.resolve("templates");
        Files.createDirectories(dataDir);
        this.jdbcUrl = "jdbc:sqlite:" + dataDir.resolve("pdf_templates.sqlite").toAbsolutePath();
        initializeSchema();
        migrateLegacyJsonTemplates();
    }

    public List<TemplateDefinition> list() throws Exception {
        List<TemplateDefinition> templates = new ArrayList<>();
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, name, original_file_name, created_at, updated_at, fields_json
                     FROM templates
                     ORDER BY updated_at DESC
                     """);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                TemplateDefinition template = mapTemplate(rs, false);
                templates.add(template);
            }
        }
        return templates;
    }

    public TemplateDefinition create(String name, String originalFileName, byte[] pdfBytes) throws Exception {
        TemplateDefinition template = new TemplateDefinition();
        template.setId(UUID.randomUUID().toString());
        template.setName((name == null || name.isBlank()) ? originalFileName : name.trim());
        template.setOriginalFileName(originalFileName);
        template.setTemplateBase64(java.util.Base64.getEncoder().encodeToString(pdfBytes));
        Instant now = Instant.now();
        template.setCreatedAt(now);
        template.setUpdatedAt(now);
        save(template);
        return template;
    }

    public TemplateDefinition get(String id) throws Exception {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     SELECT id, name, original_file_name, template_base64, created_at, updated_at, fields_json
                     FROM templates
                     WHERE id = ?
                     """)) {
            statement.setString(1, id);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) return null;
                return mapTemplate(rs, true);
            }
        }
    }

    public TemplateDefinition update(String id, TemplateDefinition changes) throws Exception {
        TemplateDefinition existing = get(id);
        if (existing == null) return null;
        if (changes.getName() != null && !changes.getName().isBlank()) existing.setName(changes.getName().trim());
        if (changes.getOriginalFileName() != null) existing.setOriginalFileName(changes.getOriginalFileName());
        if (changes.getTemplateBase64() != null && !changes.getTemplateBase64().isBlank()) {
            existing.setTemplateBase64(changes.getTemplateBase64());
        }
        existing.setFields(changes.getFields());
        existing.setUpdatedAt(Instant.now());
        save(existing);
        return existing;
    }

    public boolean delete(String id) throws Exception {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM templates WHERE id = ?")) {
            statement.setString(1, id);
            return statement.executeUpdate() > 0;
        }
    }

    private void save(TemplateDefinition template) throws Exception {
        try (Connection connection = connect();
             PreparedStatement statement = connection.prepareStatement("""
                     INSERT INTO templates (id, name, original_file_name, template_base64, created_at, updated_at, fields_json)
                     VALUES (?, ?, ?, ?, ?, ?, ?)
                     ON CONFLICT(id) DO UPDATE SET
                         name = excluded.name,
                         original_file_name = excluded.original_file_name,
                         template_base64 = excluded.template_base64,
                         updated_at = excluded.updated_at,
                         fields_json = excluded.fields_json
                     """)) {
            statement.setString(1, template.getId());
            statement.setString(2, template.getName());
            statement.setString(3, template.getOriginalFileName());
            statement.setString(4, template.getTemplateBase64());
            statement.setString(5, template.getCreatedAt().toString());
            statement.setString(6, template.getUpdatedAt().toString());
            statement.setString(7, mapper.writeValueAsString(template.getFields()));
            statement.executeUpdate();
        }
    }

    private TemplateDefinition mapTemplate(ResultSet rs, boolean includePdf) throws Exception {
        TemplateDefinition template = new TemplateDefinition();
        template.setId(rs.getString("id"));
        template.setName(rs.getString("name"));
        template.setOriginalFileName(rs.getString("original_file_name"));
        if (includePdf) template.setTemplateBase64(rs.getString("template_base64"));
        template.setCreatedAt(Instant.parse(rs.getString("created_at")));
        template.setUpdatedAt(Instant.parse(rs.getString("updated_at")));
        String fieldsJson = rs.getString("fields_json");
        if (fieldsJson != null && !fieldsJson.isBlank()) {
            template.setFields(mapper.readValue(
                    fieldsJson,
                    mapper.getTypeFactory().constructCollectionType(List.class, TemplateFieldModel.class)
            ));
        }
        return template;
    }

    private void initializeSchema() throws SQLException {
        try (Connection connection = connect();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS templates (
                        id TEXT PRIMARY KEY,
                        name TEXT NOT NULL,
                        original_file_name TEXT,
                        template_base64 TEXT NOT NULL,
                        created_at TEXT NOT NULL,
                        updated_at TEXT NOT NULL,
                        fields_json TEXT NOT NULL
                    )
                    """);
        }
    }

    private void migrateLegacyJsonTemplates() throws Exception {
        if (!Files.isDirectory(legacyTemplateDir)) return;
        try (Stream<Path> paths = Files.list(legacyTemplateDir)) {
            for (Path path : paths.filter(path -> path.getFileName().toString().endsWith(".json")).toList()) {
                TemplateDefinition template = readLegacy(path);
                if (template.getId() != null && get(template.getId()) == null) {
                    save(template);
                }
            }
        }
    }

    private TemplateDefinition readLegacy(Path path) throws IOException {
        return mapper.readValue(Files.readString(path, StandardCharsets.UTF_8), TemplateDefinition.class);
    }

    private Connection connect() throws SQLException {
        return DriverManager.getConnection(jdbcUrl);
    }
}
