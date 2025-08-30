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

        // Create cover image view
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

        // Create edit controls (shown on hover)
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

        // Add series indicator if it's a series
        if (mangaItem instanceof MangaSeries) {
            Label seriesIndicator = new Label("📁");
            seriesIndicator.getStyleClass().add("series-indicator");
            StackPane.setAlignment(seriesIndicator, Pos.TOP_LEFT);
            StackPane.setMargin(seriesIndicator, new Insets(5));
            coverContainer.getChildren().add(seriesIndicator);
        }

        coverContainer.getChildren().addAll(coverView, editControls);
        StackPane.setAlignment(editControls, Pos.TOP_RIGHT);

        // Create title label
        titleLabel = new Label(mangaItem.getTitle());
        titleLabel.getStyleClass().add("manga-title");
        titleLabel.setWrapText(true);
        titleLabel.setMaxWidth(CARD_WIDTH - 10);
        titleLabel.setAlignment(Pos.CENTER);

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