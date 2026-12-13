package org.example;

import com.fasterxml.jackson.databind.ObjectMapper;

import javax.xml.validation.Schema;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

public class Main {
    public static void main(String[] args) throws IOException {

        PdfFillerLib  pdfLib = new PdfFillerLib("./fonts");

//        Load Failed
        Path path = Paths.get("pdf.pdf");
        byte[] fileBytes = Files.readAllBytes(path);
        String base64 = Base64.getEncoder().encodeToString(fileBytes);


        PayloadModel payload = new PayloadModel();
        payload.setTemplate(base64);


      Map<String, Object> schema = pdfLib.getSchema(base64);
      System.out.println("Schema: " + schema);


        ObjectMapper mapper = new ObjectMapper();
        String json = mapper.writeValueAsString(schema);

        System.out.println(json);

    }

    public static void saveBase64Pdf(String base64Pdf, String outputPath) throws IOException {
        byte[] decodedBytes = Base64.getDecoder().decode(base64Pdf);
        Files.write(Paths.get(outputPath), decodedBytes);
    }
}
