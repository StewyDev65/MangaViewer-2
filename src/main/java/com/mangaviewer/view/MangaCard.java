package com.mangaviewer.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.effect.DropShadow;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import com.mangaviewer.model.MangaItem;
import com.mangaviewer.model.MangaSeries;

public class MangaCard extends VBox {
    private static final double CARD_WIDTH = 180;
    private static final double CARD_HEIGHT = 280;
    private static final double COVER_HEIGHT = 240;

    private MangaItem mangaItem;
    private ImageView coverView;
    private Label titleLabel;
    private HBox editControls;
    private Rectangle progressBar;
    private Label progressLabel;
    private Runnable onEditAction;
    private Runnable onDeleteAction;

    private double sizeMultiplier = 1.0;
    private String cardBackgroundColor = "#252525";
    private String textColor = "#e0e0e0";
    private String hoverColor = "#2a2a2a";

    public MangaCard(MangaItem item) {
        this.mangaItem = item;
        initializeCard();
    }

    private void initializeCard() {
        getStyleClass().add("manga-card");
        setPrefWidth(CARD_WIDTH);
        setPrefHeight(CARD_HEIGHT);
        setMaxWidth(CARD_WIDTH);
        setMaxHeight(CARD_HEIGHT);
        setAlignment(Pos.TOP_CENTER);
        setSpacing(5);

        // Create cover container
        StackPane coverContainer = new StackPane();
        coverContainer.setPrefHeight(COVER_HEIGHT);
        coverContainer.setMaxHeight(COVER_HEIGHT);
        coverContainer.getStyleClass().add("cover-container");

        // Create cover image view FIRST (so it's in the background)
        coverView = new ImageView();
        coverView.setFitWidth(CARD_WIDTH - 10);
        coverView.setFitHeight(COVER_HEIGHT - 10);
        coverView.setPreserveRatio(true);
        coverView.setSmooth(true);
        coverView.getStyleClass().add("cover-image");

        // Set cover image
        Image cover = mangaItem.getCoverImage();
        if (cover != null) {
            coverView.setImage(cover);
        } else {
            // Use placeholder
            createPlaceholderCover();
        }

        // Add cover image to container FIRST (background layer)
        coverContainer.getChildren().add(coverView);

        // Add series indicator if it's a series (middle layer)
        if (mangaItem instanceof MangaSeries) {
            Label seriesIndicator = new Label("📚");
            seriesIndicator.getStyleClass().add("series-indicator");
            StackPane.setAlignment(seriesIndicator, Pos.TOP_LEFT);
            StackPane.setMargin(seriesIndicator, new Insets(5));
            coverContainer.getChildren().add(seriesIndicator);
        }

        // Add reading status indicator
        createReadingStatusIndicator(coverContainer);

        // Create edit controls (shown on hover) - TOP layer
        editControls = new HBox(5);
        editControls.setAlignment(Pos.TOP_RIGHT);
        editControls.setPadding(new Insets(5));
        editControls.getStyleClass().add("edit-controls");
        editControls.setVisible(false);

        Button editBtn = new Button("✎");
        editBtn.getStyleClass().add("edit-button");
        editBtn.setOnAction(e -> {
            if (onEditAction != null) onEditAction.run();
            e.consume();
        });

        Button deleteBtn = new Button("✕");
        deleteBtn.getStyleClass().add("delete-button");
        deleteBtn.setOnAction(e -> {
            if (onDeleteAction != null) onDeleteAction.run();
            e.consume();
        });

        editControls.getChildren().addAll(editBtn, deleteBtn);

        // Add edit controls LAST (so they appear on top)
        coverContainer.getChildren().add(editControls);
        StackPane.setAlignment(editControls, Pos.TOP_RIGHT);

        // Create title label
        titleLabel = new Label(mangaItem.getTitle());
        titleLabel.getStyleClass().add("manga-title");
        titleLabel.setWrapText(true);
        titleLabel.setMaxWidth(CARD_WIDTH - 10);
        titleLabel.setAlignment(Pos.CENTER);

        // Set initial font size (will be scaled later)
        titleLabel.setStyle("-fx-text-fill: #e0e0e0; -fx-font-size: 12px; -fx-font-weight: normal; " +
                "-fx-alignment: center; -fx-text-alignment: center; -fx-padding: 5 3 3 3;");

        // Create progress indicator section
        VBox progressSection = createProgressSection();

        getChildren().addAll(coverContainer, titleLabel, progressSection);

        // Add hover effect
        setOnMouseEntered(e -> {
            editControls.setVisible(true);
            setEffect(new DropShadow(10, Color.rgb(100, 100, 255, 0.3)));
        });

        setOnMouseExited(e -> {
            editControls.setVisible(false);
            setEffect(null);
        });
    }

    private void createReadingStatusIndicator(StackPane coverContainer) {
        if (mangaItem.isCompleted()) {
            // Show completed badge
            Label completedBadge = new Label("✓");
            completedBadge.setStyle("-fx-background-color: rgba(0, 200, 0, 0.9); -fx-text-fill: white; " +
                    "-fx-font-size: 16px; -fx-font-weight: bold; -fx-background-radius: 15; " +
                    "-fx-min-width: 30; -fx-min-height: 30; -fx-alignment: center;");
            completedBadge.getStyleClass().add("completed-badge");
            StackPane.setAlignment(completedBadge, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(completedBadge, new Insets(0, 8, 8, 0));
            coverContainer.getChildren().add(completedBadge);
        } else if (mangaItem.hasBeenRead()) {
            // Show in-progress badge
            Label inProgressBadge = new Label("📖");
            inProgressBadge.setStyle("-fx-background-color: rgba(255, 140, 0, 0.9); -fx-text-fill: white; " +
                    "-fx-font-size: 12px; -fx-background-radius: 12; " +
                    "-fx-min-width: 24; -fx-min-height: 24; -fx-alignment: center;");
            inProgressBadge.getStyleClass().add("in-progress-badge");
            StackPane.setAlignment(inProgressBadge, Pos.BOTTOM_RIGHT);
            StackPane.setMargin(inProgressBadge, new Insets(0, 8, 8, 0));
            coverContainer.getChildren().add(inProgressBadge);
        }
    }

    private VBox createProgressSection() {
        VBox progressSection = new VBox(2);
        progressSection.setAlignment(Pos.CENTER);

        if (mangaItem.hasBeenRead() && mangaItem.getTotalPages() > 0) {
            // Create progress bar
            StackPane progressBarContainer = new StackPane();
            progressBarContainer.setPrefWidth(CARD_WIDTH - 20);
            progressBarContainer.setMaxWidth(CARD_WIDTH - 20);
            progressBarContainer.setPrefHeight(4);
            progressBarContainer.setMaxHeight(4);

            // Background bar
            Rectangle backgroundBar = new Rectangle(CARD_WIDTH - 20, 4);
            backgroundBar.setFill(Color.web("#404040"));
            backgroundBar.setArcWidth(2);
            backgroundBar.setArcHeight(2);

            // Progress bar
            progressBar = new Rectangle(0, 4);
            progressBar.setFill(mangaItem.isCompleted() ?
                    Color.web("#00c800") : Color.web("#4080ff"));
            progressBar.setArcWidth(2);
            progressBar.setArcHeight(2);

            // Update progress bar width
            updateProgressBar();

            progressBarContainer.getChildren().addAll(backgroundBar, progressBar);
            StackPane.setAlignment(backgroundBar, Pos.CENTER_LEFT);
            StackPane.setAlignment(progressBar, Pos.CENTER_LEFT);

            // Progress text
            progressLabel = new Label();
            progressLabel.setStyle("-fx-text-fill: #a0a0a0; -fx-font-size: 10px;");
            updateProgressLabel();

            progressSection.getChildren().addAll(progressBarContainer, progressLabel);
        }

        return progressSection;
    }

    private void updateProgressBar() {
        if (progressBar != null && mangaItem.getTotalPages() > 0) {
            double progress = mangaItem.getReadingProgress();
            double barWidth = (CARD_WIDTH - 20) * progress;
            progressBar.setWidth(Math.max(0, barWidth));
        }
    }

    private void updateProgressLabel() {
        if (progressLabel != null) {
            if (mangaItem.isCompleted()) {
                progressLabel.setText("Completed");
            } else if (mangaItem.hasBeenRead()) {
                int currentPage = mangaItem.getCurrentPage() + 1;
                int totalPages = mangaItem.getTotalPages();
                double percentage = mangaItem.getReadingProgress() * 100;
                progressLabel.setText(String.format("%d/%d (%.0f%%)", currentPage, totalPages, percentage));
            } else {
                progressLabel.setText("");
            }
        }
    }

    public void refreshProgress() {
        // Remove old progress section and recreate it
        if (getChildren().size() >= 3) {
            getChildren().remove(2); // Remove progress section
        }

        // Update reading status indicator on cover
        StackPane coverContainer = (StackPane) getChildren().get(0);

        // Remove existing badges
        coverContainer.getChildren().removeIf(node ->
                node.getStyleClass().contains("completed-badge") ||
                        node.getStyleClass().contains("in-progress-badge"));

        // Add updated status indicator
        createReadingStatusIndicator(coverContainer);

        // Add updated progress section
        VBox progressSection = createProgressSection();
        getChildren().add(progressSection);
    }

    public void setCardSize(double multiplier) {
        this.sizeMultiplier = multiplier;
        double newWidth = CARD_WIDTH * multiplier;
        double newHeight = CARD_HEIGHT * multiplier;
        double newCoverHeight = COVER_HEIGHT * multiplier;

        setPrefWidth(newWidth);
        setPrefHeight(newHeight);
        setMaxWidth(newWidth);
        setMaxHeight(newHeight);

        // Update cover container
        if (getChildren().size() > 0 && getChildren().get(0) instanceof StackPane) {
            StackPane coverContainer = (StackPane) getChildren().get(0);
            coverContainer.setPrefHeight(newCoverHeight);
            coverContainer.setMaxHeight(newCoverHeight);

            // Update cover image view
            coverView.setFitWidth(newWidth - 10);
            coverView.setFitHeight(newCoverHeight - 10);
        }

        // Update title label max width and font size
        titleLabel.setMaxWidth(newWidth - 10);

        // Scale font size with multiplier (base font size is 12px)
        double baseFontSize = 12.0;
        double scaledFontSize = baseFontSize * multiplier;

        // Update title label style with scaled font size
        titleLabel.setStyle("-fx-text-fill: " + textColor + "; -fx-font-size: " + scaledFontSize + "px; " +
                "-fx-font-weight: normal; -fx-alignment: center; -fx-text-alignment: center; " +
                "-fx-padding: " + (5 * multiplier) + " " + (3 * multiplier) + " " + (3 * multiplier) + " " + (3 * multiplier) + ";");

        // Update progress bar if it exists
        updateProgressBar();
    }

    public void applyTheme(String cardBg, String textColor, String hoverColor) {
        this.cardBackgroundColor = cardBg;
        this.textColor = textColor;
        this.hoverColor = hoverColor;

        // Update card background
        setStyle("-fx-background-color: " + cardBg + "; -fx-background-radius: 5; -fx-border-radius: 5; " +
                "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.3), 5, 0, 0, 2); -fx-cursor: hand; -fx-padding: 5;");

        // Update title color with scaled font size
        double baseFontSize = 12.0;
        double scaledFontSize = baseFontSize * sizeMultiplier;

        titleLabel.setStyle("-fx-text-fill: " + textColor + "; -fx-font-size: " + scaledFontSize + "px; " +
                "-fx-font-weight: normal; -fx-alignment: center; -fx-text-alignment: center; " +
                "-fx-padding: " + (5 * sizeMultiplier) + " " + (3 * sizeMultiplier) + " " + (3 * sizeMultiplier) + " " + (3 * sizeMultiplier) + ";");

        // Update hover effect
        setOnMouseEntered(e -> {
            editControls.setVisible(true);
            setStyle("-fx-background-color: " + hoverColor + "; -fx-background-radius: 5; -fx-border-radius: 5; " +
                    "-fx-effect: dropshadow(gaussian, rgba(100,100,255,0.3), 10, 0, 0, 3); -fx-cursor: hand; -fx-padding: 5;");
        });

        setOnMouseExited(e -> {
            editControls.setVisible(false);
            setStyle("-fx-background-color: " + cardBg + "; -fx-background-radius: 5; -fx-border-radius: 5; " +
                    "-fx-effect: dropshadow(gaussian, rgba(0,0,0,0.3), 5, 0, 0, 2); -fx-cursor: hand; -fx-padding: 5;");
        });
    }

    private void createPlaceholderCover() {
        // Create a simple placeholder
        StackPane placeholder = new StackPane();
        placeholder.setPrefSize(CARD_WIDTH - 10, COVER_HEIGHT - 10);
        placeholder.setStyle("-fx-background-color: #3a3a3a; -fx-border-color: #555; -fx-border-width: 1;");

        Label placeholderText = new Label("No Cover");
        placeholderText.setStyle("-fx-text-fill: #888; -fx-font-size: 14px;");
        placeholder.getChildren().add(placeholderText);

        coverView.setImage(null);
        getChildren().set(0, placeholder);
    }

    public void setOnEditAction(Runnable action) {
        this.onEditAction = action;
    }

    public void setOnDeleteAction(Runnable action) {
        this.onDeleteAction = action;
    }

    public MangaItem getMangaItem() {
        return mangaItem;
    }
}