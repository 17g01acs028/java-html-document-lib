package org.example;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.util.Matrix;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/html-certificates")
public class HtmlCertificateController {

    @PostMapping(value = "/generate", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> generate(@RequestBody HtmlCertificateRequest request) throws Exception {
        validateTemplateRequest(request);
        try (PDDocument document = new PDDocument()) {
            List<HtmlPage> pages = request.pages != null && !request.pages.isEmpty()
                    ? request.pages
                    : List.of(new HtmlPage("Page 1", null, request.elements));

            for (HtmlPage pageSpec : pages) {
                PDPage page = new PDPage(pageRectangle(request));
                document.addPage(page);

                float pageWidth = page.getMediaBox().getWidth();
                float pageHeight = page.getMediaBox().getHeight();

                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    drawPageColor(content, pageSpec == null ? null : pageSpec.backgroundColor, pageWidth, pageHeight);
                    drawBackground(document, content, resolveBackgroundDataUrl(request, pageSpec), pageWidth, pageHeight);
                    List<HtmlElement> elements = elementsForPage(request, pageSpec);
                    if (elements != null) {
                        elements.stream()
                                .sorted((a, b) -> Integer.compare(elementZIndex(a), elementZIndex(b)))
                                .forEach(element -> {
                                    try {
                                        drawElement(document, content, element, request, pageWidth, pageHeight);
                                    } catch (Exception e) {
                                        throw new RuntimeException(e);
                                    }
                                });
                    }
                }
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            String filename = request.name == null || request.name.isBlank() ? "certificate.pdf" : request.name.replaceAll("[^a-zA-Z0-9._-]+", "_") + ".pdf";
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(out.toByteArray());
        }
    }

    @PostMapping(value = "/rendered-pdf", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> renderedPdf(@RequestBody RenderedPdfRequest request) throws Exception {
        if (request == null || request.imageDataUrl == null || request.imageDataUrl.isBlank()) {
            throw new IllegalArgumentException("imageDataUrl is required. Send a PNG/JPEG data URL generated from the editor preview.");
        }
        try (PDDocument document = new PDDocument()) {
            byte[] bytes = decodeDataUrl(request.imageDataUrl);
            PDImageXObject image = PDImageXObject.createFromByteArray(document, bytes, "rendered-certificate");
            PDPage page = new PDPage(pageRectangleForRatio((double) image.getWidth() / image.getHeight()));
            document.addPage(page);

            float pageWidth = page.getMediaBox().getWidth();
            float pageHeight = page.getMediaBox().getHeight();
            if (bytes.length > 0) {
                try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                    float bleed = 1.5f;
                    content.drawImage(image, -bleed, -bleed, pageWidth + (bleed * 2), pageHeight + (bleed * 2));
                }
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            document.save(out);
            String filename = request.name == null || request.name.isBlank() ? "certificate.pdf" : request.name.replaceAll("[^a-zA-Z0-9._-]+", "_") + ".pdf";
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .contentType(MediaType.APPLICATION_PDF)
                    .body(out.toByteArray());
        }
    }

    @PostMapping(value = "/resolve-image", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<ImageResolveResponse> resolveImage(@RequestBody ImageResolveRequest request) {
        if (request == null || request.source == null || request.source.isBlank()) {
            throw new IllegalArgumentException("source is required. Send an image URL, raw base64, or data:image/...;base64,...");
        }
        String source = request.source.trim();
        if (source.startsWith("data:image/")) {
            return ResponseEntity.ok(new ImageResolveResponse(source));
        }
        byte[] bytes = decodeDataUrl(source);
        String mime = guessImageMime(bytes, source);
        return ResponseEntity.ok(new ImageResolveResponse("data:" + mime + ";base64," + Base64.getEncoder().encodeToString(bytes)));
    }

    private void drawBackground(PDDocument document, PDPageContentStream content, String dataUrl, float pageWidth, float pageHeight) throws Exception {
        byte[] bytes = decodeDataUrl(dataUrl);
        if (bytes.length == 0) return;
        PDImageXObject image = PDImageXObject.createFromByteArray(document, bytes, "background");
        content.drawImage(image, 0, 0, pageWidth, pageHeight);
    }

    private void drawPageColor(PDPageContentStream content, String color, float pageWidth, float pageHeight) throws Exception {
        Color fill = parseColor(color, Color.WHITE);
        content.setNonStrokingColor(fill);
        content.addRect(0, 0, pageWidth, pageHeight);
        content.fill();
    }

    private void drawElement(PDDocument document, PDPageContentStream content, HtmlElement element, HtmlCertificateRequest request, float pageWidth, float pageHeight) throws Exception {
        float x = (float) elementX(element) * pageWidth;
        float width = (float) elementWidth(element) * pageWidth;
        float height = (float) elementHeight(element) * pageHeight;
        float y = pageHeight - ((float) elementY(element) * pageHeight) - height;
        String kind = elementKind(element);

        content.saveGraphicsState();
        try {
            applyElementGraphicsState(content, element, x, y, width, height);
            if ("rect".equals(kind) || "line".equals(kind)) {
                drawRectangle(content, element, x, y, width, height);
                return;
            }

            if ("ellipse".equals(kind)) {
                drawEllipse(content, element, x, y, width, height);
                return;
            }

            if ("triangle".equals(kind)) {
                drawTriangle(content, element, x, y, width, height);
                return;
            }

            if ("image".equals(kind) || "image-placeholder".equals(kind)) {
                drawRectangle(content, element, x, y, width, height);
                byte[] bytes = decodeDataUrl(resolveImageDataUrl(request, element));
                if (bytes.length > 0) {
                    PDImageXObject image = PDImageXObject.createFromByteArray(document, bytes, "element-image");
                    content.drawImage(image, x, y, width, height);
                }
                return;
            }

            drawRectangle(content, element, x, y, width, height);
            drawText(content, element, htmlToText(replaceVariables(elementText(element), request.values)), x, y, width, height);
        } finally {
            content.restoreGraphicsState();
        }
    }

    private void applyElementGraphicsState(PDPageContentStream content, HtmlElement element, float x, float y, float width, float height) throws Exception {
        double opacity = elementOpacity(element);
        if (opacity < 1) {
            PDExtendedGraphicsState state = new PDExtendedGraphicsState();
            state.setNonStrokingAlphaConstant((float) opacity);
            state.setStrokingAlphaConstant((float) opacity);
            content.setGraphicsStateParameters(state);
        }
        double rotation = elementRotation(element);
        if (rotation != 0) {
            float centerX = x + width / 2f;
            float centerY = y + height / 2f;
            content.transform(Matrix.getTranslateInstance(centerX, centerY));
            content.transform(Matrix.getRotateInstance(Math.toRadians(rotation), 0, 0));
            content.transform(Matrix.getTranslateInstance(-centerX, -centerY));
        }
    }

    private String resolveBackgroundDataUrl(HtmlCertificateRequest request, HtmlPage pageSpec) {
        if (pageSpec != null && pageSpec.backgroundDataUrl != null && !pageSpec.backgroundDataUrl.isBlank()) return pageSpec.backgroundDataUrl;
        if (pageSpec != null && pageSpec.background != null && request.assets != null && request.assets.backgrounds != null) {
            String dataUrl = request.assets.backgrounds.get(pageSpec.background);
            if (dataUrl != null) return dataUrl;
        }
        if (pageSpec != null && pageSpec.backgroundRef != null && request.assets != null && request.assets.backgrounds != null) {
            String dataUrl = request.assets.backgrounds.get(pageSpec.backgroundRef);
            if (dataUrl != null) return dataUrl;
        }
        if (request.backgroundDataUrl != null) return request.backgroundDataUrl;
        if (request.assets != null && request.assets.backgrounds != null && !request.assets.backgrounds.isEmpty()) {
            return request.assets.backgrounds.values().iterator().next();
        }
        return "";
    }

    private String resolveImageDataUrl(HtmlCertificateRequest request, HtmlElement element) {
        String kind = elementKind(element);
        String variable = imageVariable(element);
        if ("image-placeholder".equals(kind)) {
            if (variable == null || variable.isBlank()) {
                throw new IllegalArgumentException("An image-placeholder item is missing variable. Set variable to the key that will contain the image URL or base64 image.");
            }
            if (request.values == null || !request.values.containsKey(variable) || request.values.get(variable) == null || request.values.get(variable).isBlank()) {
                throw new IllegalArgumentException("Missing image value for image placeholder '" + variable + "'. Add values." + variable + " as an image URL, raw base64, or data:image/png;base64,...");
            }
            return request.values.get(variable);
        }
        if (element.imageDataUrl != null && !element.imageDataUrl.isBlank()) return element.imageDataUrl;
        String imageRef = firstNonBlank(element.imageRef, element.image);
        if (imageRef != null && request.assets != null && request.assets.images != null) {
            return request.assets.images.getOrDefault(imageRef, "");
        }
        return "";
    }

    private void drawRectangle(PDPageContentStream content, HtmlElement element, float x, float y, float width, float height) throws Exception {
        Color fill = parseColor(elementFill(element), null);
        if (fill != null) {
            content.setNonStrokingColor(fill);
            content.addRect(x, y, width, height);
            content.fill();
        }

        double borderWidth = elementBorderWidth(element);
        if (borderWidth > 0) {
            content.setStrokingColor(parseColor(elementBorderColor(element), Color.BLACK));
            content.setLineWidth((float) borderWidth);
            content.addRect(x, y, width, height);
            content.stroke();
        }
    }

    private void drawEllipse(PDPageContentStream content, HtmlElement element, float x, float y, float width, float height) throws Exception {
        float k = 0.5522848f;
        float rx = width / 2f;
        float ry = height / 2f;
        float cx = x + rx;
        float cy = y + ry;
        content.moveTo(cx + rx, cy);
        content.curveTo(cx + rx, cy + k * ry, cx + k * rx, cy + ry, cx, cy + ry);
        content.curveTo(cx - k * rx, cy + ry, cx - rx, cy + k * ry, cx - rx, cy);
        content.curveTo(cx - rx, cy - k * ry, cx - k * rx, cy - ry, cx, cy - ry);
        content.curveTo(cx + k * rx, cy - ry, cx + rx, cy - k * ry, cx + rx, cy);
        content.closePath();
        fillAndStrokeShape(content, element);
    }

    private void drawTriangle(PDPageContentStream content, HtmlElement element, float x, float y, float width, float height) throws Exception {
        content.moveTo(x + width / 2f, y + height);
        content.lineTo(x + width, y);
        content.lineTo(x, y);
        content.closePath();
        fillAndStrokeShape(content, element);
    }

    private void fillAndStrokeShape(PDPageContentStream content, HtmlElement element) throws Exception {
        Color fill = parseColor(elementFill(element), null);
        double borderWidth = elementBorderWidth(element);
        if (fill != null && borderWidth > 0) {
            content.setNonStrokingColor(fill);
            content.setStrokingColor(parseColor(elementBorderColor(element), Color.BLACK));
            content.setLineWidth((float) borderWidth);
            content.fillAndStroke();
        } else if (fill != null) {
            content.setNonStrokingColor(fill);
            content.fill();
        } else if (borderWidth > 0) {
            content.setStrokingColor(parseColor(elementBorderColor(element), Color.BLACK));
            content.setLineWidth((float) borderWidth);
            content.stroke();
        } else {
            content.appendRawCommands("n\n");
        }
    }

    private void drawText(PDPageContentStream content, HtmlElement element, String text, float x, float y, float width, float height) throws Exception {
        float fontSize = elementFontSize(element) > 0 ? (float) elementFontSize(element) : 14f;
        var font = resolveFont(elementFontFamily(element));
        List<String> lines = wrapText(text, fontSize, width, font);
        float lineHeight = elementLineHeight(element) > 0 ? (float) elementLineHeight(element) : 1.2f;
        float leading = fontSize * lineHeight;
        while (fontSize > 5 && lines.size() * leading > height) {
            fontSize -= 0.5f;
            leading = fontSize * lineHeight;
            lines = wrapText(text, fontSize, width, font);
        }

        content.beginText();
        content.setNonStrokingColor(parseColor(elementColor(element), Color.BLACK));
        content.setFont(font, fontSize);
        float textHeight = lines.size() * leading;
        float startY;
        String verticalAlign = elementVerticalAlign(element);
        if ("middle".equalsIgnoreCase(verticalAlign) || "center".equalsIgnoreCase(verticalAlign)) {
            startY = y + height - ((height - textHeight) / 2f) - fontSize;
        } else if ("bottom".equalsIgnoreCase(verticalAlign)) {
            startY = y + textHeight - fontSize;
        } else {
            startY = y + height - fontSize;
        }
        String textAlign = elementTextAlign(element);
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            float lineWidth = font.getStringWidth(line) / 1000f * fontSize;
            float lineX = x;
            if ("center".equalsIgnoreCase(textAlign)) {
                lineX = x + (width - lineWidth) / 2f;
            } else if ("right".equalsIgnoreCase(textAlign)) {
                lineX = x + width - lineWidth;
            }
            content.newLineAtOffset(i == 0 ? lineX : lineX - x, i == 0 ? startY : -leading);
            content.showText(line);
            x = lineX;
        }
        content.endText();
    }

    private List<String> wrapText(String text, float fontSize, float width, org.apache.pdfbox.pdmodel.font.PDFont font) throws Exception {
        List<String> lines = new ArrayList<>();
        for (String paragraph : text.split("\\n", -1)) {
            StringBuilder line = new StringBuilder();
            for (String word : paragraph.split("\\s+")) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                if (!line.isEmpty() && font.getStringWidth(candidate) / 1000f * fontSize > width) {
                    lines.add(line.toString());
                    line.setLength(0);
                    line.append(word);
                } else {
                    line.setLength(0);
                    line.append(candidate);
                }
            }
            lines.add(line.toString());
        }
        return lines;
    }

    private String replaceVariables(String template, Map<String, String> values) {
        if (template == null) return "";
        String result = template;
        if (values != null) {
            for (Map.Entry<String, String> entry : values.entrySet()) {
                result = result.replaceAll("\\{\\{\\s*" + java.util.regex.Pattern.quote(entry.getKey()) + "\\s*}}", java.util.regex.Matcher.quoteReplacement(entry.getValue() == null ? "" : entry.getValue()));
            }
        }
        return applyCaseTransforms(result);
    }

    private String applyCaseTransforms(String html) {
        if (html == null || !html.contains("data-transform")) return html;
        java.util.regex.Pattern pattern = java.util.regex.Pattern.compile("<span[^>]*data-transform=[\"'](upper|lower|title|sentence)[\"'][^>]*>(.*?)</span>", java.util.regex.Pattern.CASE_INSENSITIVE | java.util.regex.Pattern.DOTALL);
        java.util.regex.Matcher matcher = pattern.matcher(html);
        StringBuffer out = new StringBuffer();
        while (matcher.find()) {
            String transform = matcher.group(1).toLowerCase();
            String body = matcher.group(2);
            matcher.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(transformText(body, transform)));
        }
        matcher.appendTail(out);
        return out.toString();
    }

    private String transformText(String value, String transform) {
        String text = value == null ? "" : value;
        if ("upper".equals(transform)) return text.toUpperCase();
        if ("lower".equals(transform)) return text.toLowerCase();
        if ("title".equals(transform)) {
            String[] words = text.toLowerCase().split("(?<=\\s)|(?=\\s)");
            StringBuilder builder = new StringBuilder();
            for (String word : words) {
                if (word.isBlank()) builder.append(word);
                else builder.append(word.substring(0, 1).toUpperCase()).append(word.substring(1));
            }
            return builder.toString();
        }
        if ("sentence".equals(transform)) {
            String lower = text.toLowerCase();
            StringBuilder builder = new StringBuilder(lower);
            boolean capitalize = true;
            for (int i = 0; i < builder.length(); i++) {
                char c = builder.charAt(i);
                if (capitalize && Character.isLetterOrDigit(c)) {
                    builder.setCharAt(i, Character.toUpperCase(c));
                    capitalize = false;
                } else if (c == '.' || c == '!' || c == '?') {
                    capitalize = true;
                }
            }
            return builder.toString();
        }
        return text;
    }

    private String htmlToText(String html) {
        if (html == null) return "";
        return html
                .replaceAll("(?i)<br\\s*/?>", "\n")
                .replaceAll("(?i)</div>|</p>", "\n")
                .replaceAll("<[^>]+>", "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&nbsp;", " ")
                .replace("&#039;", "'");
    }

    private PDType1Font resolveFont(String fontFamily) {
        String name = fontFamily == null ? "" : fontFamily.toLowerCase();
        if (name.contains("times") || name.contains("playfair") || name.contains("georgia")) return PDType1Font.TIMES_ROMAN;
        if (name.contains("courier")) return PDType1Font.COURIER;
        return PDType1Font.HELVETICA;
    }

    private Color parseColor(String value, Color fallback) {
        if (value == null || value.isBlank() || "transparent".equalsIgnoreCase(value)) return fallback;
        try {
            if (value.startsWith("#")) return Color.decode(value);
            if (value.startsWith("rgb")) {
                String[] parts = value.replaceAll("[^0-9,]", "").split(",");
                if (parts.length >= 3) return new Color(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]), Integer.parseInt(parts[2]));
            }
        } catch (Exception ignored) {
        }
        return fallback;
    }

    private byte[] decodeDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) return new byte[0];
        String value = dataUrl.trim();
        if (value.startsWith("http://") || value.startsWith("https://")) {
            try {
                HttpRequest request = HttpRequest.newBuilder(URI.create(value)).GET().build();
                HttpResponse<byte[]> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofByteArray());
                if (response.statusCode() < 200 || response.statusCode() >= 300) {
                    throw new IllegalArgumentException("Image URL returned HTTP " + response.statusCode() + ": " + value);
                }
                return response.body();
            } catch (Exception e) {
                throw new IllegalArgumentException("Could not fetch image URL '" + value + "'. Provide a reachable URL or use base64 data instead.", e);
            }
        }
        String payload = value.contains(",") ? value.substring(value.indexOf(',') + 1) : value;
        payload = payload.replaceAll("\\s+", "");
        try {
            return Base64.getDecoder().decode(payload.getBytes(StandardCharsets.UTF_8));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid image data. Use a valid image URL, raw base64, or data URL such as data:image/png;base64,...", e);
        }
    }

    private String guessImageMime(byte[] bytes, String source) {
        String lower = source == null ? "" : source.toLowerCase();
        if (lower.contains(".jpg") || lower.contains(".jpeg")) return "image/jpeg";
        if (lower.contains(".gif")) return "image/gif";
        if (lower.contains(".webp")) return "image/webp";
        if (bytes.length >= 4 && bytes[0] == (byte) 0xff && bytes[1] == (byte) 0xd8) return "image/jpeg";
        if (bytes.length >= 8 && bytes[0] == (byte) 0x89 && bytes[1] == 0x50 && bytes[2] == 0x4e && bytes[3] == 0x47) return "image/png";
        if (bytes.length >= 6 && bytes[0] == 'G' && bytes[1] == 'I' && bytes[2] == 'F') return "image/gif";
        if (bytes.length >= 12 && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F') return "image/webp";
        return "image/png";
    }

    private List<HtmlElement> elementsForPage(HtmlCertificateRequest request, HtmlPage page) {
        if (page != null && page.items != null) return page.items;
        if (page != null && page.elements != null) return page.elements;
        return request.elements;
    }

    private PDRectangle pageRectangle(HtmlCertificateRequest request) {
        double width = request.size != null && request.size.width > 0 ? request.size.width : request.width;
        double height = request.size != null && request.size.height > 0 ? request.size.height : request.height;
        double ratio = width > 0 && height > 0 ? width / height : PDRectangle.A4.getHeight() / PDRectangle.A4.getWidth();
        return pageRectangleForRatio(ratio);
    }

    private PDRectangle pageRectangleForRatio(double ratio) {
        if (!Double.isFinite(ratio) || ratio <= 0) ratio = PDRectangle.A4.getHeight() / PDRectangle.A4.getWidth();
        if (ratio >= 1) {
            float width = PDRectangle.A4.getHeight();
            return new PDRectangle(width, (float) (width / ratio));
        }
        float height = PDRectangle.A4.getHeight();
        return new PDRectangle((float) (height * ratio), height);
    }

    private String elementKind(HtmlElement element) {
        String kind = firstNonBlank(element.kind, element.type);
        if ("rectangle".equalsIgnoreCase(kind)) return "rect";
        return kind == null ? "text" : kind;
    }

    private String elementText(HtmlElement element) {
        return firstNonBlank(element.template, element.text);
    }

    private String imageVariable(HtmlElement element) {
        return firstNonBlank(element.imageVariable, element.variable);
    }

    private int elementZIndex(HtmlElement element) {
        return element.zIndex != 0 ? element.zIndex : element.z;
    }

    private double elementX(HtmlElement element) {
        return element.box != null ? element.box.x : element.x;
    }

    private double elementY(HtmlElement element) {
        return element.box != null ? element.box.y : element.y;
    }

    private double elementWidth(HtmlElement element) {
        if (element.box != null) return element.box.w > 0 ? element.box.w : element.box.width;
        return element.width;
    }

    private double elementHeight(HtmlElement element) {
        if (element.box != null) return element.box.h > 0 ? element.box.h : element.box.height;
        return element.height;
    }

    private String elementFontFamily(HtmlElement element) {
        return firstNonBlank(element.fontFamily, element.style == null ? null : element.style.font);
    }

    private double elementFontSize(HtmlElement element) {
        return element.fontSize > 0 ? element.fontSize : element.style == null ? 0 : element.style.size;
    }

    private double elementLineHeight(HtmlElement element) {
        return element.lineHeight > 0 ? element.lineHeight : element.style == null ? 0 : element.style.line;
    }

    private String elementColor(HtmlElement element) {
        return firstNonBlank(element.color, element.style == null ? null : element.style.color);
    }

    private String elementFill(HtmlElement element) {
        if (element.style != null) {
            String fill = firstNonBlank(element.style.fill, element.style.backgroundColor);
            if (fill != null) return fill;
        }
        return element.backgroundColor;
    }

    private String elementBorderColor(HtmlElement element) {
        if (element.style != null) {
            String color = firstNonBlank(element.style.outlineColor, element.style.borderColor);
            if (color != null) return color;
        }
        return element.borderColor;
    }

    private double elementBorderWidth(HtmlElement element) {
        if (element.style != null) {
            if (Boolean.FALSE.equals(element.style.outline)) return 0;
            if (element.style.outlineWidth > 0) return element.style.outlineWidth;
            if (element.style.borderWidth > 0) return element.style.borderWidth;
        }
        return element.borderWidth;
    }

    private String elementTextAlign(HtmlElement element) {
        if (element.style != null) {
            String align = firstNonBlank(element.style.align, element.style.textAlign);
            if (align != null) return align;
        }
        return element.textAlign;
    }

    private String elementVerticalAlign(HtmlElement element) {
        if (element.style != null) {
            String align = firstNonBlank(element.style.valign, element.style.verticalAlign);
            if (align != null) return align;
        }
        return element.verticalAlign;
    }

    private double elementRotation(HtmlElement element) {
        if (element.style != null && element.style.rotation != 0) return element.style.rotation;
        return element.rotation;
    }

    private double elementOpacity(HtmlElement element) {
        Double opacity = element.style != null ? element.style.opacity : null;
        if (opacity == null) opacity = element.opacity;
        if (opacity == null) return 1;
        return Math.max(0, Math.min(1, opacity));
    }

    private String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) return value;
        }
        return null;
    }

    private void validateTemplateRequest(HtmlCertificateRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("Request body is required. Send the exported template JSON plus a values object.");
        }
        boolean hasSinglePageElements = request.elements != null && !request.elements.isEmpty();
        boolean hasPages = request.pages != null && !request.pages.isEmpty();
        if (!hasSinglePageElements && !hasPages) {
            throw new IllegalArgumentException("No template pages or items found. Add pages[].items, top-level elements, or export a fresh template from the editor.");
        }
        if (hasPages) {
            for (int i = 0; i < request.pages.size(); i++) {
                HtmlPage page = request.pages.get(i);
                if (page == null) {
                    throw new IllegalArgumentException("Page " + (i + 1) + " is empty. Provide a page object with a name, background, and optional items.");
                }
            }
        }
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleBadJson(HttpMessageNotReadableException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError("INVALID_JSON", "The request body is not valid JSON or does not match the template schema.", "Export a fresh Template JSON from the editor and send it with Content-Type: application/json. Check for missing commas, invalid base64 strings, or wrong field types."));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> handleBadRequest(IllegalArgumentException ex) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError("BAD_TEMPLATE_REQUEST", ex.getMessage(), "Compare your payload with docs/HTML_CERTIFICATE_API.md. Use pages[].items for layout, assets.backgrounds for backgrounds, and values.<variable> for text or image placeholders."));
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ApiError> handleRuntime(RuntimeException ex) {
        Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
        return ResponseEntity.status(HttpStatus.BAD_REQUEST)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new ApiError("GENERATION_FAILED", cause.getMessage(), "Check that every image/background is a supported base64 data URL and every placeholder has a value when required."));
    }

    public static class HtmlCertificateRequest {
        public String name;
        public int width;
        public int height;
        public HtmlSize size;
        public String backgroundDataUrl;
        public Map<String, String> values;
        public Map<String, Object> variables;
        public List<HtmlElement> elements;
        public List<HtmlPage> pages;
        public HtmlAssets assets;
    }

    public static class RenderedPdfRequest {
        public String name;
        public String imageDataUrl;
    }

    public static class ImageResolveRequest {
        public String source;
    }

    public static class ImageResolveResponse {
        public String dataUrl;

        public ImageResolveResponse(String dataUrl) {
            this.dataUrl = dataUrl;
        }
    }

    public static class HtmlElement {
        public String kind;
        public String type;
        public String template;
        public String text;
        public String imageDataUrl;
        public String imageRef;
        public String image;
        public String imageVariable;
        public String variable;
        public double x;
        public double y;
        public double width;
        public double height;
        public int zIndex;
        public int z;
        public HtmlBox box;
        public HtmlStyle style;
        public String fontFamily;
        public double fontSize;
        public double lineHeight;
        public String color;
        public String backgroundColor;
        public String borderColor;
        public double borderWidth;
        public String textAlign;
        public String verticalAlign;
        public double rotation;
        public Double opacity;
    }

    public static class HtmlPage {
        public String name;
        public String background;
        public String backgroundRef;
        public String backgroundDataUrl;
        public String backgroundColor;
        public List<HtmlElement> elements;
        public List<HtmlElement> items;

        public HtmlPage() {
        }

        public HtmlPage(String name, String backgroundRef, List<HtmlElement> elements) {
            this.name = name;
            this.backgroundRef = backgroundRef;
            this.elements = elements;
        }
    }

    public static class HtmlBox {
        public double x;
        public double y;
        public double w;
        public double h;
        public double width;
        public double height;
    }

    public static class HtmlSize {
        public double width;
        public double height;
        public String unit;
    }

    public static class HtmlStyle {
        public String font;
        public double size;
        public double line;
        public String color;
        public String fill;
        public String backgroundColor;
        public Boolean outline;
        public String outlineColor;
        public double outlineWidth;
        public String borderColor;
        public double borderWidth;
        public String align;
        public String textAlign;
        public String valign;
        public String verticalAlign;
        public double rotation;
        public Double opacity;
        public double radius;
    }

    public static class HtmlAssets {
        public Map<String, String> backgrounds;
        public Map<String, String> images;
    }

    public static class ApiError {
        public String code;
        public String message;
        public String solution;

        public ApiError(String code, String message, String solution) {
            this.code = code;
            this.message = message;
            this.solution = solution;
        }
    }
}
