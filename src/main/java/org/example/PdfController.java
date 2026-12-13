package org.example;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Base64;
import java.util.Map;

@RestController
@RequestMapping("/api/pdf")
public class PdfController {

    private final PdfFillerLib pdfFillerLib;

    @Autowired
    public PdfController(PdfFillerLib pdfFillerLib) {
        this.pdfFillerLib = pdfFillerLib;
    }

    @PostMapping("/schema")
    public ResponseEntity<?> getSchema(@RequestParam("file") MultipartFile file) {
        try {
            String base64Template = Base64.getEncoder().encodeToString(file.getBytes());
            Map<String, Object> schema = pdfFillerLib.getSchema(base64Template);
            return ResponseEntity.ok(schema);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }

    @PostMapping("/fill")
    public ResponseEntity<?> fillPdf(@RequestBody PayloadModel payload) {
        try {
            String filledPdfBase64 = pdfFillerLib.fillPdf(payload);
            byte[] pdfBytes = Base64.getDecoder().decode(filledPdfBase64);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_PDF);
            headers.setContentDispositionFormData("attachment", "filled_document.pdf");
            
            return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", e.getMessage()));
        }
    }
}
