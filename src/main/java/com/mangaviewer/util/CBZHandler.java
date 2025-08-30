package com.mangaviewer.util;

import javafx.scene.image.Image;
import java.io.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;

public class CBZHandler {

    private static final String COVER_FILE_NAME = "!0000_Cover.jpg";
    private static final String[] COVER_ALTERNATIVES = {
            "!0000_Cover.jpg",
            "!0000_Cover.jpeg",
            "!0000_Cover.png",
            "cover.jpg",
            "cover.jpeg",
            "cover.png",
            "00.jpg",
            "00.jpeg",
            "00.png",
            "01.jpg",
            "01.jpeg",
            "01.png"
    };

    /**
     * Extract cover image from CBZ file
     */
    public static Image extractCover(File cbzFile) {
        try (ZipFile zipFile = new ZipFile(cbzFile)) {
            // First try the standard cover name
            ZipEntry coverEntry = zipFile.getEntry(COVER_FILE_NAME);

            // If not found, try alternatives
            if (coverEntry == null) {
                for (String altName : COVER_ALTERNATIVES) {
                    coverEntry = zipFile.getEntry(altName);
                    if (coverEntry != null) break;
                }
            }

            // If still not found, get the first image
            if (coverEntry == null) {
                coverEntry = findFirstImage(zipFile);
            }

            if (coverEntry != null) {
                try (InputStream is = zipFile.getInputStream(coverEntry)) {
                    return new Image(is);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }

    /**
     * Find the first image file in the archive
     */
    private static ZipEntry findFirstImage(ZipFile zipFile) {
        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        ZipEntry firstImage = null;

        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName().toLowerCase();

            if (!entry.isDirectory() && isImageFile(name)) {
                if (firstImage == null || entry.getName().compareTo(firstImage.getName()) < 0) {
                    firstImage = entry;
                }
            }
        }

        return firstImage;
    }

    /**
     * Replace cover image in CBZ file
     */
    public static boolean replaceCover(File cbzFile, File newCoverImage) {
        File tempFile = new File(cbzFile.getParent(), "temp_" + cbzFile.getName());

        try {
            // Create temp file with new cover
            try (ZipFile zipFile = new ZipFile(cbzFile);
                 ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(tempFile))) {

                // First, add the new cover
                ZipEntry newCoverEntry = new ZipEntry(COVER_FILE_NAME);
                zos.putNextEntry(newCoverEntry);
                Files.copy(newCoverImage.toPath(), zos);
                zos.closeEntry();

                // Copy all other entries except old cover
                Enumeration<? extends ZipEntry> entries = zipFile.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();

                    // Skip if it's an existing cover file
                    if (isCoverFile(entry.getName())) {
                        continue;
                    }

                    zos.putNextEntry(new ZipEntry(entry.getName()));
                    if (!entry.isDirectory()) {
                        try (InputStream is = zipFile.getInputStream(entry)) {
                            byte[] buffer = new byte[1024];
                            int len;
                            while ((len = is.read(buffer)) > 0) {
                                zos.write(buffer, 0, len);
                            }
                        }
                    }
                    zos.closeEntry();
                }
            }

            // Replace original file with temp file
            Files.move(tempFile.toPath(), cbzFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;

        } catch (Exception e) {
            e.printStackTrace();
            // Clean up temp file if it exists
            if (tempFile.exists()) {
                tempFile.delete();
            }
            return false;
        }
    }

    /**
     * Check if filename is a cover file
     */
    private static boolean isCoverFile(String filename) {
        String lowerName = filename.toLowerCase();
        for (String coverName : COVER_ALTERNATIVES) {
            if (lowerName.equals(coverName.toLowerCase())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Check if file is an image
     */
    private static boolean isImageFile(String filename) {
        return filename.endsWith(".jpg") ||
                filename.endsWith(".jpeg") ||
                filename.endsWith(".png") ||
                filename.endsWith(".gif") ||
                filename.endsWith(".bmp");
    }

    /**
     * Extract cover to temp file for saving
     */
    public static File extractCoverToTemp(File cbzFile) {
        try (ZipFile zipFile = new ZipFile(cbzFile)) {
            ZipEntry coverEntry = zipFile.getEntry(COVER_FILE_NAME);

            if (coverEntry == null) {
                for (String altName : COVER_ALTERNATIVES) {
                    coverEntry = zipFile.getEntry(altName);
                    if (coverEntry != null) break;
                }
            }

            if (coverEntry == null) {
                coverEntry = findFirstImage(zipFile);
            }

            if (coverEntry != null) {
                String extension = coverEntry.getName().substring(coverEntry.getName().lastIndexOf('.'));
                File tempFile = File.createTempFile("manga_cover_", extension);
                tempFile.deleteOnExit();

                try (InputStream is = zipFile.getInputStream(coverEntry);
                     FileOutputStream fos = new FileOutputStream(tempFile)) {

                    byte[] buffer = new byte[1024];
                    int len;
                    while ((len = is.read(buffer)) > 0) {
                        fos.write(buffer, 0, len);
                    }
                }
                return tempFile;
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return null;
    }
}