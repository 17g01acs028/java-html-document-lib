package org.example;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class TemplateDefinition {
    private String id;
    private String name;
    private String originalFileName;
    private String templateBase64;
    private Instant createdAt;
    private Instant updatedAt;
    private List<TemplateFieldModel> fields = new ArrayList<>();

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }

    public String getTemplateBase64() { return templateBase64; }
    public void setTemplateBase64(String templateBase64) { this.templateBase64 = templateBase64; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public List<TemplateFieldModel> getFields() { return fields; }
    public void setFields(List<TemplateFieldModel> fields) {
        this.fields = fields != null ? fields : new ArrayList<>();
    }
}
