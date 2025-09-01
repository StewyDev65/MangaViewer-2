package com.mangaviewer.util;

import javafx.scene.image.Image;
import com.mangaviewer.model.PageInfo;
import java.io.*;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

public class CBZHandler {

    private static final String COVER_FILE_NAME = "!0000_Cover.jpg";
    private static final String[] COVER_ALTERNATIVES = {
            "!0000_Cover.jpg",
            "!0000_Cover.jpeg",
            "!0000_Cover.png",
            "!cover.jpg",
            "!cover.jpeg",
            "!cover.png",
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

    // Threshold for detecting double-page spreads
    private static final double SPREAD_RATIO_THRESHOLD = 1.5; // Spreads are typically 1.5x wider than standard

    /**
     * Extract cover image from CBZ file (uses caching)
     */
    public static Image extractCover(File cbzFile) {
        return extractAndCacheCover(cbzFile);
    }

    /**
     * Find the first image file in the archive
     */
    private static ZipEntry findFirstImage(ZipFile zipFile) {
        List<ZipEntry> imageEntries = new ArrayList<>();
        Enumeration<? extends ZipEntry> entries = zipFile.entries();

        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = entry.getName().toLowerCase();

            if (!entry.isDirectory() && isImageFile(name)) {
                imageEntries.add(entry);
            }
        }

        // Sort entries alphanumerically to get the true "first" image
        imageEntries.sort((a, b) -> compareAlphanumeric(a.getName(), b.getName()));

        return imageEntries.isEmpty() ? null : imageEntries.get(0);
    }

    /**
     * Replace cover image in CBZ file
     */
    public static boolean replaceCover(File cbzFile, File newCoverImage) {
        // Clean up any cached covers first to release file handles
        cleanOldCachedCovers(cbzFile);

        File tempFile = new File(cbzFile.getParent(), "temp_" + System.currentTimeMillis() + "_" + cbzFile.getName());
        ZipFile zipFile = null;
        ZipOutputStream zos = null;

        try {
            // Force garbage collection to release any lingering file handles
            System.gc();
            Thread.sleep(100);

            zipFile = new ZipFile(cbzFile);
            zos = new ZipOutputStream(new FileOutputStream(tempFile));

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

            // Close streams explicitly before file operations
            if (zos != null) {
                zos.close();
                zos = null;
            }
            if (zipFile != null) {
                zipFile.close();
                zipFile = null;
            }

            // Force garbage collection again
            System.gc();
            Thread.sleep(50);

            // Replace original file with temp file
            Files.move(tempFile.toPath(), cbzFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
            return true;

        } catch (Exception e) {
            e.printStackTrace();
            return false;
        } finally {
            // Ensure resources are closed
            try {
                if (zos != null) zos.close();
            } catch (Exception e) { /* ignore */ }
            try {
                if (zipFile != null) zipFile.close();
            } catch (Exception e) { /* ignore */ }

            // Clean up temp file if it exists
            if (tempFile.exists()) {
                try {
                    Thread.sleep(100);
                    tempFile.delete();
                } catch (Exception e) { /* ignore */ }
            }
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
     * Extract and cache cover image from CBZ file
     */
    public static Image extractAndCacheCover(File cbzFile) {
        // Try to load from cache first
        File cacheDir = new File(System.getProperty("user.home"), ".manga-viewer/covers");
        if (!cacheDir.exists()) {
            cacheDir.mkdirs();
        }

        // Create cache filename based on file path and modification time
        String cacheFileName = cbzFile.getName() + "_" + cbzFile.lastModified() + ".jpg";
        File cachedCover = new File(cacheDir, cacheFileName);

        // If cached cover exists and is valid, use it
        if (cachedCover.exists()) {
            try {
                return new Image(new FileInputStream(cachedCover));
            } catch (Exception e) {
                // Cache is corrupted, will re-extract
                cachedCover.delete();
            }
        }

        // Clean up old cached versions
        cleanOldCachedCovers(cbzFile);

        // Extract cover from CBZ
        try (ZipFile zipFile = new ZipFile(cbzFile)) {
            ZipEntry coverEntry = findCoverEntry(zipFile);

            if (coverEntry != null) {
                // Extract to cache
                try (InputStream is = zipFile.getInputStream(coverEntry);
                     FileOutputStream fos = new FileOutputStream(cachedCover)) {

                    byte[] buffer = new byte[1024];
                    int len;
                    while ((len = is.read(buffer)) > 0) {
                        fos.write(buffer, 0, len);
                    }
                }

                // Load and return the cached image
                return new Image(new FileInputStream(cachedCover));
            }
        } catch (Exception e) {
            e.printStackTrace();
        }

        return null;
    }

    /**
     * Find cover entry in zip file
     */
    private static ZipEntry findCoverEntry(ZipFile zipFile) {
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

        return coverEntry;
    }

    /**
     * Get cached cover path for a CBZ file
     */
    public static String getCachedCoverPath(File cbzFile) {
        File cacheDir = new File(System.getProperty("user.home"), ".manga-viewer/covers");
        String cacheFileName = cbzFile.getName() + "_" + cbzFile.lastModified() + ".jpg";
        File cachedCover = new File(cacheDir, cacheFileName);
        return cachedCover.exists() ? cachedCover.getAbsolutePath() : null;
    }

    /**
     * Clean up old cached covers for a file (when file is modified)
     */
    public static void cleanOldCachedCovers(File cbzFile) {
        File cacheDir = new File(System.getProperty("user.home"), ".manga-viewer/covers");
        if (!cacheDir.exists()) return;

        String filePrefix = cbzFile.getName() + "_";
        String currentCache = cbzFile.getName() + "_" + cbzFile.lastModified() + ".jpg";

        File[] cacheFiles = cacheDir.listFiles((dir, name) ->
                name.startsWith(filePrefix) && !name.equals(currentCache)
        );

        if (cacheFiles != null) {
            for (File oldCache : cacheFiles) {
                oldCache.delete();
            }
        }
    }

    /**
     * Extract cover to temp file (for backward compatibility)
     */
    public static File extractCoverToTemp(File cbzFile) {
        // Extract and cache the cover
        Image cover = extractAndCacheCover(cbzFile);
        if (cover != null) {
            String cachedPath = getCachedCoverPath(cbzFile);
            if (cachedPath != null) {
                return new File(cachedPath);
            }
        }
        return null;
    }

    /**
     * Extract all pages from CBZ file (backward compatibility)
     */
    public static List<Image> extractAllPages(File cbzFile) {
        List<PageInfo> pageInfos = extractAllPagesWithInfo(cbzFile);
        List<Image> images = new ArrayList<>();
        for (PageInfo info : pageInfos) {
            images.add(info.getImage());
        }
        return images;
    }

    /**
     * Extract all pages from CBZ file with page information and spread detection
     */
    public static List<PageInfo> extractAllPagesWithInfo(File cbzFile) {
        List<PageInfo> pages = new ArrayList<>();

        try (ZipFile zipFile = new ZipFile(cbzFile)) {
            // Get all image entries and sort them
            List<ZipEntry> imageEntries = new ArrayList<>();
            Enumeration<? extends ZipEntry> entries = zipFile.entries();

            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (!entry.isDirectory() && isImageFile(entry.getName().toLowerCase())) {
                    imageEntries.add(entry);
                }
            }

            // Sort entries by name (natural order for page sequence)
            imageEntries.sort((a, b) -> compareAlphanumeric(a.getName(), b.getName()));

            // Load images and create PageInfo objects
            int index = 0;
            for (ZipEntry entry : imageEntries) {
                try (InputStream is = zipFile.getInputStream(entry)) {
                    Image image = new Image(is);
                    if (!image.isError()) {
                        PageInfo pageInfo = new PageInfo(image, index);
                        pages.add(pageInfo);
                        index++;
                    }
                } catch (Exception e) {
                    System.err.println("Failed to load image: " + entry.getName());
                }
            }

            // Analyze aspect ratios to detect double-page spreads
            detectDoubleSpreads(pages);

        } catch (Exception e) {
            e.printStackTrace();
        }

        return pages;
    }

    /**
     * Analyze pages to detect double-page spreads based on aspect ratio
     */
    private static void detectDoubleSpreads(List<PageInfo> pages) {
        if (pages.isEmpty()) return;

        // Calculate aspect ratios and find the median
        List<Double> aspectRatios = new ArrayList<>();
        for (PageInfo page : pages) {
            aspectRatios.add(page.getAspectRatio());
        }

        // Sort to find median aspect ratio (most common for standard pages)
        Collections.sort(aspectRatios);
        double medianRatio = aspectRatios.get(aspectRatios.size() / 2);

        // Also calculate the average excluding outliers
        double sum = 0;
        int count = 0;
        for (double ratio : aspectRatios) {
            // Exclude obvious spreads from average calculation
            if (ratio < medianRatio * 1.3) {
                sum += ratio;
                count++;
            }
        }
        double standardRatio = count > 0 ? sum / count : medianRatio;

        // Mark pages as double spreads if their aspect ratio is significantly wider
        for (PageInfo page : pages) {
            double ratio = page.getAspectRatio();
            // A spread is typically at least 1.5x wider than a standard page
            // But we'll be a bit conservative to avoid false positives
            if (ratio > standardRatio * SPREAD_RATIO_THRESHOLD) {
                page.setDoubleSpread(true);
                System.out.println("Detected double-page spread at index " + page.getOriginalIndex() +
                        " (ratio: " + String.format("%.2f", ratio) + " vs standard: " +
                        String.format("%.2f", standardRatio) + ")");
            }
        }
    }

    /**
     * Compare strings with alphanumeric sorting (handles numbers properly)
     */
    private static int compareAlphanumeric(String s1, String s2) {
        // Split strings into chunks of letters and numbers
        String[] chunks1 = s1.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        String[] chunks2 = s2.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");

        int minLength = Math.min(chunks1.length, chunks2.length);

        for (int i = 0; i < minLength; i++) {
            String chunk1 = chunks1[i];
            String chunk2 = chunks2[i];

            // Check if both chunks are numbers
            boolean isNum1 = chunk1.matches("\\d+");
            boolean isNum2 = chunk2.matches("\\d+");

            if (isNum1 && isNum2) {
                // Compare as numbers
                int num1 = Integer.parseInt(chunk1);
                int num2 = Integer.parseInt(chunk2);
                if (num1 != num2) {
                    return num1 - num2;
                }
            } else {
                // Compare as strings
                int cmp = chunk1.compareTo(chunk2);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }

        return chunks1.length - chunks2.length;
    }
}