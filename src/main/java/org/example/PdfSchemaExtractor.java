package org.example;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDField;
import org.apache.pdfbox.pdmodel.interactive.form.PDPushButton;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;

import java.io.IOException;
import java.util.*;

/**
 * Extracts schema information (fields, types, positions) from PDF documents.
 */
public class PdfSchemaExtractor {

    /**
     * Extracts all detectable fields from a PDF document.
     * @param pdfBytes Binary data of the PDF document.
     * @return A map containing a list of field details and the total count.
     * @throws IOException If the PDF cannot be loaded.
     */
    public static Map<String, Object> extractSchema(byte[] pdfBytes) throws IOException {
        try (PDDocument document = PDDocument.load(pdfBytes)) {
            PDAcroForm acroForm = document.getDocumentCatalog().getAcroForm();
            List<Map<String, Object>> fieldDetails = new ArrayList<>();
            
            // Map to store values before clearing them
            Map<String, String> originalValues = new HashMap<>();
            
            // 1. Standard Fields from AcroForm
            if (acroForm != null) {
                for (PDField field : acroForm.getFieldTree()) {
                    if (field instanceof org.apache.pdfbox.pdmodel.interactive.form.PDTerminalField) {
                        Map<String, Object> details = extractFieldDetails(document, field);
                        fieldDetails.add(details);
                        
                        // Clear the value in the document so it's not "baked in" to the rendered image
                        try {
                            if (field instanceof org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox) {
                                ((org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox)field).unCheck();
                            } else {
                                field.setValue("");
                            }
                        } catch (Exception e) {}
                    }
                }
            }
            
            // 2. GENERATE CLEANED TEMPLATE: 
            // Use the standard filler engine to create a "whiteout" version of the PDF.
            Map<String, Object> emptyValues = new HashMap<>();
            Map<String, PdfFormFiller.CustomField> cleanStyles = new HashMap<>();
            for (Map<String, Object> detail : fieldDetails) {
                String name = (String) detail.get("name");
                emptyValues.put(name, "");
                
                Map<String, Float> rect = (Map<String, Float>) detail.get("rect");
                int page = (int) detail.get("page");
                
                // Create a CustomField that acts as a "Whiteout" (Solid White background, empty value)
                cleanStyles.put(name, new PdfFormFiller.CustomField(
                    name, "", PdfFormFiller.CustomFieldType.TEXT, page, 
                    rect.get("x"), rect.get("y"), rect.get("w"), rect.get("h"), 
                    10.0f, "Helvetica", PdfFormFiller.TextStyle.NORMAL, 
                    PdfFormFiller.TextAlignment.LEFT, PdfFormFiller.VerticalAlignment.CENTER, 
                    null, "white", null, null, "Helvetica", 400, false, null, 2.0f, 0.0
                ));
            }
            
            String originalBase64 = java.util.Base64.getEncoder().encodeToString(pdfBytes);
            String cleanedBase64 = originalBase64;
            try {
                cleanedBase64 = PdfFormFiller.fillPdfForm(originalBase64, emptyValues, null, null, true, null, cleanStyles, null);
            } catch (Exception e) {
                System.err.println("Failed to generate cleaned template using filler engine: " + e.getMessage());
            }

            Map<String, Object> result = new HashMap<>();
            result.put("fields", fieldDetails);
            result.put("count", fieldDetails.size());
            result.put("cleanedBase64", cleanedBase64);
            return result;
        }
    }

    private static Map<String, Object> extractFieldDetails(PDDocument document, PDField field) {
        Map<String, Object> details = new HashMap<>();
        String fieldName = field.getFullyQualifiedName();
        String fieldType = field.getClass().getSimpleName();
        
        // Smart detection for Image Fields (Adobe Acrobat often uses PDPushButton)
        if (field instanceof PDPushButton) {
            String lowerName = fieldName.toLowerCase();
            if (lowerName.contains("image") || lowerName.contains("photo") || lowerName.contains("signature")) {
                fieldType = "PDImageField";
            }
        }
        
        details.put("name", fieldName);
        details.put("type", fieldType);
        
        try {
            String value = field.getValueAsString();
            if (value != null && !value.isEmpty()) {
                details.put("value", value);
            }
        } catch (Exception e) {
            // Ignore if value extraction fails
        }
        
        if (!field.getWidgets().isEmpty()) {
            PDAnnotationWidget widget = field.getWidgets().get(0);
            PDRectangle rect = widget.getRectangle();
            details.put("page", PdfFormFiller.findPageNumber(document, widget));
            details.put("rect", mapRect(rect));
        }
        return details;
    }

    private static Map<String, Object> extractOrphanDetails(PDDocument document, COSDictionary dict, String name) {
        Map<String, Object> details = new HashMap<>();
        details.put("name", name);
        details.put("type", "OrphanWidget");
        
        PDAnnotationWidget widget = new PDAnnotationWidget(dict);
        PDRectangle rect = widget.getRectangle();
        details.put("page", PdfFormFiller.findPageNumber(document, widget));
        details.put("rect", mapRect(rect));
        return details;
    }

    private static Map<String, Float> mapRect(PDRectangle rect) {
        Map<String, Float> rectMap = new HashMap<>();
        rectMap.put("x", rect.getLowerLeftX());
        rectMap.put("y", rect.getLowerLeftY());
        rectMap.put("w", rect.getWidth());
        rectMap.put("h", rect.getHeight());
        return rectMap;
    }
}
