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
            Label seriesIndicator = new Label("📁");
            seriesIndicator.getStyleClass().add("series-indicator");
            StackPane.setAlignment(seriesIndicator, Pos.TOP_LEFT);
            StackPane.setMargin(seriesIndicator, new Insets(5));
            coverContainer.getChildren().add(seriesIndicator);
        }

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

        getChildren().addAll(coverContainer, titleLabel);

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