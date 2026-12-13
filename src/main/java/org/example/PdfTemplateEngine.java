package org.example;

import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDTerminalField;
import org.apache.pdfbox.pdmodel.interactive.form.PDPushButton;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;

@Component
public class PdfTemplateEngine {

    public String createAcroTemplate(String base64Template, List<TemplateFieldModel> fields) throws Exception {
        byte[] templateBytes = PdfFormFiller.robustDecode(base64Template);
        if (templateBytes == null) throw new IllegalArgumentException("Invalid template PDF");

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(templateBytes))) {
            PDAcroForm acroForm = document.getDocumentCatalog().getAcroForm();
            if (acroForm == null) {
                acroForm = new PDAcroForm(document);
                document.getDocumentCatalog().setAcroForm(acroForm);
            }
            ensureDefaultResources(acroForm);

            if (fields != null) {
                for (TemplateFieldModel field : fields) {
                    if (!isValid(field, document.getNumberOfPages())) continue;
                    if ("cover".equalsIgnoreCase(field.getType())) continue;
                    PDPage page = document.getPage(field.getPage());
                    if (Boolean.TRUE.equals(field.getCoverOriginal())) {
                        coverOriginalContent(document, page, field);
                    }
                    addField(document, acroForm, page, field);
                }
            }

            acroForm.setNeedAppearances(true);
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                document.save(out);
                return Base64.getEncoder().encodeToString(out.toByteArray());
            }
        }
    }

    private void ensureDefaultResources(PDAcroForm acroForm) {
        PDResources resources = acroForm.getDefaultResources();
        if (resources == null) {
            resources = new PDResources();
            acroForm.setDefaultResources(resources);
        }
        try {
            if (resources.getFont(COSName.getPDFName("Helv")) == null) {
                resources.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA);
            }
        } catch (Exception e) {
            resources.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA);
        }
        acroForm.setDefaultAppearance("/Helv 10 Tf 0 g");
    }

    private void addField(PDDocument document, PDAcroForm acroForm, PDPage page, TemplateFieldModel model) throws Exception {
        String key = normalizeKey(model.getKey());
        if (key.isBlank()) return;
        if (acroForm.getField(key) != null) return;

        String type = model.getType() == null ? "text" : model.getType().toLowerCase();
        PDTerminalField field;
        if ("image".equals(type) || "logo".equals(type)) {
            PDPushButton button = new PDPushButton(acroForm);
            button.setPartialName(key);
            field = button;
        } else {
            PDTextField text = new PDTextField(acroForm);
            text.setPartialName(key);
            if ("paragraph".equals(type)) text.setMultiline(true);
            int fontSize = model.getFontSize() != null && model.getFontSize() > 0 ? model.getFontSize() : 10;
            text.setDefaultAppearance("/Helv " + fontSize + " Tf 0 g");
            field = text;
        }

        PDAnnotationWidget widget = new PDAnnotationWidget();
        widget.setRectangle(rectangle(model));
        widget.setPage(page);
        widget.setPrinted(true);
        widget.setParent(field);
        field.setWidgets(List.of(widget));
        page.getAnnotations().add(widget);
        acroForm.getFields().add(field);
    }

    private void coverOriginalContent(PDDocument document, PDPage page, TemplateFieldModel field) throws Exception {
        Color color = parseColor(field.getBackgroundColor());
        try (PDPageContentStream stream = new PDPageContentStream(document, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            stream.setNonStrokingColor(color);
            stream.addRect(field.getX(), field.getY(), field.getWidth(), field.getHeight());
            stream.fill();
        }
    }

    private boolean isValid(TemplateFieldModel field, int pageCount) {
        return field != null
                && field.getKey() != null
                && !field.getKey().isBlank()
                && field.getPage() >= 0
                && field.getPage() < pageCount
                && field.getWidth() > 0
                && field.getHeight() > 0;
    }

    private PDRectangle rectangle(TemplateFieldModel field) {
        PDRectangle rectangle = new PDRectangle();
        rectangle.setLowerLeftX(field.getX());
        rectangle.setLowerLeftY(field.getY());
        rectangle.setUpperRightX(field.getX() + field.getWidth());
        rectangle.setUpperRightY(field.getY() + field.getHeight());
        return rectangle;
    }

    private String normalizeKey(String key) {
        if (key == null) return "";
        return key.trim().replaceAll("\\s+", "_").replaceAll("[^a-zA-Z0-9_.-]", "");
    }

    private Color parseColor(String value) {
        if (value == null || value.isBlank()) return Color.WHITE;
        String color = value.trim();
        if (color.startsWith("#")) color = color.substring(1);
        try {
            if (color.length() == 3) {
                color = "" + color.charAt(0) + color.charAt(0)
                        + color.charAt(1) + color.charAt(1)
                        + color.charAt(2) + color.charAt(2);
            }
            return new Color(Integer.parseInt(color, 16));
        } catch (Exception e) {
            return Color.WHITE;
        }
    }
}
