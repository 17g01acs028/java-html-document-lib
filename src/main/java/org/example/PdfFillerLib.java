package org.example;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.HashMap;

/**
 * Main entry point for the PdfFiller Library.
 * Provides a simplified API for filling PDF forms, extracting schemas, and managing fonts.
 */
public class PdfFillerLib {
    private final FontManager fontManager;

    /**
     * Initializes the library with a custom font directory.
     * @param fontDirectory Path to the directory where fonts are stored.
     */
    public PdfFillerLib(String fontDirectory) {
        this.fontManager = new FontManager(fontDirectory);
    }

    /**
     * Fills a PDF form using a single PayloadModel object.
     * All settings (template, values, watermark, flattening) are extracted from the model.
     * @param payload The complete configuration and data model.
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String fillPdf(PayloadModel payload) throws Exception {
        if (payload == null) throw new Exception("Payload cannot be null");
        
        // Resolve base64 template
        String base64Template = null;
        Object templateRaw = payload.getTemplate();
        if (templateRaw instanceof String) {
            base64Template = (String) templateRaw;
        } else if (templateRaw instanceof Map) {
            Map<?, ?> tMap = (Map<?, ?>) templateRaw;
            if (tMap.containsKey("value")) base64Template = tMap.get("value").toString();
            else if (tMap.containsKey("base64")) base64Template = tMap.get("base64").toString();
        }
        
        if (base64Template == null) throw new Exception("Template missing or invalid in payload");

        // Resolve flattening
        boolean flattenAll = (payload.getFlattenAll() != null) ? payload.getFlattenAll() : false;
        
        return fillPdf(base64Template, null, payload, flattenAll, null, null);
    }

    /**
     * Fills a PDF form using a single PayloadModel object.
     * All settings (template, values, watermark, flattening) are extracted from the model.
     * @param payload The complete configuration and data model.
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String fillPdf(String payload) throws Exception {
        if (payload == null || payload.isEmpty()) throw new Exception("Payload cannot be null or empty");

        // Convert Sting payload to Payload Model
        PayloadModel payloadModel = PayloadModel.fromJson(payload);

        // Resolve base64 template
        String base64Template = null;
        Object templateRaw = payloadModel.getTemplate();
        if (templateRaw instanceof String) {
            base64Template = (String) templateRaw;
        } else if (templateRaw instanceof Map) {
            Map<?, ?> tMap = (Map<?, ?>) templateRaw;
            if (tMap.containsKey("value")) base64Template = tMap.get("value").toString();
            else if (tMap.containsKey("base64")) base64Template = tMap.get("base64").toString();
        }

        if (base64Template == null) throw new Exception("Template missing or invalid in payload");

        // Resolve flattening
        boolean flattenAll = (payloadModel.getFlattenAll() != null) ? payloadModel.getFlattenAll() : false;

        return fillPdf(base64Template, null, payloadModel, flattenAll, null, null);
    }

    /**
     * Fills a PDF form using the provided template and field values.
     * @param base64Template The PDF template as a base64 string.
     * @param fieldValues Map of AcroForm field values.
     * @param customFields List of custom coordinate-based fields.
     * @param flattenAll Whether to flatten all fields.
     * @param watermark Optional watermark configuration.
     * @param predefinedStyles Optional styling for AcroForm fields.
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String fillPdf(String base64Template, 
                          Map<String, Object> fieldValues, 
                          List<PdfFormFiller.CustomField> customFields,
                          boolean flattenAll,
                          PdfFormFiller.Watermark watermark,
                          Map<String, PdfFormFiller.CustomField> predefinedStyles) throws Exception {
        
        // Resolve fonts from FontManager
        Map<String, String> fontsForFiller = new HashMap<>();
        List<String> fontNames = fontManager.getAllFontNames();
        for (String name : fontNames) {
            byte[] data = fontManager.getFont(name);
            if (data != null) {
                fontsForFiller.put(name, Base64.getEncoder().encodeToString(data));
            }
        }

        return PdfFormFiller.fillPdfForm(
                base64Template, 
                fieldValues, 
                customFields, 
                null, // fieldsToFlatten
                flattenAll, 
                watermark, 
                predefinedStyles, 
                fontsForFiller
        );
    }

    /**
     * Fills a PDF form with advanced options using PayloadModel configuration objects.
     * @param base64Template The PDF template as a base64 string.
     * @param fieldValues Map of AcroForm field values.
     * @param customFields Map of custom coordinate-based fields (PayloadModel.FieldAttribute).
     * @param flattenAll Whether to flatten all fields.
     * @param watermarkConfig Optional watermark configuration (PayloadModel.WatermarkConfig).
     * @param predefinedStyles Optional styling for AcroForm fields (PayloadModel.FieldAttribute).
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String fillPdf(String base64Template, 
                          Map<String, Object> fieldValues, 
                          Map<String, PayloadModel.FieldAttribute> customFields,
                          boolean flattenAll,
                          PayloadModel.WatermarkConfig watermarkConfig,
                          Map<String, PayloadModel.FieldAttribute> predefinedStyles) throws Exception {

        // 1. Convert WatermarkConfig to PdfFormFiller.Watermark
        PdfFormFiller.Watermark watermark = null;
        if (watermarkConfig != null) {
            int wmFontSize = (watermarkConfig.fontSize != null && watermarkConfig.fontSize > 0) ? watermarkConfig.fontSize : 60;
            watermark = new PdfFormFiller.Watermark(
                watermarkConfig.text, 
                watermarkConfig.image, 
                (watermarkConfig.opacity > 0) ? watermarkConfig.opacity : 0.5f,
                watermarkConfig.rotation,
                watermarkConfig.color,
                watermarkConfig.fontFamily,
                wmFontSize,
                (watermarkConfig.weight != null) ? watermarkConfig.weight : 400
            );
        }

        // 2. Convert Map<String, FieldAttribute> customFields to List<PdfFormFiller.CustomField>
        List<PdfFormFiller.CustomField> customList = new ArrayList<>();
        if (customFields != null) {
            for (Map.Entry<String, PayloadModel.FieldAttribute> entry : customFields.entrySet()) {
                customList.add(convertToCustomFieldNew(entry.getKey(), entry.getValue()));
            }
        }

        // 3. Convert Map<String, FieldAttribute> predefinedStyles to Map<String, PdfFormFiller.CustomField>
        Map<String, PdfFormFiller.CustomField> styledMap = new HashMap<>();
        if (predefinedStyles != null) {
            for (Map.Entry<String, PayloadModel.FieldAttribute> entry : predefinedStyles.entrySet()) {
                styledMap.put(entry.getKey(), convertToCustomFieldNew(entry.getKey(), entry.getValue()));
            }
        }

        return fillPdf(base64Template, fieldValues, customList, flattenAll, watermark, styledMap);
    }
    /**
     * Advanced fill method that handles PayloadModel objects alongside direct overrides.
     * Maps predefined fields from the payload into both values and styles maps.
     */
    public String fillPdf(String base64Template, 
                          Map<String, Object> fieldValues, 
                          PayloadModel payload,
                          boolean flattenAll,
                          PayloadModel.WatermarkConfig watermarkConfig,
                          Map<String, PayloadModel.FieldAttribute> customFields) throws Exception {

        // 1. Resolve final values and styles from the PayloadModel
        Map<String, Object> finalValues = new HashMap<>();
        if (fieldValues != null) finalValues.putAll(fieldValues);

        Map<String, PayloadModel.FieldAttribute> finalPredefinedStyles = new HashMap<>();

        if (payload != null && payload.getPredefined() != null) {
            for (Map<String, PayloadModel.FieldAttribute> section : payload.getPredefined()) {
                if (section != null) {
                    for (Map.Entry<String, PayloadModel.FieldAttribute> entry : section.entrySet()) {
                        String key = entry.getKey();
                        PayloadModel.FieldAttribute attr = entry.getValue();
                        if (attr != null) {
                            if (attr.value != null) finalValues.put(key, attr.value);
                            finalPredefinedStyles.put(key, attr);
                        }
                    }
                }
            }
        }

        // 2. Resolve final custom fields (coordinate-based)
        // PRIORITY: If customFields is passed (even as empty), use it. 
        // fallback to payload ONLY if customFields is null and payload exists.
        // HOWEVER, to avoid "ghosts", if the user explicitly passes NULL for both, we handle as empty.
        Map<String, PayloadModel.FieldAttribute> resolvedCustomFields = new HashMap<>();
        if (customFields != null) {
            resolvedCustomFields.putAll(customFields);
        } else if (payload != null && payload.getCustome() != null) {
            resolvedCustomFields.putAll(payload.getCustome());
        }

        List<PdfFormFiller.CustomField> customList = new ArrayList<>();
        for (Map.Entry<String, PayloadModel.FieldAttribute> entry : resolvedCustomFields.entrySet()) {
            customList.add(convertToCustomFieldNew(entry.getKey(), entry.getValue()));
        }

        Map<String, PdfFormFiller.CustomField> styledMap = new HashMap<>();
        for (Map.Entry<String, PayloadModel.FieldAttribute> entry : finalPredefinedStyles.entrySet()) {
            styledMap.put(entry.getKey(), convertToCustomFieldNew(entry.getKey(), entry.getValue()));
        }

        // 3. Resolve final watermark
        // PRIORITY: Direct argument wins. Fallback to payload if direct is null.
        PayloadModel.WatermarkConfig finalWatermark = null;
        if (watermarkConfig != null) {
            finalWatermark = watermarkConfig;
        } else if (payload != null) {
            finalWatermark = payload.getWatermark();
        }

        // 4. Resolve flattening
        List<String> finalFlattenFields = null;
        if (payload != null && payload.getFlattenFields() != null) {
            finalFlattenFields = payload.getFlattenFields();
        }

        // 5. Resolve fonts
        Map<String, String> fontsForFiller = new HashMap<>();
        List<String> fontNames = fontManager.getAllFontNames();
        for (String name : fontNames) {
            byte[] data = fontManager.getFont(name);
            if (data != null) {
                fontsForFiller.put(name, Base64.getEncoder().encodeToString(data));
            }
        }

        // 6. Direct engine call
        return PdfFormFiller.fillPdfForm(
                base64Template, 
                finalValues, 
                customList, 
                finalFlattenFields,
                flattenAll, 
                PdfFillerLib.convertToFillerWatermark(finalWatermark), 
                styledMap, 
                fontsForFiller
        );
    }

    private static PdfFormFiller.Watermark convertToFillerWatermark(PayloadModel.WatermarkConfig config) {
        if (config == null) return null;
        int wmFontSize = (config.fontSize != null && config.fontSize > 0) ? config.fontSize : 60;
        return new PdfFormFiller.Watermark(
            config.text, 
            config.image, 
            (config.opacity > 0) ? config.opacity : 0.5f,
            config.rotation,
            config.color,
            config.fontFamily,
            wmFontSize,
            (config.weight != null) ? config.weight : 400,
            config.pages != null ? config.pages : "all"
        );
    }

    /**
     * Converts a list of raw images into a single, watermarked PDF.
     * @param base64Images List of Base64 strings representing the images.
     * @param watermarkConfig Optional watermark configuration.
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String convertImagesToPdf(List<String> base64Images, 
                                     PayloadModel.WatermarkConfig watermarkConfig) throws Exception {
        return convertImagesToPdf(base64Images, watermarkConfig, null);
    }

    /**
     * Converts a list of raw images into a single, watermarked PDF with custom fields.
     * @param base64Images List of Base64 strings representing the images.
     * @param watermarkConfig Optional watermark configuration.
     * @param customFields Map of custom fields (like banners or highlights).
     * @return Resulting PDF as a base64 string.
     * @throws Exception If any error occurs.
     */
    public String convertImagesToPdf(List<String> base64Images, 
                                     PayloadModel.WatermarkConfig watermarkConfig,
                                     Map<String, PayloadModel.FieldAttribute> customFields) throws Exception {

        // 1. Convert WatermarkConfig
        PdfFormFiller.Watermark watermark = null;
        if (watermarkConfig != null) {
            watermark = new PdfFormFiller.Watermark(
                watermarkConfig.text, 
                watermarkConfig.image, 
                (watermarkConfig.opacity > 0) ? watermarkConfig.opacity : 0.5f,
                watermarkConfig.rotation,
                watermarkConfig.color,
                watermarkConfig.fontFamily,
                watermarkConfig.fontSize != null ? watermarkConfig.fontSize : 60,
                watermarkConfig.weight != null ? watermarkConfig.weight : 400,
                watermarkConfig.pages != null ? watermarkConfig.pages : "all"
            );
        }

        // 2. Resolve fonts
        Map<String, String> fontsForFiller = new HashMap<>();
        List<String> fontNames = fontManager.getAllFontNames();
        for (String name : fontNames) {
            byte[] data = fontManager.getFont(name);
            if (data != null) {
                fontsForFiller.put(name, Base64.getEncoder().encodeToString(data));
            }
        }

        // 3. Convert Custom Fields
        List<PdfFormFiller.CustomField> customList = new ArrayList<>();
        if (customFields != null) {
            for (Map.Entry<String, PayloadModel.FieldAttribute> entry : customFields.entrySet()) {
                customList.add(convertToCustomFieldNew(entry.getKey(), entry.getValue()));
            }
        }

        return PdfFormFiller.imagesToPdf(base64Images, watermark, customList, fontsForFiller);
    }

    private PdfFormFiller.CustomField convertToCustomFieldNew(String name, PayloadModel.FieldAttribute attr) {
        // Resolve type
        PdfFormFiller.CustomFieldType type = PdfFormFiller.CustomFieldType.TEXT;
        if ("checkbox".equalsIgnoreCase(attr.type)) type = PdfFormFiller.CustomFieldType.CHECKBOX;
        else if ("radio".equalsIgnoreCase(attr.type)) type = PdfFormFiller.CustomFieldType.RADIO;
        else if ("image".equalsIgnoreCase(attr.type)) type = PdfFormFiller.CustomFieldType.IMAGE;
        else if ("qr".equalsIgnoreCase(attr.type)) type = PdfFormFiller.CustomFieldType.QR;

        // Resolve position and page(s)
        float x = 0, y = 0, w = 0, h = 0;
        int page = 0;
        if (attr.position != null) {
            x = attr.position.getOrDefault("x", 0.0f);
            y = attr.position.getOrDefault("y", 0.0f);
            w = attr.position.getOrDefault("width", 0.0f);
            h = attr.position.getOrDefault("height", 0.0f);
            page = attr.position.getOrDefault("page", 0.0f).intValue();
        }

        // Override page if 'pages' property is present
        if ("all".equals(attr.pages)) {
            page = -1; // Marker for all pages
        } else if (attr.pages instanceof Number) {
            page = ((Number) attr.pages).intValue();
        } else if (attr.pages instanceof String) {
            try { page = Integer.parseInt((String) attr.pages); } catch (Exception e) {}
        }

        // Style and Alignment
        PdfFormFiller.TextAlignment alignment = PdfFormFiller.TextAlignment.LEFT;
        if (attr.alignment == PayloadModel.HorizontalAlignment.CENTER) alignment = PdfFormFiller.TextAlignment.CENTER;
        else if (attr.alignment == PayloadModel.HorizontalAlignment.RIGHT) alignment = PdfFormFiller.TextAlignment.RIGHT;

        PdfFormFiller.VerticalAlignment vAlignment = PdfFormFiller.VerticalAlignment.CENTER;
        if (attr.verticalAlignment == PayloadModel.VerticalAlignment.TOP) vAlignment = PdfFormFiller.VerticalAlignment.TOP;
        else if (attr.verticalAlignment == PayloadModel.VerticalAlignment.BOTTOM) vAlignment = PdfFormFiller.VerticalAlignment.BOTTOM;

        PdfFormFiller.TextStyle style = PdfFormFiller.TextStyle.NORMAL;
        if (Boolean.TRUE.equals(attr.bold) && Boolean.TRUE.equals(attr.italic)) style = PdfFormFiller.TextStyle.BOLD_ITALIC;
        else if (Boolean.TRUE.equals(attr.bold)) style = PdfFormFiller.TextStyle.BOLD;
        else if (Boolean.TRUE.equals(attr.italic)) style = PdfFormFiller.TextStyle.ITALIC;

        // Underline handling
        boolean underline = false;
        if (attr.underline instanceof Boolean) underline = (Boolean) attr.underline;
        else if (attr.underline instanceof String) underline = Boolean.parseBoolean((String) attr.underline);

        // Map values explicitly
        float fs = (attr.fontSize != null && attr.fontSize > 0) ? (float)attr.fontSize : 12.0f;
        String color = attr.color;
        String bgColor = attr.backgroundColor;
        Float opacity = attr.opacity;
        String padding = attr.padding;
        int weight = (attr.weight != null) ? attr.weight : 400;
        String uColor = attr.underlineColor;
        float uOffset = attr.underlineOffset != null ? attr.underlineOffset.floatValue() : 2.0f;
        Double uPadding = attr.underlinePadding;

        // Final 23-parameter constructor call
        String fnc = (attr.fontFamily != null) ? attr.fontFamily : "Helvetica";
        String strVal = (attr.value != null) ? attr.value.toString() : "";
        return new PdfFormFiller.CustomField(name, strVal, type, page, x, y, w, h, fs, "Helvetica", style, alignment, vAlignment, color, bgColor, opacity, padding, fnc, weight, underline, uColor, uOffset, uPadding);
    }

    /**
     * Extracts the field schema from a PDF template.
     * @param base64Template The PDF template as a base64 string.
     * @return A map containing the detected fields and their metadata.
     * @throws IOException If the PDF cannot be loaded.
     */
    public Map<String, Object> getSchema(String base64Template) throws IOException {
        byte[] pdfBytes = PdfFormFiller.robustDecode(base64Template);
        if (pdfBytes == null) throw new IOException("Failed to decode template");
        return PdfSchemaExtractor.extractSchema(pdfBytes);
    }

    /**
     * Registers a new font from a base64 string or URL.
     * @param fontName The name of the font (without extension).
     * @param base64OrUrl The font file data as a base64 string or a URL.
     */
    public void registerFont(String fontName, String base64OrUrl) {
        byte[] fontBytes = PdfFormFiller.robustDecode(base64OrUrl);
        if (fontBytes != null) {
            fontManager.saveFont(fontName, fontBytes);
        }
    }

    /**
     * Returns the underlying FontManager for direct management.
     * @return The FontManager instance.
     */
    public FontManager getFontManager() {
        return fontManager;
    }
}
