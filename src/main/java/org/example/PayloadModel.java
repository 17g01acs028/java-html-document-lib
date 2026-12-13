package org.example;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PayloadModel {

    private Object template; // Base64 string or Map with "value"
    private String activeRole;
    private List<UserRole> roles;
    private List<Map<String, FieldAttribute>> predefined;
    private Map<String, FieldAttribute> custome; // "custome" is preserved from original code
    private WatermarkConfig watermark;
    private Object fonts; // Can be Map or List
    private String responseFormat; // "binary" or "base64"
    private Boolean flattenAll;
    private List<String> flattenFields;

    public Object getTemplate() { return template; }
    public void setTemplate(Object template) { this.template = template; }

    public String getActiveRole() { return activeRole; }
    public void setActiveRole(String activeRole) { this.activeRole = activeRole; }

    public List<UserRole> getRoles() { return roles; }
    public void setRoles(List<UserRole> roles) { this.roles = roles; }

    public List<Map<String, FieldAttribute>> getPredefined() { return predefined; }
    public void setPredefined(List<Map<String, FieldAttribute>> predefined) { this.predefined = predefined; }

    @JsonProperty("custome")
    public Map<String, FieldAttribute> getCustome() { return custome; }
    public void setCustome(Map<String, FieldAttribute> custome) { this.custome = custome; }

    public WatermarkConfig getWatermark() { return watermark; }
    public void setWatermark(WatermarkConfig watermark) { this.watermark = watermark; }

    public Object getFonts() { return fonts; }
    public void setFonts(Object fonts) { this.fonts = fonts; }

    public String getResponseFormat() { return responseFormat; }
    public void setResponseFormat(String responseFormat) { this.responseFormat = responseFormat; }

    public Boolean getFlattenAll() { return flattenAll; }
    public void setFlattenAll(Boolean flattenAll) { this.flattenAll = flattenAll; }

    public List<String> getFlattenFields() { return flattenFields; }
    public void setFlattenFields(List<String> flattenFields) { this.flattenFields = flattenFields; }

    /**
     * Incrementally updates the model with the provided changes.
     * Preserves existing attributes and styles unless explicitly overridden.
     */
    public void patch(Map<String, Object> updates) {
        if (updates == null) return;
        ObjectMapper mapper = new ObjectMapper();

        for (Map.Entry<String, Object> entry : updates.entrySet()) {
            String key = entry.getKey();
            Object val = entry.getValue();

            // 1. Handle Global Properties
            if ("template".equals(key)) this.template = val;
            else if ("flattenAll".equals(key)) this.flattenAll = (val instanceof Boolean) ? (Boolean) val : Boolean.parseBoolean(val.toString());
            else if ("flattenFields".equals(key) && val instanceof List) {
                this.flattenFields = new ArrayList<>();
                for (Object o : (List<?>) val) this.flattenFields.add(o.toString());
            }
            else if ("activeRole".equals(key)) this.activeRole = val.toString();
            else if ("watermark".equals(key)) {
                if (this.watermark == null) this.watermark = new WatermarkConfig();
                try { mapper.updateValue(this.watermark, val); } catch (Exception e) {}
            }
            else {
                // 2. Handle Fields (Predefined or Custom)
                FieldAttribute attr = findField(key);
                if (attr != null) {
                    if (val instanceof Map) {
                        try { mapper.updateValue(attr, val); } catch (Exception e) {}
                    } else {
                        attr.value = val;
                    }
                }
            }
        }
    }

    private FieldAttribute findField(String name) {
        // Search custom fields first
        if (custome != null && custome.containsKey(name)) return custome.get(name);
        // Search predefined sections
        if (predefined != null) {
            for (Map<String, FieldAttribute> section : predefined) {
                if (section != null && section.containsKey(name)) return section.get(name);
            }
        }
        return null;
    }

    /**
     * Reverse lookup to find keys (field names) associated with a specific value.
     * Useful for identifying technical field IDs from human-readable data.
     */
    public List<String> findKeysByValue(Object targetValue) {
        List<String> foundKeys = new ArrayList<>();
        
        // 1. Search predefined sections
        if (predefined != null) {
            for (Map<String, FieldAttribute> section : predefined) {
                if (section == null) continue;
                for (Map.Entry<String, FieldAttribute> entry : section.entrySet()) {
                    if (java.util.Objects.equals(targetValue, entry.getValue().value)) {
                        foundKeys.add(entry.getKey());
                    }
                }
            }
        }

        // 2. Search custom fields
        if (custome != null) {
            for (Map.Entry<String, FieldAttribute> entry : custome.entrySet()) {
                if (java.util.Objects.equals(targetValue, entry.getValue().value)) {
                    foundKeys.add(entry.getKey());
                }
            }
        }
        
        return foundKeys;
    }

    /**
     * Serializes this model to a clean JSON string for database storage.
     */
    public String toJson() throws Exception {
        return new ObjectMapper().writeValueAsString(this);
    }

    /**
     * Reconstructs a PayloadModel from a stored JSON string.
     */
    public static PayloadModel fromJson(String json) throws Exception {
        return new ObjectMapper().readValue(json, PayloadModel.class);
    }

    public static class UserRole {
        public String role;
        public List<String> fields;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class FieldAttribute {
        public Object value;
        public String type;
        
        @com.fasterxml.jackson.annotation.JsonAlias({"font", "size", "fontsize", "fontSize"})
        public Integer fontSize;
        
        public String color;
        @com.fasterxml.jackson.annotation.JsonAlias({"backgroundColor", "highlightColor"})
        public String backgroundColor;
        public String fontFamily;
        public Integer weight;
        public Boolean bold;
        public Boolean italic;
        public Object underline; // Boolean or String
        public String underlineColor;
        public Double underlineOffset;
        public Double spaceBetween;
        public Double underlinePadding;
        public HorizontalAlignment alignment;
        public VerticalAlignment verticalAlignment;
        public String padding; // CSS format: "5px" or "2px 10px" etc.
        public Object pages; // "all" or List<Integer>
        public Float opacity;
        public Map<String, Float> position; // x, y, width, height, page
    }

    public enum HorizontalAlignment {
        @com.fasterxml.jackson.annotation.JsonProperty("left") LEFT,
        @com.fasterxml.jackson.annotation.JsonProperty("center") CENTER,
        @com.fasterxml.jackson.annotation.JsonProperty("right") RIGHT;

        @com.fasterxml.jackson.annotation.JsonValue
        public String toString() { return name().toLowerCase(); }
    }

    public enum VerticalAlignment {
        @com.fasterxml.jackson.annotation.JsonProperty("top") TOP,
        @com.fasterxml.jackson.annotation.JsonProperty("center") CENTER,
        @com.fasterxml.jackson.annotation.JsonProperty("bottom") BOTTOM;

        @com.fasterxml.jackson.annotation.JsonValue
        public String toString() { return name().toLowerCase(); }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class WatermarkConfig {
        public String text;
        public String image;
        public Object pages; // "all" or List<Integer>
        public String color;
        public String fontFamily;
        
        @com.fasterxml.jackson.annotation.JsonAlias({"fontSize", "size", "fontsize"})
        public Integer fontSize; // Unified

        public Integer getFontSize() { return fontSize; }
        public void setFontSize(Integer size) { this.fontSize = size; }
        
        public Integer weight;
        public float opacity;
        public float rotation;

        // Default constructor for Jackson
        public WatermarkConfig() {}

        // Single-string constructor to handle simple text values
        public WatermarkConfig(String text) {
            this.text = text;
            this.opacity = 0.5f; // Default opacity
        }
    }
}
