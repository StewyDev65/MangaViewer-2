package com.mangaviewer.model;

import javafx.scene.image.Image;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.Serializable;
import java.nio.file.Files;
import java.time.LocalDateTime;

public class MangaItem implements Serializable {
    private static final long serialVersionUID = 2L; // Incremented for new fields

    protected String title;
    protected File file;
    protected transient Image coverImage;
    protected String coverImagePath;

    // Reading progress fields
    protected int currentPage = 0;
    protected int totalPages = 0;
    protected LocalDateTime lastReadTime;
    protected boolean hasBeenRead = false;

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

    // Reading progress methods
    public int getCurrentPage() {
        return currentPage;
    }

    public void setCurrentPage(int currentPage) {
        this.currentPage = Math.max(0, currentPage);
        this.lastReadTime = LocalDateTime.now();
        this.hasBeenRead = true;
    }

    public int getTotalPages() {
        return totalPages;
    }

    public void setTotalPages(int totalPages) {
        this.totalPages = Math.max(0, totalPages);
    }

    public LocalDateTime getLastReadTime() {
        return lastReadTime;
    }

    public void setLastReadTime(LocalDateTime lastReadTime) {
        this.lastReadTime = lastReadTime;
    }

    public boolean hasBeenRead() {
        return hasBeenRead;
    }

    public void setHasBeenRead(boolean hasBeenRead) {
        this.hasBeenRead = hasBeenRead;
    }

    public double getReadingProgress() {
        if (totalPages <= 0) {
            return 0.0;
        }
        return (double) currentPage / totalPages;
    }

    public boolean isCompleted() {
        return totalPages > 0 && currentPage >= totalPages - 1;
    }

    public void markAsCompleted() {
        if (totalPages > 0) {
            this.currentPage = totalPages - 1;
            this.lastReadTime = LocalDateTime.now();
            this.hasBeenRead = true;
        }
    }

    public void resetProgress() {
        this.currentPage = 0;
        this.lastReadTime = null;
        this.hasBeenRead = false;
    }

    /**
     * Update reading progress, ensuring we don't go beyond total pages
     */
    public void updateProgress(int currentPage, int totalPages) {
        this.totalPages = Math.max(0, totalPages);
        this.currentPage = Math.max(0, Math.min(currentPage, this.totalPages - 1));
        this.lastReadTime = LocalDateTime.now();
        this.hasBeenRead = true;
    }
}