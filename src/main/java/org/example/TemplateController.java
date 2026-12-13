package org.example;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/templates")
public class TemplateController {
    private final TemplateService templateService;
    private final PdfTemplateEngine templateEngine;
    private final PdfFillerLib pdfFillerLib;

    public TemplateController(TemplateService templateService, PdfTemplateEngine templateEngine, PdfFillerLib pdfFillerLib) {
        this.templateService = templateService;
        this.templateEngine = templateEngine;
        this.pdfFillerLib = pdfFillerLib;
    }

    @GetMapping
    public ResponseEntity<?> listTemplates() {
        try {
            return ResponseEntity.ok(templateService.list());
        } catch (Exception e) {
            return error(e);
        }
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> createTemplate(@RequestParam("file") MultipartFile file,
                                            @RequestParam(value = "name", required = false) String name) {
        try {
            TemplateDefinition template = templateService.create(name, file.getOriginalFilename(), file.getBytes());
            return ResponseEntity.status(HttpStatus.CREATED).body(template);
        } catch (Exception e) {
            return error(e);
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> getTemplate(@PathVariable String id) {
        try {
            TemplateDefinition template = templateService.get(id);
            if (template == null) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(template);
        } catch (Exception e) {
            return error(e);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> updateTemplate(@PathVariable String id, @RequestBody TemplateDefinition changes) {
        try {
            TemplateDefinition template = templateService.update(id, changes);
            if (template == null) return ResponseEntity.notFound().build();
            return ResponseEntity.ok(template);
        } catch (Exception e) {
            return error(e);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteTemplate(@PathVariable String id) {
        try {
            if (!templateService.delete(id)) return ResponseEntity.notFound().build();
            return ResponseEntity.noContent().build();
        } catch (Exception e) {
            return error(e);
        }
    }

    @GetMapping("/{id}/acro")
    public ResponseEntity<?> downloadAcroTemplate(@PathVariable String id) {
        try {
            TemplateDefinition template = templateService.get(id);
            if (template == null) return ResponseEntity.notFound().build();
            String acroBase64 = templateEngine.createAcroTemplate(template.getTemplateBase64(), template.getFields());
            return pdfResponse(acroBase64, safeFileName(template.getName()) + "_acro_template.pdf");
        } catch (Exception e) {
            return error(e);
        }
    }

    @PostMapping("/{id}/generate")
    public ResponseEntity<?> generate(@PathVariable String id, @RequestBody GenerationRequest request) {
        try {
            TemplateDefinition template = templateService.get(id);
            if (template == null) return ResponseEntity.notFound().build();

            boolean flatten = request.getFlatten() == null || request.getFlatten();
            String resultBase64;
            if (Boolean.TRUE.equals(request.getUseAcroTemplate())) {
                String acroTemplate = templateEngine.createAcroTemplate(template.getTemplateBase64(), template.getFields());
                resultBase64 = pdfFillerLib.fillPdf(acroTemplate, request.getValues(), List.of(), flatten, null, null);
            } else {
                Map<String, PayloadModel.FieldAttribute> customFields = fieldsToCustomMap(template.getFields(), request.getValues());
                resultBase64 = pdfFillerLib.fillPdf(template.getTemplateBase64(), null, customFields, true, null, null);
            }

            return pdfResponse(resultBase64, safeFileName(template.getName()) + "_generated.pdf");
        } catch (Exception e) {
            return error(e);
        }
    }

    @GetMapping("/{id}/edited")
    public ResponseEntity<?> downloadEditedPdf(@PathVariable String id) {
        try {
            TemplateDefinition template = templateService.get(id);
            if (template == null) return ResponseEntity.notFound().build();
            String resultBase64 = pdfFillerLib.fillPdf(
                    template.getTemplateBase64(),
                    null,
                    fieldsToCustomMap(template.getFields(), Map.of()),
                    true,
                    null,
                    null
            );
            return pdfResponse(resultBase64, safeFileName(template.getName()) + "_edited.pdf");
        } catch (Exception e) {
            return error(e);
        }
    }

    private Map<String, PayloadModel.FieldAttribute> fieldsToCustomMap(List<TemplateFieldModel> fields, Map<String, Object> values) {
        Map<String, PayloadModel.FieldAttribute> map = new HashMap<>();
        if (fields == null) return map;
        for (TemplateFieldModel field : fields) {
            Object value = values != null ? values.get(field.getKey()) : null;
            if (value == null) value = field.getDefaultValue();
            PayloadModel.FieldAttribute attr = new PayloadModel.FieldAttribute();
            attr.value = formatValue(field, value, values);
            String type = field.getType() == null ? "text" : field.getType().toLowerCase();
            attr.type = ("image".equals(type) || "logo".equals(type)) ? "image" : "text";
            attr.fontSize = field.getFontSize() != null ? field.getFontSize() : 12;
            attr.color = field.getColor();
            attr.alignment = alignment(field.getAlignment());
            attr.fontFamily = field.getFontFamily();
            attr.backgroundColor = "cover".equals(type)
                    ? (field.getBackgroundColor() == null ? "white" : field.getBackgroundColor())
                    : Boolean.TRUE.equals(field.getCoverOriginal())
                    ? (field.getBackgroundColor() == null ? "white" : field.getBackgroundColor())
                    : field.getBackgroundColor();
            attr.position = new HashMap<>();
            attr.position.put("x", field.getX());
            attr.position.put("y", field.getY());
            attr.position.put("width", field.getWidth());
            attr.position.put("height", field.getHeight());
            attr.position.put("page", (float) field.getPage());
            map.put(field.getKey(), attr);
        }
        return map;
    }

    private PayloadModel.HorizontalAlignment alignment(String value) {
        if ("center".equalsIgnoreCase(value)) return PayloadModel.HorizontalAlignment.CENTER;
        if ("right".equalsIgnoreCase(value)) return PayloadModel.HorizontalAlignment.RIGHT;
        return PayloadModel.HorizontalAlignment.LEFT;
    }

    private Object formatValue(TemplateFieldModel field, Object value, Map<String, Object> values) {
        if (field.getDefaultValue() != null && hasPlaceholders(field.getDefaultValue().toString())) {
            return replacePlaceholders(field.getDefaultValue().toString(), values);
        }
        if (value == null) return "";
        String raw = value.toString();
        if (!"date".equalsIgnoreCase(field.getType())) return raw;

        LocalDate date = null;
        try {
            date = LocalDate.parse(raw);
        } catch (Exception e) {
            return raw;
        }

        String format = field.getFormat();
        if (format == null || format.isBlank()) {
            return date.format(DateTimeFormatter.ofPattern("dd MMMM yyyy", Locale.ENGLISH));
        }
        return format
                .replace("{{day}}", String.valueOf(date.getDayOfMonth()))
                .replace("{{day2}}", String.format("%02d", date.getDayOfMonth()))
                .replace("{{month}}", date.format(DateTimeFormatter.ofPattern("MMMM", Locale.ENGLISH)))
                .replace("{{month2}}", date.format(DateTimeFormatter.ofPattern("MM", Locale.ENGLISH)))
                .replace("{{year}}", String.valueOf(date.getYear()))
                .replace("{{iso}}", date.toString())
                .replace("{{value}}", raw);
    }

    private boolean hasPlaceholders(String value) {
        return value != null && Pattern.compile("\\{\\{\\s*[a-zA-Z0-9_.-]+\\s*\\}\\}").matcher(value).find();
    }

    private String replacePlaceholders(String template, Map<String, Object> values) {
        if (template == null) return "";
        Matcher matcher = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_.-]+)\\s*\\}\\}").matcher(template);
        StringBuffer result = new StringBuffer();
        while (matcher.find()) {
            Object replacement = values != null ? values.get(matcher.group(1)) : null;
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement != null ? replacement.toString() : ""));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private ResponseEntity<byte[]> pdfResponse(String base64, String filename) {
        byte[] bytes = java.util.Base64.getDecoder().decode(base64);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment", filename);
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    private String safeFileName(String value) {
        String fallback = "template";
        if (value == null || value.isBlank()) return fallback;
        String safe = value.trim().replaceAll("[^a-zA-Z0-9._-]+", "_");
        return safe.isBlank() ? fallback : safe;
    }

    private ResponseEntity<?> error(Exception e) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
    }
}
