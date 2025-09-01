package com.mangaviewer.model;

import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.Serializable;
import java.nio.file.Files;

public class MangaItem implements Serializable {
    private static final long serialVersionUID = 1L;

    protected String title;
    protected File file;
    protected transient Image coverImage;
    protected String coverImagePath;

    public MangaItem(File file) {
        this.file = file;
        this.title = file.getName().replaceAll("\\.cbz$", "");
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public File getFile() {
        return file;
    }

    public Image getCoverImage() {
        if (coverImage == null && coverImagePath != null) {
            try {
                coverImage = new Image("file:" + coverImagePath);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        return coverImage;
    }

    public void clearCoverImage() {
        this.coverImage = null;
        // Force garbage collection suggestion for image resources
        System.gc();
    }

    public void setCoverImage(Image image) {
        // Clear existing image first to release resources
        if (this.coverImage != null) {
            this.coverImage = null;
            System.gc();
        }
        this.coverImage = image;
    }

    public void setCoverImageFromFile(File imageFile) {
        try {
            // Load image into memory without keeping file handles
            byte[] imageData = Files.readAllBytes(imageFile.toPath());
            ByteArrayInputStream bis = new ByteArrayInputStream(imageData);
            this.coverImage = new Image(bis);
            bis.close();
        } catch (Exception e) {
            e.printStackTrace();
            this.coverImage = null;
        }
    }

    public void setCoverImagePath(String path) {
        this.coverImagePath = path;
        this.coverImage = null; // Force reload
    }

    public String getCoverImagePath() {
        return coverImagePath;
    }
}