package com.mangaviewer.model;

import javafx.scene.image.Image;
import java.io.File;
import java.io.Serializable;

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

    public void setCoverImage(Image image) {
        this.coverImage = image;
    }

    public void setCoverImagePath(String path) {
        this.coverImagePath = path;
        this.coverImage = null; // Force reload
    }

    public String getCoverImagePath() {
        return coverImagePath;
    }
}