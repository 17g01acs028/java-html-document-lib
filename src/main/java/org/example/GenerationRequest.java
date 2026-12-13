package org.example;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.HashMap;
import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public class GenerationRequest {
    private Map<String, Object> values = new HashMap<>();
    private Boolean flatten = true;
    private Boolean useAcroTemplate = false;

    public Map<String, Object> getValues() { return values; }
    public void setValues(Map<String, Object> values) {
        this.values = values != null ? values : new HashMap<>();
    }

    public Boolean getFlatten() { return flatten; }
    public void setFlatten(Boolean flatten) { this.flatten = flatten; }

    public Boolean getUseAcroTemplate() { return useAcroTemplate; }
    public void setUseAcroTemplate(Boolean useAcroTemplate) { this.useAcroTemplate = useAcroTemplate; }
}
