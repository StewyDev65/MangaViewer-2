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
        mangaFiles.clear();
        File[] files = seriesFolder.listFiles((dir, name) -> name.toLowerCase().endsWith(".cbz"));

        if (files != null) {
            for (File file : files) {
                try {
                    MangaItem manga = new MangaItem(file);
                    manga.setCoverImage(CBZHandler.extractCover(file));
                    mangaFiles.add(manga);
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
        }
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
        }
        return mangaFiles;
    }

    public File getSeriesFolder() {
        return seriesFolder;
    }
}