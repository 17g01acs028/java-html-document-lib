package org.example;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<HtmlCertificateController.ApiError> handleBadJson(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new HtmlCertificateController.ApiError(
                        "INVALID_JSON",
                        "The request body is not valid JSON or does not match the expected schema.",
                        "Export a fresh Template JSON from the editor and send it with Content-Type: application/json. Check for missing commas, invalid base64 strings, or wrong field types."
                ));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<HtmlCertificateController.ApiError> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new HtmlCertificateController.ApiError(
                        "BAD_TEMPLATE_REQUEST",
                        ex.getMessage(),
                        "Compare your payload with docs/HTML_CERTIFICATE_API.md. Required pieces are elements or pages[].elements, plus data URLs for backgrounds/images or base64 values for image placeholders."
                ));
    }
}
