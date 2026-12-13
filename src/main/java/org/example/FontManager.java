package org.example;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/**
 * Manages font storage and discovery using the local file system.
 * This class replaces the SQLite-based FontStorage for better portability in library usage.
 */
public class FontManager {
    private final Path fontDir;
    private final Map<String, byte[]> fontCache = new HashMap<>();

    /**
     * Initializes the FontManager with a specific directory for font storage.
     * @param directoryPath Path to the directory where fonts are stored.
     */
    public FontManager(String directoryPath) {
        this.fontDir = Paths.get(directoryPath);
        try {
            Files.createDirectories(fontDir);
        } catch (IOException e) {
            System.err.println("FontManager: Could not create font directory: " + e.getMessage());
        }
    }

    /**
     * Saves a font to the storage directory.
     * @param name Name of the font (without extension).
     * @param data Binary data of the font file (.ttf).
     */
    public void saveFont(String name, byte[] data) {
        Path fontPath = fontDir.resolve(name + ".ttf");
        try {
            Files.write(fontPath, data);
            fontCache.put(name, data);
            System.out.println("FontManager: Saved font '" + name + "' to " + fontPath);
        } catch (IOException e) {
            System.err.println("FontManager: Failed to save font '" + name + "': " + e.getMessage());
        }
    }

    /**
     * Retrieves a font by name.
     * @param name Name of the font (without extension).
     * @return Binary data of the font, or null if not found.
     */
    public byte[] getFont(String name) {
        if (fontCache.containsKey(name)) return fontCache.get(name);
        
        Path fontPath = fontDir.resolve(name + ".ttf");
        if (Files.exists(fontPath)) {
            try {
                byte[] data = Files.readAllBytes(fontPath);
                fontCache.put(name, data);
                return data;
            } catch (IOException e) {
                System.err.println("FontManager: Failed to read font '" + name + "': " + e.getMessage());
            }
        }
        return null;
    }

    /**
     * Finds fonts that start with a given prefix. Useful for matching bold/italic variants.
     * @param prefix Prefix to search for (e.g., "Lato").
     * @return Map of font names to their binary data.
     */
    public Map<String, byte[]> getFontsByPrefix(String prefix) {
        Map<String, byte[]> foundFonts = new HashMap<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(fontDir, prefix.toLowerCase() + "*")) {
            for (Path entry : stream) {
                String fileName = entry.getFileName().toString();
                if (fileName.toLowerCase().endsWith(".ttf")) {
                    String fontName = fileName.substring(0, fileName.length() - 4);
                    byte[] data = getFont(fontName);
                    if (data != null) foundFonts.put(fontName, data);
                }
            }
        } catch (IOException e) {
            System.err.println("FontManager: Error listing fonts with prefix '" + prefix + "': " + e.getMessage());
        }
        return foundFonts;
    }

    /**
     * Returns a list of all registered font names.
     * @return List of font names.
     */
    public List<String> getAllFontNames() {
        List<String> names = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(fontDir, "*.ttf")) {
            for (Path entry : stream) {
                String fileName = entry.getFileName().toString();
                names.add(fileName.substring(0, fileName.length() - 4));
            }
        } catch (IOException e) {
            System.err.println("FontManager: Error listing all fonts: " + e.getMessage());
        }
        return names;
    }

    public void clearCache() {
        fontCache.clear();
    }
}
