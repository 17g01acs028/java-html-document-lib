package org.example;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotation;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.interactive.form.*;
import org.apache.batik.transcoder.image.PNGTranscoder;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.*;
import java.util.zip.GZIPInputStream;
import java.awt.Color;

public class PdfFormFiller {

    public enum TextAlignment { LEFT, CENTER, RIGHT }
    public enum VerticalAlignment { TOP, CENTER, BOTTOM }
    public enum TextStyle { NORMAL, BOLD, ITALIC, BOLD_ITALIC }
    public enum CustomFieldType { TEXT, CHECKBOX, RADIO, IMAGE, QR }

    public static class CustomField {
        private final String name;
        private final String value;
        private final CustomFieldType type;
        private final int page;
        private final float x;
        private final float y;
        private final float width;
        private final float height;
        private final float fontSize;
        private final String fontName;
        private final TextStyle style;
        private final TextAlignment alignment;
        private final VerticalAlignment verticalAlignment;
        private final String color;
        private final String backgroundColor;
        private final Float opacity;
        private final String padding;
        private final String fontNameCustom;
        private final int weight;
        private final boolean underline;
        private final String underlineColor;
        private final float underlineOffset;
        private final Double underlinePadding;

        public CustomField(String name, String value, CustomFieldType type, int page, float x, float y, float width, float height, float fontSize, String fontName, TextStyle style, TextAlignment alignment, VerticalAlignment verticalAlignment, String color, String backgroundColor, Float opacity, String padding, String fontNameCustom, int weight, boolean underline, String underlineColor, float underlineOffset, Double underlinePadding) {
            this.name = name;
            this.value = value;
            this.type = type;
            this.page = page;
            this.x = x;
            this.y = y;
            this.width = width;
            this.height = height;
            this.fontSize = fontSize;
            this.fontName = fontName;
            this.style = style;
            this.alignment = alignment;
            this.verticalAlignment = verticalAlignment;
            this.color = color;
            this.backgroundColor = backgroundColor;
            this.opacity = opacity;
            this.padding = padding;
            this.fontNameCustom = fontNameCustom;
            this.weight = weight;
            this.underline = underline;
            this.underlineColor = underlineColor;
            this.underlineOffset = underlineOffset;
            this.underlinePadding = underlinePadding;
        }

        public String getName() { return name; }
        public String getValue() { return value; }
        public CustomFieldType getType() { return type; }
        public int getPage() { return page; }
        public float getX() { return x; }
        public float getY() { return y; }
        public float getWidth() { return width; }
        public float getHeight() { return height; }
        public float getFontSize() { return fontSize; }
        public String getFontName() { return fontName; }
        public TextStyle getStyle() { return style; }
        public TextAlignment getAlignment() { return alignment; }
        public VerticalAlignment getVerticalAlignment() { return verticalAlignment; }
        public String getColor() { return color; }
        public String getBackgroundColor() { return backgroundColor; }
        public Float getOpacity() { return opacity; }
        public String getPadding() { return padding; }
        public String getFontNameCustom() { return fontNameCustom; }
        public int getWeight() { return weight; }
        public boolean isUnderline() { return underline; }
        public String getUnderlineColor() { return underlineColor; }
        public float getUnderlineOffset() { return underlineOffset; }
        public Double getUnderlinePadding() { return underlinePadding; }
    }

    public static class Watermark {
        private final String text;
        private final String base64Image;
        private final float opacity;
        private final float rotation;
        private final String color;
        private final String fontNameCustom;
        private final int weight;
        private final int fontSize;
        private final Object pages; // "all" or List<Integer>

        public Watermark(String text, String base64Image, float opacity, float rotation, String color, String fontNameCustom, int fontSize, int weight, Object pages) {
            this.text = text;
            this.base64Image = base64Image;
            this.opacity = opacity;
            this.rotation = rotation;
            this.color = color;
            this.fontNameCustom = fontNameCustom;
            this.fontSize = fontSize;
            this.weight = weight;
            this.pages = pages;
        }

        public Watermark(String text, String base64Image, float opacity, float rotation, String color, String fontNameCustom, int fontSize, int weight) {
            this(text, base64Image, opacity, rotation, color, fontNameCustom, fontSize, weight, "all");
        }

        public String getText() { return text; }
        public String getBase64Image() { return base64Image; }
        public float getOpacity() { return opacity; }
        public float getRotation() { return rotation; }
        public String getColor() { return color; }
        public String getFontNameCustom() { return fontNameCustom; }
        public int getFontSize() { return fontSize; }
        public int getWeight() { return weight; }
        public Object getPages() { return pages; }
    }

    public static String imagesToPdf(List<String> images, Watermark wm, List<CustomField> customFields, Map<String, String> fontsForFiller) throws Exception {
        try (PDDocument doc = new PDDocument()) {
            for (String base64Image : images) {
                byte[] bytes = robustDecodeBase64(base64Image);
                if (bytes == null) continue;

                PDImageXObject img = PDImageXObject.createFromByteArray(doc, bytes, "image");
                PDRectangle rect = new PDRectangle(img.getWidth(), img.getHeight());
                PDPage page = new PDPage(rect);
                doc.addPage(page);

                try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.OVERWRITE, true, true)) {
                    cs.drawImage(img, 0, 0, img.getWidth(), img.getHeight());
                }
            }

            Map<String, PDFont> loadedFonts = loadFonts(doc, fontsForFiller);

            if (customFields != null && !customFields.isEmpty()) {
                drawCustomFields(doc, customFields, loadedFonts);
            }

            if (wm != null) {
                addWatermark(doc, wm, loadedFonts);
            }

            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            doc.save(out);
            return Base64.getEncoder().encodeToString(out.toByteArray());
        }
    }

    public static String fillPdfForm(String base64Template, 
                                     Map<String, Object> fieldValues,
                                     List<CustomField> customFields, 
                                     List<String> fieldsToFlatten,
                                     boolean flattenAll,
                                     Watermark watermark,
                                     Map<String, CustomField> predefinedStyles,
                                     Map<String, String> customFonts) throws Exception {
        
        byte[] templateBytes = robustDecode(base64Template);
        if (templateBytes == null) {
            throw new Exception("PdfFormFiller: Failed to resolve PDF template (null or invalid data)");
        }

        try (PDDocument document = PDDocument.load(new ByteArrayInputStream(templateBytes))) {
            Map<String, PDFont> loadedFonts = loadFonts(document, customFonts);

            PDAcroForm acroForm = document.getDocumentCatalog().getAcroForm();

            if (acroForm != null) {
                PDResources dr = acroForm.getDefaultResources();
                if (dr == null) { dr = new PDResources(); acroForm.setDefaultResources(dr); }
                if (!dr.getFontNames().iterator().hasNext() || dr.getFont(COSName.getPDFName("Helv")) == null) {
                    dr.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA);
                }
                acroForm.setDefaultResources(dr);

                if (fieldValues != null) {
                    for (Map.Entry<String, Object> entry : fieldValues.entrySet()) {
                        PDField field = acroForm.getField(entry.getKey());
                        if (field != null) {
                            fillField(document, field, entry.getValue());
                        }
                    }
                }

                acroForm.setNeedAppearances(false);
                if (acroForm.getXFA() != null) acroForm.setXFA(null);
                try { acroForm.refreshAppearances(); } catch (Exception e) {}

                if (flattenAll || (fieldsToFlatten != null && !fieldsToFlatten.isEmpty())) {
                    List<COSDictionary> widgetsToScrub = new ArrayList<>();
                    Set<String> namesToScrub = new HashSet<>();

                    if (flattenAll) {
                        for (PDField f : acroForm.getFields()) namesToScrub.add(f.getFullyQualifiedName());
                    } else {
                        namesToScrub.addAll(fieldsToFlatten);
                    }

                    for (int p = 0; p < document.getNumberOfPages(); p++) {
                        PDPage page = document.getPage(p);
                        for (PDAnnotation annot : page.getAnnotations()) {
                            if (annot instanceof PDAnnotationWidget) {
                                PDAnnotationWidget widget = (PDAnnotationWidget) annot;
                                COSDictionary dict = widget.getCOSObject();
                                String name = dict.getString(COSName.T);
                                if (name == null) {
                                    org.apache.pdfbox.cos.COSBase parent = dict.getDictionaryObject(COSName.PARENT);
                                    if (parent instanceof COSDictionary) name = ((COSDictionary)parent).getString(COSName.T);
                                }

                                if (flattenAll || (name != null && namesToScrub.contains(name))) {
                                    widgetsToScrub.add(dict);
                                    Object val = (name != null) ? fieldValues.get(name) : null;
                                    if (val != null) {
                                        PDRectangle rect = widget.getRectangle();
                                        float fontSize = 10;
                                        TextStyle style = TextStyle.NORMAL;
                                        TextAlignment align = TextAlignment.LEFT;
                                        VerticalAlignment vAlign = VerticalAlignment.CENTER;
                                        String fontName = "Helvetica";
                                        String colorHex = null, bgColor = null, fontNC = null, uColor = null;
                                        Float opacity = null;
                                        String padding = null;
                                        int weight = 400;
                                        boolean underline = false;
                                        float uOffset = 2.0f;
                                        Double uPadding = 0.0;

                                        if (predefinedStyles != null && predefinedStyles.containsKey(name)) {
                                            CustomField so = predefinedStyles.get(name);
                                            fontSize = so.getFontSize() > 0 ? so.getFontSize() : fontSize;
                                            style = so.getStyle(); 
                                            align = so.getAlignment(); 
                                            vAlign = so.getVerticalAlignment(); 
                                            fontName = so.getFontName();
                                            colorHex = so.getColor(); bgColor = so.getBackgroundColor(); opacity = so.getOpacity(); fontNC = so.getFontNameCustom(); weight = so.getWeight();
                                            padding = so.getPadding(); underline = so.isUnderline(); uColor = so.getUnderlineColor();
                                            uOffset = so.getUnderlineOffset(); uPadding = so.getUnderlinePadding();
                                        }

                                        PDField field = (name != null) ? acroForm.getField(name) : null;
                                        CustomFieldType finalType = CustomFieldType.TEXT;
                                        if (predefinedStyles != null && predefinedStyles.containsKey(name)) {
                                            finalType = predefinedStyles.get(name).getType();
                                        }
                                        CustomField vf = new CustomField(name, val.toString(), finalType, p, rect.getLowerLeftX(), rect.getLowerLeftY(), rect.getWidth(), rect.getHeight(), fontSize, fontName, style, align, vAlign, colorHex, bgColor, opacity, padding, fontNC, weight, underline, uColor, uOffset, uPadding);
                                        
                                        if (field instanceof PDCheckBox) vf = new CustomField(vf.getName(), vf.getValue(), CustomFieldType.CHECKBOX, vf.getPage(), vf.getX(), vf.getY(), vf.getWidth(), vf.getHeight(), vf.getFontSize(), vf.getFontName(), vf.getStyle(), vf.getAlignment(), vf.getVerticalAlignment(), vf.getColor(), vf.getBackgroundColor(), vf.getOpacity(), vf.getPadding(), vf.getFontNameCustom(), vf.getWeight(), vf.isUnderline(), vf.getUnderlineColor(), vf.getUnderlineOffset(), vf.getUnderlinePadding());
                                        else if (field instanceof PDRadioButton) vf = new CustomField(vf.getName(), vf.getValue(), CustomFieldType.RADIO, vf.getPage(), vf.getX(), vf.getY(), vf.getWidth(), vf.getHeight(), vf.getFontSize(), vf.getFontName(), vf.getStyle(), vf.getAlignment(), vf.getVerticalAlignment(), vf.getColor(), vf.getBackgroundColor(), vf.getOpacity(), vf.getPadding(), vf.getFontNameCustom(), vf.getWeight(), vf.isUnderline(), vf.getUnderlineColor(), vf.getUnderlineOffset(), vf.getUnderlinePadding());
                                        else if (field instanceof PDPushButton && (name != null && (name.toLowerCase().contains("image") || name.toLowerCase().contains("photo")))) vf = new CustomField(vf.getName(), vf.getValue(), CustomFieldType.IMAGE, vf.getPage(), vf.getX(), vf.getY(), vf.getWidth(), vf.getHeight(), vf.getFontSize(), vf.getFontName(), vf.getStyle(), vf.getAlignment(), vf.getVerticalAlignment(), vf.getColor(), vf.getBackgroundColor(), vf.getOpacity(), vf.getPadding(), vf.getFontNameCustom(), vf.getWeight(), vf.isUnderline(), vf.getUnderlineColor(), vf.getUnderlineOffset(), vf.getUnderlinePadding());
                                        else if (val != null && (val.toString().startsWith("iVBORw0KGgo") || val.toString().startsWith("/9j/"))) vf = new CustomField(vf.getName(), vf.getValue(), CustomFieldType.IMAGE, vf.getPage(), vf.getX(), vf.getY(), vf.getWidth(), vf.getHeight(), vf.getFontSize(), vf.getFontName(), vf.getStyle(), vf.getAlignment(), vf.getVerticalAlignment(), vf.getColor(), vf.getBackgroundColor(), vf.getOpacity(), vf.getPadding(), vf.getFontNameCustom(), vf.getWeight(), vf.isUnderline(), vf.getUnderlineColor(), vf.getUnderlineOffset(), vf.getUnderlinePadding());

                                        switch (vf.getType()) {
                                            case TEXT: drawTextField(document, page, vf, loadedFonts); break;
                                            case CHECKBOX: drawCheckboxField(document, page, vf); break;
                                            case RADIO: drawRadioButtonField(document, page, vf); break;
                                            case IMAGE: case QR: drawImageField(document, page, vf); break;
                                        }
                                    }
                                }
                            }
                        }
                    }
                    cleanWidgetsFromAnnotations(document, widgetsToScrub, namesToScrub, flattenAll);
                }
            }

            if (customFields != null) drawCustomFields(document, customFields, loadedFonts);
            if (watermark != null) addWatermark(document, watermark, loadedFonts);

            try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
                document.save(baos);
                return Base64.getEncoder().encodeToString(baos.toByteArray());
            }
        }
    }

    private static void fillField(PDDocument document, PDField field, Object value) throws IOException {
        if (value == null) return;
        try {
            if (field instanceof PDPushButton) fillImageField(document, (PDPushButton) field, String.valueOf(value));
            else if (field instanceof PDCheckBox) {
                PDCheckBox cb = (PDCheckBox) field;
                if (value instanceof Boolean) { if ((Boolean)value) cb.check(); else cb.unCheck(); }
                else if (value instanceof String) { String s = ((String)value).toLowerCase(); if ("true".equals(s) || "yes".equals(s) || "1".equals(s)) cb.check(); else cb.unCheck(); }
            } else if (field instanceof PDRadioButton) field.setValue(String.valueOf(value));
            else {
                PDTextField f = (PDTextField) field;
                f.setDefaultAppearance("/Helv 10 Tf 0 g");
                f.setValue(String.valueOf(value));
            }
        } catch (Exception e) {}
    }

    private static void fillImageField(PDDocument document, PDPushButton button, String base64Image) throws IOException {
        byte[] bytes = robustDecodeBase64(base64Image);
        if (bytes == null) return;
        PDImageXObject pdImage = PDImageXObject.createFromByteArray(document, bytes, "image");
        for (PDAnnotationWidget widget : button.getWidgets()) {
            PDRectangle rect = widget.getRectangle();
            if (rect == null) continue;
            PDAppearanceStream as = new PDAppearanceStream(document);
            as.setBBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
            PDResources res = new PDResources();
            COSName in = res.add(pdImage);
            as.setResources(res);
            try (ByteArrayOutputStream os = new ByteArrayOutputStream()) {
                String c = "q\n" + rect.getWidth() + " 0 0 " + rect.getHeight() + " 0 0 cm\n/" + in.getName() + " Do\nQ\n";
                os.write(c.getBytes());
                as.getCOSObject().createOutputStream().write(os.toByteArray());
            }
            PDAppearanceDictionary ad = widget.getAppearance();
            if (ad == null) { ad = new PDAppearanceDictionary(); widget.setAppearance(ad); }
            ad.setNormalAppearance(as);
        }
    }

    public static int findPageNumber(PDDocument document, PDAnnotationWidget widget) {
        // 1. Try direct page reference in the widget
        PDPage page = widget.getPage();
        if (page != null) {
            int index = document.getPages().indexOf(page);
            if (index != -1) return index;
        }

        // 2. Fallback: Search all pages for this annotation widget
        PDRectangle rect = widget.getRectangle();
        COSDictionary widgetDict = widget.getCOSObject();
        for (int i = 0; i < document.getNumberOfPages(); i++) {
            PDPage p = document.getPage(i);
            try {
                for (PDAnnotation annot : p.getAnnotations()) {
                    COSDictionary annotDict = annot.getCOSObject();
                    // Try reference/equals match
                    if (annotDict == widgetDict || annotDict.equals(widgetDict)) return i;
                    
                    // Robust Fallback: Match by exact rectangle and type
                    if (annot instanceof PDAnnotationWidget && annot.getRectangle().equals(rect)) {
                        return i;
                    }
                }
            } catch (IOException e) {}
        }
        return -1;
    }

    public static void findOrphanWidgetsByName(PDDocument doc, String targetName, java.util.Collection<COSDictionary> result) throws IOException {
        for (PDPage page : doc.getPages()) {
            for (PDAnnotation annot : page.getAnnotations()) {
                COSDictionary dict = annot.getCOSObject();
                if (COSName.WIDGET.equals(dict.getCOSName(COSName.SUBTYPE))) {
                    String t = dict.getString(COSName.T);
                    if (t == null) {
                        org.apache.pdfbox.cos.COSBase parent = dict.getDictionaryObject(COSName.PARENT);
                        if (parent instanceof COSDictionary) t = ((COSDictionary)parent).getString(COSName.T);
                    }
                    if (targetName == null || targetName.equals(t)) result.add(dict);
                }
            }
        }
    }

    private static void cleanWidgetsFromAnnotations(PDDocument document, List<COSDictionary> allWidgets, Set<String> namesToFlatten, boolean flattenAll) throws IOException {
        for (PDPage page : document.getPages()) {
            org.apache.pdfbox.cos.COSArray array = (org.apache.pdfbox.cos.COSArray) page.getCOSObject().getDictionaryObject(COSName.ANNOTS);
            if (array != null) {
                for (int i = array.size() - 1; i >= 0; i--) {
                    org.apache.pdfbox.cos.COSBase item = array.getObject(i);
                    if (item instanceof COSDictionary) {
                        COSDictionary dict = (COSDictionary) item;
                        if (COSName.WIDGET.equals(dict.getCOSName(COSName.SUBTYPE)) && !COSName.SIG.equals(dict.getCOSName(COSName.FT))) {
                            boolean remove = flattenAll;
                            String t = dict.getString(COSName.T);
                            if (t == null) {
                                org.apache.pdfbox.cos.COSBase p = dict.getDictionaryObject(COSName.PARENT);
                                if (p instanceof COSDictionary) t = ((COSDictionary)p).getString(COSName.T);
                            }
                            if (!remove && t != null && namesToFlatten.contains(t)) remove = true;
                            if (!remove) { for (COSDictionary target : allWidgets) { if (target == dict) { remove = true; break; } } }
                            if (remove) array.remove(i);
                        }
                    }
                }
            }
        }
    }

    private static void drawCustomFields(PDDocument doc, List<CustomField> fields, Map<String, PDFont> loadedFonts) throws IOException {
        for (CustomField cf : fields) {
            int pIdx = cf.getPage();
            List<Integer> pages = new ArrayList<>();
            if (pIdx == -1) { for (int i = 0; i < doc.getNumberOfPages(); i++) pages.add(i); }
            else if (pIdx >= 0 && pIdx < doc.getNumberOfPages()) pages.add(pIdx);
            for (Integer p : pages) {
                PDPage page = doc.getPage(p);
                switch (cf.getType()) {
                    case TEXT: drawTextField(doc, page, cf, loadedFonts); break;
                    case CHECKBOX: drawCheckboxField(doc, page, cf); break;
                    case RADIO: drawRadioButtonField(doc, page, cf); break;
                    case IMAGE: case QR: drawImageField(doc, page, cf); break;
                }
            }
        }
    }

    private static void drawTextField(PDDocument doc, PDPage page, CustomField cf, Map<String, PDFont> loadedFonts) throws IOException {
        PDFont font = resolveFont(cf.getFontNameCustom() != null ? cf.getFontNameCustom() : cf.getFontName(), cf.getStyle(), cf.getWeight(), loadedFonts);
        float fs = cf.getFontSize();
        String fnL = font.getName().toLowerCase();
        boolean isB = fnL.contains("bold") || fnL.contains("700") || fnL.contains("800");
        boolean isI = fnL.contains("italic") || fnL.contains("oblique");
        boolean nSB = (cf.getStyle() == TextStyle.BOLD || cf.getStyle() == TextStyle.BOLD_ITALIC || cf.getWeight() >= 600) && !isB;
        boolean nSI = (cf.getStyle() == TextStyle.ITALIC || cf.getStyle() == TextStyle.BOLD_ITALIC) && !isI;

        String text = cf.getValue() != null ? cf.getValue() : "";
        
        // Parse CSS-like padding
        float[] padding = parsePadding(cf.getPadding());
        float pTop = padding[0], pRight = padding[1], pBottom = padding[2], pLeft = padding[3];

        if (cf.getWidth() > 0 && cf.getHeight() > fs * 1.8f) {
            drawFittedTextBox(doc, page, cf, font, loadedFonts, fs, pTop, pRight, pBottom, pLeft);
            return;
        }

        float tw = font.getStringWidth(text) / 1000 * fs;
        
        // Dynamic scaling: ONLY if explicit width is provided AND text overflows 
        // AND no custom styling is present (for simple field filling)
        boolean isStyledBanner = (cf.getBackgroundColor() != null && !cf.getBackgroundColor().isEmpty()) || (cf.getPadding() != null && !cf.getPadding().isEmpty());
        
        if (!isStyledBanner && cf.getWidth() > 0 && (tw + pLeft + pRight > cf.getWidth())) {
            float availableSpace = cf.getWidth() - pLeft - pRight;
            if (availableSpace > 0) {
                float scale = availableSpace / tw;
                fs = Math.max(fs * scale, 4.0f); // Min readable 4pt
                tw = font.getStringWidth(text) / 1000 * fs;
            }
        }

        // Calculate dynamic bounds for the highlight box
        float actualWidth = Math.max(cf.getWidth(), tw + pLeft + pRight);
        float actualHeight = Math.max(cf.getHeight(), fs + pTop + pBottom);
        
        // Align text horizontally within the box
        float startX = cf.getX() + pLeft; // Default LEFT
        if (cf.getAlignment() == TextAlignment.CENTER) {
            startX = cf.getX() + (actualWidth - tw) / 2;
        } else if (cf.getAlignment() == TextAlignment.RIGHT) {
            startX = cf.getX() + actualWidth - tw - pRight;
        }

        try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            if (cf.getBackgroundColor() != null && !cf.getBackgroundColor().isEmpty()) {
                Color bc = parseColor(cf.getBackgroundColor(), null);
                if (bc != null) {
                    cs.saveGraphicsState();
                    if (cf.getOpacity() != null && cf.getOpacity() < 1.0f) {
                        org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState gs = new org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState();
                        gs.setNonStrokingAlphaConstant(cf.getOpacity());
                        cs.setGraphicsStateParameters(gs);
                    }
                    cs.setNonStrokingColor(bc);
                    // Draw highlight box
                    cs.addRect(cf.getX(), cf.getY(), actualWidth, actualHeight);
                    cs.fill();
                    cs.restoreGraphicsState();
                }
            }
            
            Color tc = parseColor(cf.getColor(), Color.BLACK);
            cs.setNonStrokingColor(tc);
            
            cs.beginText();
            cs.setFont(font, fs);
            
            if (nSB) {
                cs.setRenderingMode(org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL_STROKE);
                cs.setStrokingColor(tc);
                float tf = 0.02f; if (cf.getWeight() >= 700) tf = 0.03f;
                cs.setLineWidth(fs * tf);
            }

            // --- Vertical Alignment Logic ---
            float textY;
            float h = actualHeight;
            float capHeight = fs * 0.75f; // Baseline to cap-height estimation
            
            if (cf.getVerticalAlignment() == VerticalAlignment.TOP) {
                textY = cf.getY() + h - capHeight - pTop;
            } else if (cf.getVerticalAlignment() == VerticalAlignment.BOTTOM) {
                textY = cf.getY() + pBottom + 1.0f;
            } else {
                // Default: CENTER
                float textOffset = (h - capHeight) / 2.0f;
                textY = cf.getY() + textOffset + 0.5f;
            }

            if (nSI) cs.setTextMatrix(new org.apache.pdfbox.util.Matrix(1, 0, 0.2f, 1, startX, textY));
            else cs.newLineAtOffset(startX, textY);
            cs.showText(text);
            if (nSB) cs.setRenderingMode(org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL);
            cs.endText();

            if (cf.isUnderline()) {
                float p = cf.getUnderlinePadding() != null ? cf.getUnderlinePadding().floatValue() : 8.0f;
                float uW = tw + (p * 2);
                float uSX = startX - p;
                float uY = textY - (cf.getUnderlineOffset() > 0 ? cf.getUnderlineOffset() : 2.5f);
                Color uc = cf.getUnderlineColor() != null ? parseColor(cf.getUnderlineColor(), tc) : tc;
                cs.setStrokingColor(uc); cs.setLineWidth(Math.max(0.7f, fs / 12));
                cs.moveTo(uSX, uY); cs.lineTo(uSX + uW, uY); cs.stroke();
            }
        }
    }

    private static void drawFittedTextBox(PDDocument doc, PDPage page, CustomField cf, PDFont font, Map<String, PDFont> loadedFonts, float initialFontSize, float pTop, float pRight, float pBottom, float pLeft) throws IOException {
        String text = cf.getValue() != null ? cf.getValue().replace("\r\n", "\n").replace('\r', '\n') : "";
        PDFont boldFont = resolveFont(cf.getFontNameCustom() != null ? cf.getFontNameCustom() : cf.getFontName(), TextStyle.BOLD, Math.max(700, cf.getWeight()), loadedFonts);
        PDFont italicFont = resolveFont(cf.getFontNameCustom() != null ? cf.getFontNameCustom() : cf.getFontName(), TextStyle.ITALIC, cf.getWeight(), loadedFonts);
        PDFont boldItalicFont = resolveFont(cf.getFontNameCustom() != null ? cf.getFontNameCustom() : cf.getFontName(), TextStyle.BOLD_ITALIC, Math.max(700, cf.getWeight()), loadedFonts);
        float boxWidth = Math.max(1, cf.getWidth());
        float boxHeight = Math.max(1, cf.getHeight());
        float availableWidth = Math.max(1, boxWidth - pLeft - pRight);
        float availableHeight = Math.max(1, boxHeight - pTop - pBottom);
        float fs = Math.max(4.0f, initialFontSize);
        List<List<TextRun>> lines = wrapRichLines(font, boldFont, italicFont, boldItalicFont, parseRichText(text), fs, availableWidth);

        while (fs > 4.0f && (lines.size() * fs * 1.18f) > availableHeight) {
            fs -= 0.5f;
            lines = wrapRichLines(font, boldFont, italicFont, boldItalicFont, parseRichText(text), fs, availableWidth);
        }

        float leading = fs * 1.18f;
        float textHeight = lines.size() * leading;
        float startY;
        if (cf.getVerticalAlignment() == VerticalAlignment.TOP) {
            startY = cf.getY() + boxHeight - pTop - fs;
        } else if (cf.getVerticalAlignment() == VerticalAlignment.BOTTOM) {
            startY = cf.getY() + pBottom + textHeight - leading;
        } else {
            startY = cf.getY() + pBottom + ((availableHeight - textHeight) / 2.0f) + textHeight - leading + (fs * 0.22f);
        }

        try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            if (cf.getBackgroundColor() != null && !cf.getBackgroundColor().isEmpty()) {
                Color bc = parseColor(cf.getBackgroundColor(), null);
                if (bc != null) {
                    cs.saveGraphicsState();
                    cs.setNonStrokingColor(bc);
                    cs.addRect(cf.getX(), cf.getY(), boxWidth, boxHeight);
                    cs.fill();
                    cs.restoreGraphicsState();
                }
            }

            Color tc = parseColor(cf.getColor(), Color.BLACK);
            cs.setNonStrokingColor(tc);
            cs.beginText();
            for (int i = 0; i < lines.size(); i++) {
                List<TextRun> line = lines.get(i);
                float lineWidth = richLineWidth(line, fs);
                float x = cf.getX() + pLeft;
                if (cf.getAlignment() == TextAlignment.CENTER) {
                    x = cf.getX() + pLeft + (availableWidth - lineWidth) / 2.0f;
                } else if (cf.getAlignment() == TextAlignment.RIGHT) {
                    x = cf.getX() + pLeft + availableWidth - lineWidth;
                }
                float y = startY - (i * leading);
                float cursor = x;
                for (TextRun run : line) {
                    cs.setFont(run.font, fs);
                    cs.setTextMatrix(org.apache.pdfbox.util.Matrix.getTranslateInstance(cursor, y));
                    cs.showText(run.text);
                    cursor += run.width(fs);
                }
            }
            cs.endText();
        }
    }

    private static List<TextRun> parseRichText(String text) {
        List<TextRun> runs = new ArrayList<>();
        boolean bold = false;
        boolean italic = false;
        StringBuilder buffer = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            if (i + 1 < text.length() && text.charAt(i) == '*' && text.charAt(i + 1) == '*') {
                if (buffer.length() > 0) {
                    runs.add(new TextRun(buffer.toString(), bold, italic, null));
                    buffer.setLength(0);
                }
                bold = !bold;
                i++;
                continue;
            }
            if (text.charAt(i) == '*') {
                if (buffer.length() > 0) {
                    runs.add(new TextRun(buffer.toString(), bold, italic, null));
                    buffer.setLength(0);
                }
                italic = !italic;
                continue;
            }
            buffer.append(text.charAt(i));
        }
        if (buffer.length() > 0) runs.add(new TextRun(buffer.toString(), bold, italic, null));
        return runs;
    }

    private static List<List<TextRun>> wrapRichLines(PDFont normalFont, PDFont boldFont, PDFont italicFont, PDFont boldItalicFont, List<TextRun> runs, float fontSize, float maxWidth) throws IOException {
        List<List<TextRun>> lines = new ArrayList<>();
        List<TextRun> current = new ArrayList<>();
        float currentWidth = 0;

        for (TextRun source : runs) {
            PDFont runFont = source.bold && source.italic ? boldItalicFont : source.bold ? boldFont : source.italic ? italicFont : normalFont;
            String[] chunks = source.text.split("(?<=\\s)|(?=\\s)|(?=\\n)|(?<=\\n)", -1);
            for (String chunk : chunks) {
                if (chunk.isEmpty()) continue;
                if ("\n".equals(chunk)) {
                    lines.add(current);
                    current = new ArrayList<>();
                    currentWidth = 0;
                    continue;
                }
                TextRun run = new TextRun(chunk, source.bold, source.italic, runFont);
                float width = run.width(fontSize);
                if (!current.isEmpty() && currentWidth + width > maxWidth && !chunk.isBlank()) {
                    lines.add(trimLine(current));
                    current = new ArrayList<>();
                    currentWidth = 0;
                    if (chunk.isBlank()) continue;
                }
                current.add(run);
                currentWidth += width;
            }
        }
        if (!current.isEmpty()) lines.add(trimLine(current));
        if (lines.isEmpty()) lines.add(List.of(new TextRun("", false, false, normalFont)));
        return lines;
    }

    private static List<TextRun> trimLine(List<TextRun> line) {
        List<TextRun> trimmed = new ArrayList<>(line);
        while (!trimmed.isEmpty() && trimmed.get(0).text.isBlank()) trimmed.remove(0);
        while (!trimmed.isEmpty() && trimmed.get(trimmed.size() - 1).text.isBlank()) trimmed.remove(trimmed.size() - 1);
        return trimmed;
    }

    private static float richLineWidth(List<TextRun> line, float fontSize) throws IOException {
        float width = 0;
        for (TextRun run : line) width += run.width(fontSize);
        return width;
    }

    private static class TextRun {
        final String text;
        final boolean bold;
        final boolean italic;
        final PDFont font;

        TextRun(String text, boolean bold, boolean italic, PDFont font) {
            this.text = text;
            this.bold = bold;
            this.italic = italic;
            this.font = font;
        }

        float width(float fontSize) throws IOException {
            return font.getStringWidth(text) / 1000 * fontSize;
        }
    }

    private static void drawCheckboxField(PDDocument doc, PDPage page, CustomField cf) throws IOException {
        float w = cf.getWidth() > 0 ? cf.getWidth() : 12;
        float h = cf.getHeight() > 0 ? cf.getHeight() : 12;
        try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            drawBackground(cs, cf);
            if (cf.getColor() != null) cs.setStrokingColor(parseColor(cf.getColor(), Color.BLACK));
            
            if ("true".equalsIgnoreCase(cf.getValue()) || "yes".equalsIgnoreCase(cf.getValue())) {
                cs.saveGraphicsState();
                cs.setLineWidth(Math.max(1.0f, Math.min(w, h) * 0.08f)); 
                cs.setLineCapStyle(1); // Round caps
                cs.setLineJoinStyle(1); // Round joins
                
                // Draw a smaller tick mark, perfectly centered
                float startX = cf.getX() + w * 0.32f;
                float startY = cf.getY() + h * 0.53f;
                float midX   = cf.getX() + w * 0.44f;
                float midY   = cf.getY() + h * 0.35f;
                float endX   = cf.getX() + w * 0.68f;
                float endY   = cf.getY() + h * 0.65f;

                cs.moveTo(startX, startY); 
                cs.lineTo(midX, midY);
                cs.lineTo(endX, endY); 
                cs.stroke();
                
                cs.restoreGraphicsState();
            }
        }
    }

    private static void drawRadioButtonField(PDDocument doc, PDPage page, CustomField cf) throws IOException {
        float w = cf.getWidth() > 0 ? cf.getWidth() : 12;
        float h = cf.getHeight() > 0 ? cf.getHeight() : 12;
        float size = Math.min(w, h);
        float r = size / 2.0f; 
        float cx = cf.getX() + w / 2.0f; 
        float cy = cf.getY() + h / 2.0f;
        try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
            drawBackground(cs, cf);
            float k = 0.552284749831f;
            if ("true".equalsIgnoreCase(cf.getValue()) || "yes".equalsIgnoreCase(cf.getValue())) {
                if (cf.getColor() == null) cs.setNonStrokingColor(Color.BLACK);
                else cs.setNonStrokingColor(parseColor(cf.getColor(), Color.BLACK));
                float ir = r * 0.6f;
                cs.moveTo(cx + ir, cy);
                cs.curveTo(cx + ir, cy + k * ir, cx + k * ir, cy + ir, cx, cy + ir);
                cs.curveTo(cx - k * ir, cy + ir, cx - ir, cy + k * ir, cx - ir, cy);
                cs.curveTo(cx - ir, cy - k * ir, cx - k * ir, cy - r, cx, cy - ir);
                cs.curveTo(cx + k * ir, cy - ir, cx + ir, cy - k * ir, cx + ir, cy);
                cs.fill();
            }
        }
    }

    private static void drawImageField(PDDocument doc, PDPage page, CustomField cf) {
        if (cf.getValue() == null || cf.getValue().isEmpty()) return;
        try {
            byte[] b = robustDecodeBase64(cf.getValue());
            if (b == null) return;
            PDImageXObject img = PDImageXObject.createFromByteArray(doc, b, cf.getName());
            float w = cf.getWidth() > 0 ? cf.getWidth() : img.getWidth();
            float h = cf.getHeight() > 0 ? cf.getHeight() : img.getHeight();
            try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                drawBackground(cs, cf);
                cs.drawImage(img, cf.getX(), cf.getY(), w, h);
            }
        } catch (Exception e) {}
    }

    private static void drawBackground(PDPageContentStream cs, CustomField cf) throws IOException {
        if (cf.getBackgroundColor() != null && !cf.getBackgroundColor().isEmpty()) {
            Color bc = parseColor(cf.getBackgroundColor(), null);
            if (bc != null) {
                cs.saveGraphicsState();
                cs.setNonStrokingColor(bc);
                cs.addRect(cf.getX(), cf.getY(), cf.getWidth(), cf.getHeight());
                cs.fill();
                cs.restoreGraphicsState();
            }
        }
    }

    private static void addWatermark(PDDocument doc, Watermark wm, Map<String, PDFont> loadedFonts) throws IOException {
        List<Integer> targetPages = new ArrayList<>();
        if ("all".equals(wm.getPages())) {
            targetPages.add(-1);
        } else if (wm.getPages() instanceof List) {
            for (Object p : (List<?>) wm.getPages()) {
                try {
                    if (p instanceof Number) targetPages.add(((Number) p).intValue());
                    else if (p instanceof String) targetPages.add(Integer.parseInt((String) p));
                } catch (Exception e) {}
            }
        } else {
            targetPages.add(-1);
        }

        int pageCount = doc.getNumberOfPages();
        for (int i = 0; i < pageCount; i++) {
            if (!targetPages.contains(-1) && !targetPages.contains(i)) continue;

            PDPage page = doc.getPage(i);
            PDRectangle bbox = page.getMediaBox();
            float cX = bbox.getWidth() / 2; float cY = bbox.getHeight() / 2;
            try (PDPageContentStream cs = new PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true, true)) {
                org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState gs = new org.apache.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState();
                gs.setNonStrokingAlphaConstant(wm.getOpacity()); cs.setGraphicsStateParameters(gs);
                if (wm.getBase64Image() != null) {
                    byte[] b = robustDecodeBase64(wm.getBase64Image());
                    if (b != null) {
                        PDImageXObject img = PDImageXObject.createFromByteArray(doc, b, "watermark");
                        float w = img.getWidth() * 0.5f; float h = img.getHeight() * 0.5f;
                        cs.saveGraphicsState();
                        cs.transform(org.apache.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(wm.getRotation()), cX, cY));
                        cs.drawImage(img, cX - w/2, cY - h/2, w, h);
                        cs.restoreGraphicsState();
                    }
                } else if (wm.getText() != null) {
                    PDFont font = resolveFont(wm.getFontNameCustom(), TextStyle.BOLD, wm.getWeight(), loadedFonts);
                    float fs = wm.getFontSize() > 0 ? wm.getFontSize() : 60;
                    float tw = font.getStringWidth(wm.getText()) / 1000 * fs;
                    String fnL = font.getName().toLowerCase();
                    boolean isB = fnL.contains("bold") || fnL.contains("700");
                    cs.saveGraphicsState(); cs.beginText(); cs.setFont(font, fs);
                    Color tc = (wm.getColor() != null) ? parseColor(wm.getColor(), Color.LIGHT_GRAY) : Color.LIGHT_GRAY;
                    cs.setNonStrokingColor(tc);
                    if (!isB) { cs.setRenderingMode(org.apache.pdfbox.pdmodel.graphics.state.RenderingMode.FILL_STROKE); cs.setStrokingColor(tc); cs.setLineWidth(fs * 0.02f); }
                    cs.setTextMatrix(org.apache.pdfbox.util.Matrix.getRotateInstance(Math.toRadians(wm.getRotation()), cX, cY));
                    cs.newLineAtOffset(-tw / 2, 0); cs.showText(wm.getText());
                    cs.endText(); cs.restoreGraphicsState();
                }
            }
        }
    }

    private static PDFont resolveFont(String name, TextStyle style, int weight, Map<String, PDFont> loadedFonts) {
        if (loadedFonts == null || name == null) return getStandardFont(name, style);

        // 1. Numeric Weight Matching (e.g. "Lato-700")
        if (weight > 0) {
            String[] weightSuffixes = {"-" + weight, String.valueOf(weight), "_W" + weight, "-W" + weight, "-Weight" + weight};
            for (String s : weightSuffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
        }

        // 2. Intelligent Suffix Matching
        if (style == TextStyle.BOLD_ITALIC) {
            String[] suffixes = {"-BoldItalic", "BoldItalic", "-Bold_Italic", "-Bold-Italic", "-BoldOblique", "BoldOblique", "-BlackItalic", "BlackItalic", "-Bi", "Bi", "-Z"};
            for (String s : suffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
            
            // Try fallback to just Bold or just Italic if combined missing
            String[] bSuffixes = {"-Bold", "Bold", "_Bold", "-Semibold", "Semibold", "-Black", "Black", "-ExtraBold", "ExtraBold", "-B", "B"};
            for (String s : bSuffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
            String[] iSuffixes = {"-Italic", "Italic", "-Oblique", "Oblique", "-I", "I"};
            for (String s : iSuffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
        } else if (style == TextStyle.BOLD || weight >= 600) {
            String[] suffixes = {"-Bold", "Bold", "_Bold", "-Semibold", "Semibold", "-Medium", "Medium", "-Black", "Black", "-ExtraBold", "ExtraBold", "-Heavy", "Heavy", "-W900", "900", "-W800", "800", "-W700", "700", "-W600", "600", "-B", "B"};
            for (String s : suffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
        } else if (style == TextStyle.ITALIC) {
            String[] suffixes = {"-Italic", "Italic", "-Oblique", "Oblique", "_Italic", "-I", "I"};
            for (String s : suffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
        } else if (weight > 0 && weight < 400) {
            // Prioritize Light/Thin for low weights
            String[] suffixes = {"-Light", "Light", "-Thin", "Thin", "-ExtraLight", "ExtraLight", "-UltraLight", "UltraLight", "-L", "L", "-T", "T", "300", "200", "100"};
            for (String s : suffixes) {
                PDFont f = getFontInsensitive(name + s, loadedFonts);
                if (f != null) return f;
            }
        }

        // 3. "Normal" / Regular Suffix matching
        String[] regSuffixes = {
            "-Regular", "Regular", "-Roman", "Roman", "-Normal", "Normal", 
            "-400", "400", "-Book", "Book", "-Text", "Text",
            "-VariableFont_wght", "VariableFont_wght", "-VariableFont", "VariableFont"
        };
        for (String s : regSuffixes) {
            PDFont f = getFontInsensitive(name + s, loadedFonts);
            if (f != null) return f;
        }

        // 4. Fuzzy matching (Search for ANY font containing the requested family name)
        String familyLower = name.toLowerCase();
        for (String key : loadedFonts.keySet()) {
            String keyLower = key.toLowerCase();
            if (keyLower.contains(familyLower)) {
                // Return the first match that isn't explicitly something else
                if (!keyLower.contains("bold") && !keyLower.contains("italic") && !keyLower.contains("oblique") && !keyLower.contains("-b") && !keyLower.contains("-i")) {
                    return loadedFonts.get(key);
                }
            }
        }

        // 5. Final fallback to whatever exact base name holds
        PDFont fallback = getFontInsensitive(name, loadedFonts);
        if (fallback != null) return fallback;

        return getStandardFont(name, style);
    }

    private static PDFont getFontInsensitive(String name, Map<String, PDFont> loadedFonts) {
        if (loadedFonts.containsKey(name)) return loadedFonts.get(name);
        String lower = name.toLowerCase();
        for (Map.Entry<String, PDFont> entry : loadedFonts.entrySet()) {
            if (entry.getKey().toLowerCase().equals(lower)) return entry.getValue();
        }
        return null;
    }

    private static PDFont getStandardFont(String name, TextStyle style) {
        String n = (name != null) ? name.toLowerCase() : "helvetica";
        if (n.contains("courier")) {
            if (style == TextStyle.BOLD) return PDType1Font.COURIER_BOLD;
            if (style == TextStyle.ITALIC) return PDType1Font.COURIER_OBLIQUE;
            if (style == TextStyle.BOLD_ITALIC) return PDType1Font.COURIER_BOLD_OBLIQUE;
            return PDType1Font.COURIER;
        } else if (n.contains("times")) {
            if (style == TextStyle.BOLD) return PDType1Font.TIMES_BOLD;
            if (style == TextStyle.ITALIC) return PDType1Font.TIMES_ITALIC;
            if (style == TextStyle.BOLD_ITALIC) return PDType1Font.TIMES_BOLD_ITALIC;
            return PDType1Font.TIMES_ROMAN;
        } else {
            if (style == TextStyle.BOLD) return PDType1Font.HELVETICA_BOLD;
            if (style == TextStyle.ITALIC) return PDType1Font.HELVETICA_OBLIQUE;
            if (style == TextStyle.BOLD_ITALIC) return PDType1Font.HELVETICA_BOLD_OBLIQUE;
            return PDType1Font.HELVETICA;
        }
    }

    public static byte[] robustDecode(String input) {
        if (input == null || input.isEmpty()) return null;
        String t = input.trim();
        if (t.startsWith("http://") || t.startsWith("https://")) {
            try (InputStream in = new URL(t).openStream()) { return in.readAllBytes(); } catch (Exception e) { return null; }
        }
        String c = t.contains(",") ? t.substring(t.indexOf(",") + 1).trim() : t;
        try {
            byte[] d = Base64.getDecoder().decode(c);
            if (d.length > 2 && d[0] == (byte) 0x1f && d[1] == (byte) 0x8b) {
                try (GZIPInputStream gzin = new GZIPInputStream(new ByteArrayInputStream(d)); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] b = new byte[8192]; int l; while ((l = gzin.read(b)) > 0) out.write(b, 0, l);
                    return out.toByteArray();
                } catch (IOException e) { return d; }
            }
            return d;
        } catch (Exception e) { return null; }
    }

    private static Map<String, PDFont> loadFonts(PDDocument doc, Map<String, String> customFonts) {
        Map<String, PDFont> loadedFonts = new HashMap<>();
        if (customFonts != null) {
            for (Map.Entry<String, String> entry : customFonts.entrySet()) {
                try {
                    byte[] fontBytes = robustDecode(entry.getValue());
                    if (fontBytes != null) {
                        loadedFonts.put(entry.getKey(), PDType0Font.load(doc, new ByteArrayInputStream(fontBytes)));
                    }
                } catch (Exception e) {
                    System.err.println("Failed to load custom font '" + entry.getKey() + "': " + e.getMessage());
                }
            }
        }
        return loadedFonts;
    }

    private static byte[] robustDecodeBase64(String input) {
        byte[] b = robustDecode(input);
        if (b == null || b.length < 4) return null;
        if (b[0] == (byte)0x89 && b[1] == (byte)0x50) return b;
        if (b[0] == (byte)0xFF && b[1] == (byte)0xD8) return b;
        String s = new String(b, 0, Math.min(b.length, 100)).toLowerCase();
        if (s.contains("<svg") || s.contains("<?xml")) return transcodeSvgToPng(b);
        return b;
    }

    private static byte[] transcodeSvgToPng(byte[] svg) {
        try {
            PNGTranscoder t = new PNGTranscoder();
            TranscoderInput i = new TranscoderInput(new ByteArrayInputStream(svg));
            ByteArrayOutputStream o = new ByteArrayOutputStream();
            t.transcode(i, new TranscoderOutput(o));
            return o.toByteArray();
        } catch (Exception e) { return null; }
    }

    private static float[] parsePadding(String p) {
        float[] result = new float[]{0f, 6f, 0f, 6f}; // Default: TRBL (0, 6, 0, 6)
        if (p == null || p.isEmpty()) return result;
        
        try {
            String[] parts = p.trim().replaceAll("px", "").split("\\s+");
            if (parts.length == 1) {
                float v = Float.parseFloat(parts[0]);
                return new float[]{v, v, v, v};
            } else if (parts.length == 2) {
                float v = Float.parseFloat(parts[0]);
                float h = Float.parseFloat(parts[1]);
                return new float[]{v, h, v, h};
            } else if (parts.length >= 4) {
                return new float[]{
                    Float.parseFloat(parts[0]),
                    Float.parseFloat(parts[1]),
                    Float.parseFloat(parts[2]),
                    Float.parseFloat(parts[3])
                };
            }
        } catch (Exception e) {}
        return result;
    }

    private static Color parseColor(String s, Color d) {
        if (s == null || s.isEmpty()) return d;
        String t = s.trim().toLowerCase();
        switch (t) {
            case "red": return Color.RED; case "blue": return Color.BLUE; case "green": return Color.GREEN;
            case "black": return Color.BLACK; case "white": return Color.WHITE; case "gray": return Color.GRAY;
            case "orange": return Color.ORANGE; case "pink": return Color.PINK;
        }
        try { return Color.decode(t.startsWith("#") ? t : "#" + t); } catch (Exception e) { return d; }
    }
}
