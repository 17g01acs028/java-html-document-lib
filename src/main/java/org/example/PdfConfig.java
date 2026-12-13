package org.example;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

@Configuration
public class PdfConfig {

    @Bean
    public PdfFillerLib pdfFillerLib() {
        // Create a default fonts directory if it doesn't exist
        File fontsDir = new File("fonts");
        if (!fontsDir.exists()) {
            fontsDir.mkdirs();
        }
        return new PdfFillerLib(fontsDir.getAbsolutePath());
    }
}
