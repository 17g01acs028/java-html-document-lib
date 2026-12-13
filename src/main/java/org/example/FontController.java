package org.example;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/fonts")
public class FontController {
    private final PdfFillerLib pdfFillerLib;

    public FontController(PdfFillerLib pdfFillerLib) {
        this.pdfFillerLib = pdfFillerLib;
    }

    @GetMapping
    public ResponseEntity<?> listFonts() {
        return ResponseEntity.ok(Map.of("fonts", pdfFillerLib.getFontManager().getAllFontNames()));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> uploadFont(@RequestParam("file") MultipartFile file,
                                        @RequestParam(value = "name", required = false) String name) {
        try {
            String finalName = cleanName((name == null || name.isBlank()) ? file.getOriginalFilename() : name);
            if (finalName.isBlank()) return ResponseEntity.badRequest().body(Map.of("error", "Font name is required"));
            pdfFillerLib.getFontManager().saveFont(finalName, file.getBytes());
            return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("name", finalName));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }

    private String cleanName(String name) {
        if (name == null) return "";
        String clean = name.replaceAll("\\.(ttf|otf)$", "");
        return clean.trim().replaceAll("[^a-zA-Z0-9._-]+", "_");
    }
}
