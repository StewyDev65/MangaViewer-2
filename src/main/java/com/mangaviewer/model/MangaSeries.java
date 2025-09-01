package com.mangaviewer.model;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.scene.image.Image;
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
            // Copy cover to series folder
            File destCover = new File(seriesFolder, "series_cover.jpg");
            Files.copy(coverFile.toPath(), destCover.toPath(), StandardCopyOption.REPLACE_EXISTING);

            this.coverImagePath = destCover.getAbsolutePath();
            this.coverImage = new Image(new FileInputStream(destCover));
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public Image getCoverImage() {
        if (coverImage == null) {
            // Try to load saved cover
            File savedCover = new File(seriesFolder, "series_cover.jpg");
            if (savedCover.exists()) {
                try {
                    coverImage = new Image(new FileInputStream(savedCover));
                    coverImagePath = savedCover.getAbsolutePath();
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