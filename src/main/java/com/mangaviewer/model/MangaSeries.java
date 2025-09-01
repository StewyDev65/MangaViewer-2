package com.mangaviewer.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import com.mangaviewer.util.CBZHandler;

public class MangaSeries extends MangaItem {
    private static final long serialVersionUID = 1L;

    private transient ObservableList<MangaItem> mangaFiles;
    private File seriesFolder;

    public MangaSeries(File folder) {
        super(folder);
        this.seriesFolder = folder;
        this.mangaFiles = FXCollections.observableArrayList();
        this.title = folder.getName();
    }

    public void loadMangaFiles() {
        if (mangaFiles == null) {
            mangaFiles = FXCollections.observableArrayList();
        }
        mangaFiles.clear();

        File[] files = seriesFolder.listFiles((dir, name) -> name.toLowerCase().endsWith(".cbz"));

        if (files != null) {
            // Sort files alphanumerically
            java.util.Arrays.sort(files, (a, b) -> {
                return compareAlphanumeric(a.getName(), b.getName());
            });

            for (File file : files) {
                try {
                    MangaItem manga = new MangaItem(file);

                    // Use cached cover extraction
                    Image cover = CBZHandler.extractCover(file);
                    if (cover != null) {
                        manga.setCoverImage(cover);
                        // Save the cached cover path for persistence
                        String cachedPath = CBZHandler.getCachedCoverPath(file);
                        if (cachedPath != null) {
                            manga.setCoverImagePath(cachedPath);
                        }
                    }
                    mangaFiles.add(manga);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
    }

    /**
     * Compare strings with alphanumeric sorting
     */
    private int compareAlphanumeric(String s1, String s2) {
        String[] chunks1 = s1.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");
        String[] chunks2 = s2.split("(?<=\\D)(?=\\d)|(?<=\\d)(?=\\D)");

        int minLength = Math.min(chunks1.length, chunks2.length);

        for (int i = 0; i < minLength; i++) {
            String chunk1 = chunks1[i];
            String chunk2 = chunks2[i];

            boolean isNum1 = chunk1.matches("\\d+");
            boolean isNum2 = chunk2.matches("\\d+");

            if (isNum1 && isNum2) {
                int num1 = Integer.parseInt(chunk1);
                int num2 = Integer.parseInt(chunk2);
                if (num1 != num2) {
                    return num1 - num2;
                }
            } else {
                int cmp = chunk1.compareTo(chunk2);
                if (cmp != 0) {
                    return cmp;
                }
            }
        }

        return chunks1.length - chunks2.length;
    }

    public void setCoverImage(File coverFile) {
        try {
            // First, completely release any existing cover image
            if (this.coverImage != null) {
                this.coverImage = null;
            }

            // Also clear the path to ensure no references remain
            String oldCoverPath = this.coverImagePath;
            this.coverImagePath = null;

            // Force garbage collection to release file handles
            System.gc();
            Thread.sleep(100);

            // If coverFile is null, we're just clearing the cover
            if (coverFile == null) {
                return;
            }

            // Create destination file
            File destCover = new File(seriesFolder, "series_cover.jpg");

            // If there's an existing cover file, delete it first
            if (destCover.exists()) {
                // Try multiple times with delays if needed
                boolean deleted = false;
                for (int i = 0; i < 5; i++) {
                    if (destCover.delete()) {
                        deleted = true;
                        break;
                    }
                    Thread.sleep(100);
                    System.gc();
                }

                if (!deleted) {
                    // If we can't delete, use a new filename with timestamp
                    destCover = new File(seriesFolder, "series_cover_" + System.currentTimeMillis() + ".jpg");
                }
            }

            // Copy the new cover file
            Files.copy(coverFile.toPath(), destCover.toPath(), StandardCopyOption.REPLACE_EXISTING);

            // Load the image into memory without keeping file handles
            // Use ByteArrayInputStream to avoid file handle issues
            byte[] imageData = Files.readAllBytes(destCover.toPath());
            ByteArrayInputStream bis = new ByteArrayInputStream(imageData);

            this.coverImage = new Image(bis);
            this.coverImagePath = destCover.getAbsolutePath();

            // Close the stream
            bis.close();

            // Clean up any old cover files if we had to use a new name
            if (oldCoverPath != null && !oldCoverPath.equals(destCover.getAbsolutePath())) {
                File oldFile = new File(oldCoverPath);
                if (oldFile.exists()) {
                    oldFile.delete();
                }
            }

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public void clearCoverImage() {
        if (this.coverImage != null) {
            this.coverImage = null;
        }
        this.coverImagePath = null;
        System.gc();
    }

    @Override
    public Image getCoverImage() {
        if (coverImage == null) {
            // Try to load saved cover
            File savedCover = new File(seriesFolder, "series_cover.jpg");
            if (savedCover.exists()) {
                try {
                    // Load image into memory without keeping file handles
                    byte[] imageData = Files.readAllBytes(savedCover.toPath());
                    ByteArrayInputStream bis = new ByteArrayInputStream(imageData);
                    coverImage = new Image(bis);
                    coverImagePath = savedCover.getAbsolutePath();
                    bis.close();
                } catch (Exception e) {
                    // Use default folder icon
                    coverImage = createDefaultSeriesIcon();
                }
            } else {
                coverImage = createDefaultSeriesIcon();
            }
        }
        return coverImage;
    }

    private Image createDefaultSeriesIcon() {
        // Create a default folder icon (you can replace with actual image resource)
        return new Image(getClass().getResourceAsStream("/images/folder-icon.png"));
    }

    public ObservableList<MangaItem> getMangaFiles() {
        if (mangaFiles == null) {
            mangaFiles = FXCollections.observableArrayList();
            loadMangaFiles();
        } else if (mangaFiles.isEmpty()) {
            // If the list exists but is empty, try loading again
            // This handles the case where files were added after initial load
            loadMangaFiles();
        }
        return mangaFiles;
    }

    public File getSeriesFolder() {
        return seriesFolder;
    }
}