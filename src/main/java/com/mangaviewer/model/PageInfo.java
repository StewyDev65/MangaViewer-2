package com.mangaviewer.model;

import javafx.scene.image.Image;

/**
 * Stores information about a manga page including its image and metadata
 */
public class PageInfo {
    private Image image;
    private double aspectRatio;
    private boolean isDoubleSpread;
    private int originalIndex;

    public PageInfo(Image image, int originalIndex) {
        this.image = image;
        this.originalIndex = originalIndex;
        this.aspectRatio = calculateAspectRatio();
        this.isDoubleSpread = false; // Will be set after analysis
    }

    private double calculateAspectRatio() {
        if (image != null && !image.isError()) {
            return image.getWidth() / image.getHeight();
        }
        return 1.0;
    }

    public Image getImage() {
        return image;
    }

    public double getAspectRatio() {
        return aspectRatio;
    }

    public boolean isDoubleSpread() {
        return isDoubleSpread;
    }

    public void setDoubleSpread(boolean doubleSpread) {
        this.isDoubleSpread = doubleSpread;
    }

    public int getOriginalIndex() {
        return originalIndex;
    }

    public double getWidth() {
        return image != null ? image.getWidth() : 0;
    }

    public double getHeight() {
        return image != null ? image.getHeight() : 0;
    }
}