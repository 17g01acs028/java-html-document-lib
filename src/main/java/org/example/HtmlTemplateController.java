package org.example;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/html-templates")
public class HtmlTemplateController {
    private final HtmlTemplateService service;
    private final HtmlCertificateController certificateController;
    private final ObjectMapper mapper;

    public HtmlTemplateController(HtmlTemplateService service, HtmlCertificateController certificateController, ObjectMapper mapper) {
        this.service = service;
        this.certificateController = certificateController;
        this.mapper = mapper;
    }

    @GetMapping
    public ResponseEntity<?> list() {
        try {
            return ResponseEntity.ok(service.list());
        } catch (Exception error) {
            return serverError(error);
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> get(@PathVariable String id) {
        try {
            HtmlTemplateService.HtmlTemplateRecord template = service.get(id);
            return template == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(template);
        } catch (Exception error) {
            return serverError(error);
        }
    }

    @PostMapping
    public ResponseEntity<?> create(@RequestBody SaveHtmlTemplateRequest request) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request.name, request.template));
        } catch (IllegalArgumentException error) {
            return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
        } catch (Exception error) {
            return serverError(error);
        }
    }

    @PutMapping("/{id}")
    public ResponseEntity<?> update(@PathVariable String id, @RequestBody SaveHtmlTemplateRequest request) {
        try {
            HtmlTemplateService.HtmlTemplateRecord template = service.update(id, request.name, request.template);
            return template == null ? ResponseEntity.notFound().build() : ResponseEntity.ok(template);
        } catch (IllegalArgumentException error) {
            return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
        } catch (Exception error) {
            return serverError(error);
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(@PathVariable String id) {
        try {
            return service.delete(id) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
        } catch (Exception error) {
            return serverError(error);
        }
    }

    @PostMapping(value = "/{id}/generate", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<?> generate(@PathVariable String id, @RequestBody(required = false) GenerateSavedTemplateRequest request) {
        try {
            HtmlTemplateService.HtmlTemplateRecord saved = service.get(id);
            if (saved == null) return ResponseEntity.notFound().build();
            ObjectNode template = saved.template.deepCopy();
            ObjectNode values = template.with("values");
            if (request != null && request.values != null) {
                request.values.forEach(values::put);
            }
            template.put("name", saved.name);
            HtmlCertificateController.HtmlCertificateRequest generationRequest =
                    mapper.treeToValue(template, HtmlCertificateController.HtmlCertificateRequest.class);
            return certificateController.generate(generationRequest);
        } catch (IllegalArgumentException error) {
            return ResponseEntity.badRequest().body(Map.of("error", error.getMessage()));
        } catch (Exception error) {
            return serverError(error);
        }
    }

    private ResponseEntity<?> serverError(Exception error) {
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", error.getMessage()));
    }

    public static class SaveHtmlTemplateRequest {
        public String name;
        public JsonNode template;
    }

    public static class GenerateSavedTemplateRequest {
        public Map<String, String> values;
    }
}
