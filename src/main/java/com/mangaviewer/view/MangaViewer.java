package com.mangaviewer.view;

import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.KeyEvent;
import javafx.scene.input.MouseButton;
import javafx.scene.input.MouseEvent;
import javafx.scene.input.ScrollEvent;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.scene.paint.Color;
import javafx.scene.Cursor;

import com.mangaviewer.model.MangaItem;
import com.mangaviewer.model.PageInfo;
import com.mangaviewer.util.CBZHandler;
import com.mangaviewer.util.DataPersistence;
import javafx.util.Duration;

import java.util.List;
import java.util.prefs.Preferences;

public class MangaViewer {
    private Stage viewerStage;
    private MangaItem manga;
    private List<PageInfo> pages;
    private int currentPageIndex = 0;

    private BorderPane mainPane;
    private StackPane viewArea;
    private HBox pageContainer;
    private ImageView pageView;
    private ImageView pageViewLeft;
    private ImageView pageViewRight;
    private Label pageIndicator;
    private Button backButton;
    private Button colorButton;
    private Button pageModeButton;
    private HBox topBar;
    private HBox bottomBar;
    private Slider pageSlider;

    // Progress tracking
    private Timeline progressSaveTimer;
    private boolean hasProgressChanged = false;

    private static final String PREF_BG_COLOR = "viewer_bg_color";
    private static final String PREF_TWO_PAGE = "viewer_two_page";
    private static final String PREF_PAGE_BUFFER = "viewer_page_buffer";
    private Preferences prefs = Preferences.userNodeForPackage(MangaViewer.class);
    private String currentBgColor;
    private boolean twoPageMode;
    private boolean pageBuffer;

    private static final String PREF_SWAP_PAGE_ORDER = "viewer_swap_page_order";
    private boolean swapPageOrder;

    // Track if we're currently showing a spread
    private boolean currentlyShowingSpread = false;

    // Zoom and Pan variables
    private double currentZoomLevel = 1.0;
    private static final double MIN_ZOOM = 0.5;
    private static final double MAX_ZOOM = 5.0;
    private static final double ZOOM_STEP = 0.1;

    // For drag functionality
    private double lastMouseX = 0;
    private double lastMouseY = 0;
    private boolean isDragging = false;
    private double imageTranslateX = 0;
    private double imageTranslateY = 0;

    // Click areas for navigation
    private Region leftClickArea;
    private Region rightClickArea;
    private HBox clickContainer;

    public MangaViewer(MangaItem manga, Stage parentStage) {
        this.manga = manga;
        this.viewerStage = new Stage();
        this.viewerStage.initOwner(parentStage);
        this.viewerStage.initModality(Modality.APPLICATION_MODAL);

        // Load saved preferences
        currentBgColor = prefs.get(PREF_BG_COLOR, "#1a1a1a");
        twoPageMode = prefs.getBoolean(PREF_TWO_PAGE, false);
        pageBuffer = prefs.getBoolean(PREF_PAGE_BUFFER, false);
        swapPageOrder = prefs.getBoolean(PREF_SWAP_PAGE_ORDER, false);

        loadPages();
        initializeViewer();
        initializeProgressTracking();

        // Check for saved progress after initialization
        checkForSavedProgress();
    }

    private void loadPages() {
        // Load pages with page info for spread detection
        pages = CBZHandler.extractAllPagesWithInfo(manga.getFile());
        if (pages == null || pages.isEmpty()) {
            showError("Failed to load manga pages");
            return;
        }

        // Update total pages in manga item for progress tracking
        manga.setTotalPages(pages.size());

        // Log spread detection results
        int spreadCount = 0;
        for (PageInfo page : pages) {
            if (page.isDoubleSpread()) {
                spreadCount++;
            }
        }
        if (spreadCount > 0) {
            System.out.println("Detected " + spreadCount + " double-page spread(s) in " + manga.getTitle());
        }
    }

    private void initializeProgressTracking() {
        // Create a timer to periodically save progress
        progressSaveTimer = new Timeline(
                new KeyFrame(Duration.seconds(10), e -> saveProgressIfChanged())
        );
        progressSaveTimer.setCycleCount(Timeline.INDEFINITE);
        progressSaveTimer.play();

        // Save progress when window is closed
        viewerStage.setOnCloseRequest(e -> {
            saveCurrentProgress();
            if (progressSaveTimer != null) {
                progressSaveTimer.stop();
            }
        });
    }

    private void checkForSavedProgress() {
        if (manga.hasBeenRead() && manga.getCurrentPage() > 0) {
            int savedPage = manga.getCurrentPage();
            double progressPercent = manga.getReadingProgress() * 100;

            Alert resumeDialog = new Alert(Alert.AlertType.CONFIRMATION);
            resumeDialog.setTitle("Resume Reading");
            resumeDialog.setHeaderText("Resume from where you left off?");
            resumeDialog.setContentText(String.format(
                    "You were on page %d of %d (%.1f%% complete)\n" +
                            "Last read: %s\n\n" +
                            "Would you like to continue from there?",
                    savedPage + 1,
                    manga.getTotalPages(),
                    progressPercent,
                    manga.getLastReadTime() != null ?
                            manga.getLastReadTime().format(java.time.format.DateTimeFormatter.ofPattern("MMM dd, yyyy 'at' hh:mm a"))
                            : "Unknown"
            ));

            ButtonType resumeButton = new ButtonType("Resume");
            ButtonType startOverButton = new ButtonType("Start Over");
            ButtonType cancelButton = new ButtonType("Cancel", ButtonBar.ButtonData.CANCEL_CLOSE);

            resumeDialog.getButtonTypes().setAll(resumeButton, startOverButton, cancelButton);

            resumeDialog.showAndWait().ifPresent(result -> {
                if (result == resumeButton) {
                    // Resume from saved position
                    displayPage(savedPage);
                } else if (result == startOverButton) {
                    // Start from beginning and reset progress
                    manga.resetProgress();
                    displayPage(0);
                } else {
                    // Cancel - start from beginning but don't reset saved progress
                    displayPage(0);
                }
            });
        } else {
            // No saved progress, start from beginning
            displayPage(0);
        }
    }

    private void saveCurrentProgress() {
        manga.setCurrentPage(currentPageIndex);
        DataPersistence.saveReadingProgress(manga);
        hasProgressChanged = false;
    }

    private void saveProgressIfChanged() {
        if (hasProgressChanged) {
            saveCurrentProgress();
        }
    }

    private void onPageChanged() {
        hasProgressChanged = true;

        // Show a subtle progress indicator
        if (manga.getTotalPages() > 0) {
            showProgressIndicator();
        }
    }

    private void showProgressIndicator() {
        double progress = (double) (currentPageIndex + 1) / manga.getTotalPages() * 100;

        // Create a brief progress overlay
        Label progressLabel = new Label(String.format("Progress: %.1f%%", progress));
        progressLabel.setStyle("-fx-background-color: rgba(0,0,0,0.7); -fx-text-fill: white; " +
                "-fx-padding: 5 15 5 15; -fx-background-radius: 3; -fx-font-size: 11px;");

        // Position it at the bottom right
        StackPane.setAlignment(progressLabel, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(progressLabel, new Insets(0, 20, 80, 0));

        // Add to the view area
        viewArea.getChildren().add(progressLabel);

        // Auto-hide after 2 seconds
        Timeline timeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> {
                    viewArea.getChildren().remove(progressLabel);
                })
        );
        timeline.play();
    }

    private void initializeViewer() {
        mainPane = new BorderPane();
        mainPane.getStyleClass().add("viewer-container");

        // Create top bar
        topBar = createTopBar();
        mainPane.setTop(topBar);

        // Create view area
        viewArea = new StackPane();
        viewArea.getStyleClass().add("viewer-area");
        viewArea.setStyle("-fx-background-color: " + currentBgColor + ";");
        viewArea.setAlignment(Pos.CENTER);

        // Create page container
        pageContainer = new HBox();
        pageContainer.setAlignment(Pos.CENTER);
        pageContainer.setSpacing(0);

        // Add click areas for navigation
        leftClickArea = new Region();
        leftClickArea.setPrefWidth(300);
        leftClickArea.setMaxHeight(Double.MAX_VALUE);
        leftClickArea.setStyle("-fx-background-color: transparent;");
        leftClickArea.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && !isZoomedIn()) {
                nextPage();
            }
        });

        rightClickArea = new Region();
        rightClickArea.setPrefWidth(300);
        rightClickArea.setMaxHeight(Double.MAX_VALUE);
        rightClickArea.setStyle("-fx-background-color: transparent;");
        rightClickArea.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && !isZoomedIn()) {
                previousPage();
            }
        });

        // Stack pane with click areas and page container
        clickContainer = new HBox();
        clickContainer.setAlignment(Pos.CENTER);
        clickContainer.getChildren().addAll(leftClickArea, pageContainer, rightClickArea);
        HBox.setHgrow(pageContainer, Priority.ALWAYS);

        viewArea.getChildren().add(clickContainer);
        mainPane.setCenter(viewArea);

        // Create page views
        setupPageViews();

        // Create bottom bar with page indicator
        bottomBar = createBottomBar();
        mainPane.setBottom(bottomBar);

        // Create scene
        Scene scene = new Scene(mainPane, 1200, 800);
        scene.getStylesheets().add(getClass().getResource("/styles/dark-theme.css").toExternalForm());

        // Add scroll event handler for zoom
        scene.setOnScroll(this::handleScrollEvent);

        // Add keyboard controls
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            KeyCode code = e.getCode();

            if (viewerStage.isFullScreen() && code == KeyCode.ESCAPE) {
                viewerStage.setFullScreen(false);
                e.consume();
            } else if (code == KeyCode.SPACE || code == KeyCode.LEFT || code == KeyCode.A) {
                nextPage();
                e.consume();
            } else if (code == KeyCode.RIGHT || code == KeyCode.D) {
                previousPage();
                e.consume();
            } else if (code == KeyCode.F) {
                toggleFullscreen();
                e.consume();
            } else if (code == KeyCode.W && twoPageMode) {
                togglePageBuffer();
                e.consume();
            } else if (code == KeyCode.R) {
                resetZoom();
                e.consume();
            } else if (code == KeyCode.PLUS || code == KeyCode.EQUALS) {
                zoomIn();
                e.consume();
            } else if (code == KeyCode.MINUS) {
                zoomOut();
                e.consume();
            }
        });

        // Configure stage
        viewerStage.setTitle(manga.getTitle() + (manga.hasBeenRead() ?
                String.format(" - %.1f%% Complete", manga.getReadingProgress() * 100) : ""));
        viewerStage.setScene(scene);
        viewerStage.setMinWidth(600);
        viewerStage.setMinHeight(400);

        // Handle fullscreen changes
        viewerStage.fullScreenProperty().addListener((obs, wasFullScreen, isFullScreen) -> {
            if (isFullScreen) {
                topBar.setVisible(false);
                topBar.setManaged(false);
                bottomBar.setVisible(false);
                bottomBar.setManaged(false);
            } else {
                topBar.setVisible(true);
                topBar.setManaged(true);
                bottomBar.setVisible(true);
                bottomBar.setManaged(true);
            }
        });
    }

    private void handleScrollEvent(ScrollEvent event) {
        if (event.isControlDown() || event.getDeltaY() != 0) {
            double zoomFactor = event.getDeltaY() > 0 ? 1 + ZOOM_STEP : 1 - ZOOM_STEP;
            double newZoom = currentZoomLevel * zoomFactor;
            newZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));

            if (newZoom != currentZoomLevel) {
                double mouseX = event.getX() - viewArea.getLayoutX() - viewArea.getWidth() / 2;
                double mouseY = event.getY() - viewArea.getLayoutY() - viewArea.getHeight() / 2;
                setZoomLevel(newZoom, mouseX, mouseY);
                showZoomIndicator();
            }
            event.consume();
        }
    }

    private void setZoomLevel(double zoom) {
        setZoomLevel(zoom, 0, 0);
    }

    private void setZoomLevel(double zoom, double pivotX, double pivotY) {
        currentZoomLevel = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, zoom));

        if (twoPageMode && !currentlyShowingSpread) {
            pageContainer.setScaleX(currentZoomLevel);
            pageContainer.setScaleY(currentZoomLevel);

            if (pivotX != 0 || pivotY != 0) {
                double deltaZoom = currentZoomLevel / (currentZoomLevel / zoom);
                imageTranslateX += pivotX * (1 - deltaZoom);
                imageTranslateY += pivotY * (1 - deltaZoom);
            }

            clampTranslationForTwoPage();
            pageContainer.setTranslateX(imageTranslateX);
            pageContainer.setTranslateY(imageTranslateY);
        } else {
            ImageView activeView = getCurrentImageView();
            if (activeView != null) {
                activeView.setScaleX(currentZoomLevel);
                activeView.setScaleY(currentZoomLevel);

                if (pivotX != 0 || pivotY != 0) {
                    double deltaZoom = currentZoomLevel / (currentZoomLevel / zoom);
                    imageTranslateX += pivotX * (1 - deltaZoom);
                    imageTranslateY += pivotY * (1 - deltaZoom);
                    clampTranslation(activeView);
                    activeView.setTranslateX(imageTranslateX);
                    activeView.setTranslateY(imageTranslateY);
                }
            }
        }
        updateInteractionMode();
    }

    private ImageView getCurrentImageView() {
        if (currentlyShowingSpread || !twoPageMode) {
            for (javafx.scene.Node node : pageContainer.getChildren()) {
                if (node instanceof ImageView) {
                    return (ImageView) node;
                }
            }
            return pageView;
        }
        return null;
    }

    private void updateInteractionMode() {
        boolean zoomed = isZoomedIn();

        if (leftClickArea != null) {
            leftClickArea.setMouseTransparent(zoomed);
        }
        if (rightClickArea != null) {
            rightClickArea.setMouseTransparent(zoomed);
        }

        if (zoomed) {
            viewArea.setCursor(Cursor.MOVE);
            enableDragHandlers();
        } else {
            viewArea.setCursor(Cursor.DEFAULT);
            disableDragHandlers();
            resetTranslation();
        }
    }

    private boolean isZoomedIn() {
        return currentZoomLevel > 1.0;
    }

    private void enableDragHandlers() {
        pageContainer.setOnMousePressed(this::handleMousePressed);
        pageContainer.setOnMouseDragged(this::handleMouseDragged);
        pageContainer.setOnMouseReleased(this::handleMouseReleased);
    }

    private void disableDragHandlers() {
        pageContainer.setOnMousePressed(null);
        pageContainer.setOnMouseDragged(null);
        pageContainer.setOnMouseReleased(null);
    }

    private void handleMousePressed(MouseEvent event) {
        if (isZoomedIn() && event.getButton() == MouseButton.PRIMARY) {
            isDragging = true;
            lastMouseX = event.getSceneX();
            lastMouseY = event.getSceneY();
            viewArea.setCursor(Cursor.CLOSED_HAND);
            event.consume();
        }
    }

    private void handleMouseDragged(MouseEvent event) {
        if (isDragging && isZoomedIn()) {
            double deltaX = event.getSceneX() - lastMouseX;
            double deltaY = event.getSceneY() - lastMouseY;

            imageTranslateX += deltaX;
            imageTranslateY += deltaY;

            applyTranslationWithClamping();

            lastMouseX = event.getSceneX();
            lastMouseY = event.getSceneY();
            event.consume();
        }
    }

    private void handleMouseReleased(MouseEvent event) {
        if (isDragging) {
            isDragging = false;
            viewArea.setCursor(isZoomedIn() ? Cursor.MOVE : Cursor.DEFAULT);
            event.consume();
        }
    }

    private void applyTranslationWithClamping() {
        if (twoPageMode && !currentlyShowingSpread) {
            clampTranslationForTwoPage();
            pageContainer.setTranslateX(imageTranslateX);
            pageContainer.setTranslateY(imageTranslateY);
        } else {
            ImageView activeView = getCurrentImageView();
            if (activeView != null) {
                clampTranslation(activeView);
                activeView.setTranslateX(imageTranslateX);
                activeView.setTranslateY(imageTranslateY);
            }
        }
    }

    private void clampTranslationForTwoPage() {
        if (pageContainer == null) return;

        double containerWidth = pageContainer.getBoundsInLocal().getWidth();
        double containerHeight = pageContainer.getBoundsInLocal().getHeight();
        double scaledWidth = containerWidth * currentZoomLevel;
        double scaledHeight = containerHeight * currentZoomLevel;
        double viewportWidth = viewArea.getWidth();
        double viewportHeight = viewArea.getHeight();

        double maxTranslateX = Math.max(0, (scaledWidth - viewportWidth) / 2);
        double maxTranslateY = Math.max(0, (scaledHeight - viewportHeight) / 2);

        imageTranslateX = Math.max(-maxTranslateX, Math.min(maxTranslateX, imageTranslateX));
        imageTranslateY = Math.max(-maxTranslateY, Math.min(maxTranslateY, imageTranslateY));
    }

    private void clampTranslation(ImageView imageView) {
        if (imageView == null || imageView.getImage() == null) return;

        double scaledWidth = imageView.getFitWidth() * currentZoomLevel;
        double scaledHeight = imageView.getFitHeight() * currentZoomLevel;
        double viewportWidth = viewArea.getWidth();
        double viewportHeight = viewArea.getHeight();

        double maxTranslateX = Math.max(0, (scaledWidth - viewportWidth) / 2);
        double maxTranslateY = Math.max(0, (scaledHeight - viewportHeight) / 2);

        imageTranslateX = Math.max(-maxTranslateX, Math.min(maxTranslateX, imageTranslateX));
        imageTranslateY = Math.max(-maxTranslateY, Math.min(maxTranslateY, imageTranslateY));
    }

    private void resetTranslation() {
        imageTranslateX = 0;
        imageTranslateY = 0;

        if (pageContainer != null) {
            pageContainer.setTranslateX(0);
            pageContainer.setTranslateY(0);
        }

        if (pageView != null) {
            pageView.setTranslateX(0);
            pageView.setTranslateY(0);
        }
        if (pageViewLeft != null) {
            pageViewLeft.setTranslateX(0);
            pageViewLeft.setTranslateY(0);
        }
        if (pageViewRight != null) {
            pageViewRight.setTranslateX(0);
            pageViewRight.setTranslateY(0);
        }

        for (javafx.scene.Node node : pageContainer.getChildren()) {
            if (node instanceof ImageView) {
                node.setTranslateX(0);
                node.setTranslateY(0);
            }
        }
    }

    private void zoomIn() {
        setZoomLevel(currentZoomLevel * (1 + ZOOM_STEP));
        showZoomIndicator();
    }

    private void zoomOut() {
        setZoomLevel(currentZoomLevel * (1 - ZOOM_STEP));
        showZoomIndicator();
    }

    private void resetZoom() {
        setZoomLevel(1.0);
        showZoomIndicator("Reset Zoom");
    }

    private void showZoomIndicator() {
        showZoomIndicator(String.format("Zoom: %.0f%%", currentZoomLevel * 100));
    }

    private void showZoomIndicator(String text) {
        Label zoomLabel = new Label(text);
        zoomLabel.setStyle("-fx-background-color: rgba(0,0,0,0.8); -fx-text-fill: white; " +
                "-fx-padding: 10 20 10 20; -fx-background-radius: 5; -fx-font-size: 14px;");

        StackPane.setAlignment(zoomLabel, Pos.TOP_CENTER);
        StackPane.setMargin(zoomLabel, new Insets(50, 0, 0, 0));

        viewArea.getChildren().add(zoomLabel);

        Timeline timeline = new Timeline(
                new KeyFrame(Duration.seconds(1.5), e -> {
                    viewArea.getChildren().remove(zoomLabel);
                })
        );
        timeline.play();
    }

    private void togglePageBuffer() {
        pageBuffer = !pageBuffer;
        prefs.putBoolean(PREF_PAGE_BUFFER, pageBuffer);
        resetZoom();
        displayPage(currentPageIndex);
        showPageBufferToggleNotification();
    }

    private void showPageBufferToggleNotification() {
        Label notification = new Label(pageBuffer ? "Page Buffer: ON" : "Page Buffer: OFF");
        notification.getStyleClass().add("page-buffer-notification");
        notification.setStyle("-fx-background-color: rgba(0,0,0,0.8); -fx-text-fill: white; " +
                "-fx-padding: 10 20 10 20; -fx-background-radius: 5; -fx-font-size: 14px;");

        StackPane.setAlignment(notification, Pos.TOP_CENTER);
        StackPane.setMargin(notification, new Insets(50, 0, 0, 0));

        viewArea.getChildren().add(notification);

        Timeline timeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> {
                    viewArea.getChildren().remove(notification);
                })
        );
        timeline.play();
    }

    private void setupPageViews() {
        pageContainer.getChildren().clear();

        currentZoomLevel = 1.0;
        resetTranslation();

        pageContainer.setScaleX(1.0);
        pageContainer.setScaleY(1.0);
        pageContainer.setTranslateX(0);
        pageContainer.setTranslateY(0);

        if (twoPageMode) {
            pageViewRight = new ImageView();
            pageViewRight.setPreserveRatio(true);
            pageViewRight.setSmooth(true);
            pageViewRight.getStyleClass().add("page-view");

            pageViewLeft = new ImageView();
            pageViewLeft.setPreserveRatio(true);
            pageViewLeft.setSmooth(true);
            pageViewLeft.getStyleClass().add("page-view");

            pageViewRight.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.47));
            pageViewRight.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));
            pageViewLeft.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.47));
            pageViewLeft.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

            pageViewRight.setScaleX(1.0);
            pageViewRight.setScaleY(1.0);
            pageViewRight.setTranslateX(0);
            pageViewRight.setTranslateY(0);
            pageViewLeft.setScaleX(1.0);
            pageViewLeft.setScaleY(1.0);
            pageViewLeft.setTranslateX(0);
            pageViewLeft.setTranslateY(0);

            if (swapPageOrder) {
                pageContainer.getChildren().addAll(pageViewLeft, pageViewRight);
            } else {
                pageContainer.getChildren().addAll(pageViewRight, pageViewLeft);
            }
            pageContainer.setSpacing(10);
        } else {
            pageView = new ImageView();
            pageView.setPreserveRatio(true);
            pageView.setSmooth(true);
            pageView.getStyleClass().add("page-view");

            pageView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
            pageView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

            pageView.setScaleX(1.0);
            pageView.setScaleY(1.0);
            pageView.setTranslateX(0);
            pageView.setTranslateY(0);

            pageContainer.getChildren().add(pageView);
        }

        currentlyShowingSpread = false;
        updateInteractionMode();
    }

    private HBox createTopBar() {
        HBox topBar = new HBox();
        topBar.getStyleClass().add("viewer-top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setSpacing(10);
        topBar.setPadding(new Insets(10));
        topBar.setStyle("-fx-background-color: #252525; -fx-border-color: #333333; -fx-border-width: 0 0 1 0;");

        backButton = new Button("← Back");
        backButton.getStyleClass().add("back-button");
        backButton.setOnAction(e -> close());

        String titleText = manga.getTitle();
        if (manga.hasBeenRead()) {
            titleText += String.format(" - %.1f%% Complete", manga.getReadingProgress() * 100);
        }
        Label titleLabel = new Label(titleText);
        titleLabel.getStyleClass().add("viewer-title");
        titleLabel.setStyle("-fx-text-fill: #e0e0e0; -fx-font-size: 16px; -fx-font-weight: bold;");

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        Button zoomInBtn = new Button("🔍+");
        zoomInBtn.getStyleClass().add("zoom-button");
        zoomInBtn.setTooltip(new Tooltip("Zoom In (+)"));
        zoomInBtn.setOnAction(e -> zoomIn());

        Button zoomOutBtn = new Button("🔍-");
        zoomOutBtn.getStyleClass().add("zoom-button");
        zoomOutBtn.setTooltip(new Tooltip("Zoom Out (-)"));
        zoomOutBtn.setOnAction(e -> zoomOut());

        Button resetZoomBtn = new Button("🔍");
        resetZoomBtn.getStyleClass().add("zoom-button");
        resetZoomBtn.setTooltip(new Tooltip("Reset Zoom (R)"));
        resetZoomBtn.setOnAction(e -> resetZoom());

        pageModeButton = new Button(twoPageMode ? "📖" : "📄");
        pageModeButton.getStyleClass().add("page-mode-button");
        pageModeButton.setTooltip(new Tooltip("Toggle 1/2 page view"));
        pageModeButton.setOnAction(e -> showPageModeDialog());

        colorButton = new Button("🎨");
        colorButton.getStyleClass().add("color-button");
        colorButton.setTooltip(new Tooltip("Change background color"));
        colorButton.setOnAction(e -> showColorPicker());

        Button fullscreenButton = new Button("⛶");
        fullscreenButton.getStyleClass().add("fullscreen-button");
        fullscreenButton.setTooltip(new Tooltip("Toggle fullscreen (F)"));
        fullscreenButton.setOnAction(e -> toggleFullscreen());

        topBar.getChildren().addAll(backButton, titleLabel, spacer, zoomOutBtn, resetZoomBtn, zoomInBtn,
                pageModeButton, colorButton, fullscreenButton);

        return topBar;
    }

    private HBox createBottomBar() {
        HBox bottomBar = new HBox();
        bottomBar.getStyleClass().add("viewer-bottom-bar");
        bottomBar.setAlignment(Pos.CENTER);
        bottomBar.setPadding(new Insets(10));
        bottomBar.setStyle("-fx-background-color: #252525; -fx-border-color: #333333; -fx-border-width: 1 0 0 0;");

        Button prevButton = new Button("◀");
        prevButton.getStyleClass().add("nav-button");
        prevButton.setOnAction(e -> previousPage());

        pageIndicator = new Label();
        pageIndicator.getStyleClass().add("page-indicator");
        pageIndicator.setStyle("-fx-text-fill: #e0e0e0; -fx-font-size: 14px; -fx-padding: 0 20 0 20;");

        Button nextButton = new Button("▶");
        nextButton.getStyleClass().add("nav-button");
        nextButton.setOnAction(e -> nextPage());

        pageSlider = new Slider(1, pages.size(), 1);
        pageSlider.getStyleClass().add("page-slider");
        pageSlider.setPrefWidth(300);
        pageSlider.setBlockIncrement(twoPageMode ? 2 : 1);
        pageSlider.setMajorTickUnit(1);
        pageSlider.setMinorTickCount(0);
        pageSlider.setSnapToTicks(true);
        pageSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            if (!oldVal.equals(newVal)) {
                int targetIndex = newVal.intValue() - 1;
                displayPage(targetIndex);
            }
        });

        bottomBar.getChildren().addAll(prevButton, pageIndicator, nextButton,
                new Label("  "), pageSlider);

        return bottomBar;
    }

    private void displayPage(int index) {
        if (index < 0 || index >= pages.size()) {
            return;
        }

        boolean pageChanged = (index != currentPageIndex);
        currentZoomLevel = 1.0;
        resetTranslation();

        currentPageIndex = index;
        PageInfo currentPage = pages.get(index);

        if (twoPageMode) {
            if (currentPage.isDoubleSpread()) {
                displayDoubleSpread(currentPage);
                currentlyShowingSpread = true;
            } else {
                if (currentlyShowingSpread) {
                    setupPageViews();
                }
                displayTwoPages(index);
                currentlyShowingSpread = false;
            }
        } else {
            pageView.setImage(currentPage.getImage());
            pageView.setScaleX(1.0);
            pageView.setScaleY(1.0);
            currentlyShowingSpread = false;

            String spreadIndicator = currentPage.isDoubleSpread() ? " [SPREAD]" : "";
            String progressIndicator = manga.getTotalPages() > 0 ?
                    String.format(" (%.1f%%)", (double)(index + 1) / manga.getTotalPages() * 100) : "";
            pageIndicator.setText(String.format("Page %d / %d%s%s",
                    index + 1, pages.size(), spreadIndicator, progressIndicator));
        }

        updateInteractionMode();
        if (pageSlider != null) {
            pageSlider.setValue(currentPageIndex + 1);
        }

        if (pageChanged) {
            onPageChanged();
        }
    }

    private void displayDoubleSpread(PageInfo spreadPage) {
        pageContainer.getChildren().clear();
        pageContainer.setSpacing(0);

        pageContainer.setScaleX(1.0);
        pageContainer.setScaleY(1.0);
        pageContainer.setTranslateX(0);
        pageContainer.setTranslateY(0);

        ImageView spreadView = new ImageView(spreadPage.getImage());
        spreadView.setPreserveRatio(true);
        spreadView.setSmooth(true);
        spreadView.setScaleX(1.0);
        spreadView.setScaleY(1.0);
        spreadView.setTranslateX(0);
        spreadView.setTranslateY(0);

        spreadView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
        spreadView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

        pageContainer.getChildren().add(spreadView);

        pageIndicator.setText(String.format("Page %d / %d [DOUBLE SPREAD]",
                currentPageIndex + 1, pages.size()));
    }

    private void displayTwoPages(int index) {
        if (pageViewRight != null) {
            pageViewRight.setImage(pages.get(index).getImage());
            pageViewRight.setScaleX(1.0);
            pageViewRight.setScaleY(1.0);
            pageViewRight.setTranslateX(0);
            pageViewRight.setTranslateY(0);
        }

        // Check if the next page exists and is NOT a double spread
        if (index + 1 < pages.size() && !pages.get(index + 1).isDoubleSpread() && pageViewLeft != null) {
            pageViewLeft.setImage(pages.get(index + 1).getImage());
            pageViewLeft.setScaleX(1.0);
            pageViewLeft.setScaleY(1.0);
            pageViewLeft.setTranslateX(0);
            pageViewLeft.setTranslateY(0);

            pageIndicator.setText(String.format("Pages %d-%d / %d",
                    index + 1, index + 2, pages.size()));
        } else {
            // Show only the single page if next page doesn't exist or is a double spread
            if (pageViewLeft != null) {
                pageViewLeft.setImage(null);
            }
            pageIndicator.setText(String.format("Page %d / %d",
                    index + 1, pages.size()));
        }
    }

    /**
     * Determine what the next page index should be when moving forward
     */
    private int getNextPageIndex(int currentIndex) {
        if (currentIndex >= pages.size() - 1) {
            return pages.size(); // Beyond end
        }

        PageInfo currentPage = pages.get(currentIndex);

        if (currentPage.isDoubleSpread()) {
            // From a spread, go to the next page
            return currentIndex + 1;
        } else {
            // From regular page(s), check if we're showing a pair
            if (currentIndex + 1 < pages.size() && !pages.get(currentIndex + 1).isDoubleSpread()) {
                // We're showing two pages, advance by 2
                return currentIndex + 2;
            } else {
                // We're showing just one page, advance by 1
                return currentIndex + 1;
            }
        }
    }

    /**
     * Determine what the previous page index should be when moving backward
     */
    private int getPreviousPageIndex(int currentIndex) {
        if (currentIndex <= 0) {
            return -1; // Before beginning
        }

        PageInfo currentPage = pages.get(currentIndex);

        if (currentPage.isDoubleSpread()) {
            // From a spread, we need to go back to what was displayed before
            return findPreviousDisplayIndex(currentIndex - 1);
        } else {
            // From regular page(s), check if we're showing a pair
            if (currentIndex + 1 < pages.size() && !pages.get(currentIndex + 1).isDoubleSpread()) {
                // We're showing two pages, need to find what was before this pair
                return findPreviousDisplayIndex(currentIndex - 1);
            } else {
                // We're showing just one page, go back by 1
                return findPreviousDisplayIndex(currentIndex - 1);
            }
        }
    }

    /**
     * Find the appropriate display index for the given page index
     * This determines the starting index for what should be displayed
     */
    private int findPreviousDisplayIndex(int pageIndex) {
        if (pageIndex < 0) {
            return -1;
        }

        if (pageIndex >= pages.size()) {
            pageIndex = pages.size() - 1;
        }

        PageInfo page = pages.get(pageIndex);

        if (page.isDoubleSpread()) {
            // If this page is a spread, display it
            return pageIndex;
        } else {
            // For regular pages, we want to show pairs when possible
            // Check if we can pair this page with the previous one
            if (pageIndex > 0 && !pages.get(pageIndex - 1).isDoubleSpread()) {
                // Previous page is also regular, so show the pair starting from previous
                return pageIndex - 1;
            } else {
                // Previous page is a spread or doesn't exist, show this page alone
                return pageIndex;
            }
        }
    }

    /**
     * Find the next non-spread page starting from the given index
     */
    private int findNextNonSpreadPage(int fromIndex) {
        for (int i = fromIndex + 1; i < pages.size(); i++) {
            if (!pages.get(i).isDoubleSpread()) {
                return i;
            }
        }
        return -1;
    }

    /**
     * Find the previous non-spread page starting from the given index
     */
    private int findPreviousNonSpreadPage(int fromIndex) {
        for (int i = fromIndex - 1; i >= 0; i--) {
            if (!pages.get(i).isDoubleSpread()) {
                return i;
            }
        }
        return -1;
    }

    private void nextPage() {
        int nextIndex = getNextPageIndex(currentPageIndex);

        if (nextIndex >= pages.size()) {
            if (!manga.isCompleted()) {
                manga.markAsCompleted();
                showCompletionDialog();
            }
            return;
        }

        displayPage(nextIndex);
    }

    private void previousPage() {
        int prevIndex = getPreviousPageIndex(currentPageIndex);

        if (prevIndex < 0) {
            return;
        }

        displayPage(prevIndex);
    }

    /**
     * Find the appropriate starting index for a pair that includes the given page index
     */
    private int findPairStart(int pageIndex) {
        if (pageIndex <= 0) {
            return 0;
        }

        // Check if the previous page exists and is not a spread
        if (pageIndex - 1 >= 0 && !pages.get(pageIndex - 1).isDoubleSpread()) {
            return pageIndex - 1;
        } else {
            return pageIndex;
        }
    }

    private void showCompletionDialog() {
        Alert completionAlert = new Alert(Alert.AlertType.INFORMATION);
        completionAlert.setTitle("Manga Completed!");
        completionAlert.setHeaderText("You've finished reading " + manga.getTitle());
        completionAlert.setContentText("This manga has been marked as completed in your library.");

        ButtonType okButton = new ButtonType("OK");
        ButtonType resetButton = new ButtonType("Mark as Unread");

        completionAlert.getButtonTypes().setAll(okButton, resetButton);

        completionAlert.showAndWait().ifPresent(result -> {
            if (result == resetButton) {
                manga.resetProgress();
                displayPage(0);
            }
        });
    }

    private void showPageModeDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Page View Settings");
        dialog.setHeaderText("Configure page display mode");
        dialog.initOwner(viewerStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        ToggleGroup modeGroup = new ToggleGroup();
        RadioButton singlePageRb = new RadioButton("Single Page");
        RadioButton twoPageRb = new RadioButton("Two Page (Manga Style)");
        singlePageRb.setToggleGroup(modeGroup);
        twoPageRb.setToggleGroup(modeGroup);

        if (twoPageMode) {
            twoPageRb.setSelected(true);
        } else {
            singlePageRb.setSelected(true);
        }

        CheckBox bufferCheckbox = new CheckBox("Show cover alone (shift page pairs by 1)");
        bufferCheckbox.setSelected(pageBuffer);
        bufferCheckbox.setDisable(!twoPageMode);

        CheckBox swapOrderCheckbox = new CheckBox("Swap page order (left ↔ right)");
        swapOrderCheckbox.setSelected(swapPageOrder);
        swapOrderCheckbox.setDisable(!twoPageMode);

        modeGroup.selectedToggleProperty().addListener((obs, old, newVal) -> {
            boolean isTwoPage = (newVal == twoPageRb);
            bufferCheckbox.setDisable(!isTwoPage);
            swapOrderCheckbox.setDisable(!isTwoPage);
        });

        Label infoLabel = new Label("Two-page mode displays pages right-to-left (manga style).\n" +
                "Page buffer shows the first page (cover) alone, then pairs pages 1-2, 3-4, etc.\n" +
                "Swap page order reverses the left-right positioning of pages.\n" +
                "Press 'W' while viewing to toggle page buffer on the fly.\n\n" +
                "Zoom Controls:\n" +
                "• Scroll wheel or trackpad to zoom in/out\n" +
                "• Drag to pan when zoomed in\n" +
                "• Press 'R' to reset zoom\n" +
                "• Press '+' or '-' to zoom in/out\n\n" +
                "Note: Double-page spreads are automatically detected and displayed\n" +
                "as single images even in two-page mode.");
        infoLabel.setWrapText(true);
        infoLabel.setStyle("-fx-text-fill: #a0a0a0; -fx-font-size: 11px;");

        grid.add(new Label("Display Mode:"), 0, 0);
        grid.add(singlePageRb, 1, 0);
        grid.add(twoPageRb, 1, 1);
        grid.add(new Separator(), 0, 2, 2, 1);
        grid.add(bufferCheckbox, 0, 3, 2, 1);
        grid.add(swapOrderCheckbox, 0, 4, 2, 1);
        grid.add(new Separator(), 0, 5, 2, 1);
        grid.add(infoLabel, 0, 6, 2, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                boolean newTwoPageMode = twoPageRb.isSelected();
                boolean newPageBuffer = bufferCheckbox.isSelected();
                boolean newSwapOrder = swapOrderCheckbox.isSelected();

                if (newTwoPageMode != twoPageMode || newPageBuffer != pageBuffer || newSwapOrder != swapPageOrder) {
                    twoPageMode = newTwoPageMode;
                    pageBuffer = newPageBuffer;
                    swapPageOrder = newSwapOrder;

                    prefs.putBoolean(PREF_TWO_PAGE, twoPageMode);
                    prefs.putBoolean(PREF_PAGE_BUFFER, pageBuffer);
                    prefs.putBoolean(PREF_SWAP_PAGE_ORDER, swapPageOrder);

                    pageModeButton.setText(twoPageMode ? "📖" : "📄");
                    setupPageViews();
                    pageSlider.setBlockIncrement(twoPageMode ? 2 : 1);
                    displayPage(currentPageIndex);
                }
            }
        });
    }

    private void showColorPicker() {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle("Background Color");
        dialog.setHeaderText("Choose viewer background color");
        dialog.initOwner(viewerStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        String[] presetColors = {
                "#1a1a1a", "#000000", "#2b2b2b", "#404040",
                "#1a1a2e", "#16213e", "#0f3460", "#1b262c",
                "#222831", "#2d2d2d"
        };

        String[] colorNames = {
                "Dark Gray (Default)", "Pure Black", "Medium Gray", "Light Gray",
                "Dark Blue", "Navy", "Deep Blue", "Dark Teal",
                "Charcoal", "Neutral Gray"
        };

        ToggleGroup colorGroup = new ToggleGroup();

        for (int i = 0; i < presetColors.length; i++) {
            final String color = presetColors[i];
            RadioButton rb = new RadioButton(colorNames[i]);
            rb.setUserData(color);
            rb.setToggleGroup(colorGroup);

            if (color.equals(currentBgColor)) {
                rb.setSelected(true);
            }

            Label preview = new Label("   ");
            preview.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            preview.setPrefSize(30, 20);

            grid.add(rb, 0, i);
            grid.add(preview, 1, i);
        }

        TextField customColorField = new TextField();
        customColorField.setPromptText("#RRGGBB");
        Label customLabel = new Label("Custom:");

        grid.add(new Separator(), 0, presetColors.length, 2, 1);
        grid.add(customLabel, 0, presetColors.length + 1);
        grid.add(customColorField, 1, presetColors.length + 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.setResultConverter(dialogButton -> {
            if (dialogButton == ButtonType.OK) {
                if (!customColorField.getText().isEmpty()) {
                    return customColorField.getText();
                } else if (colorGroup.getSelectedToggle() != null) {
                    return (String) colorGroup.getSelectedToggle().getUserData();
                }
            }
            return null;
        });

        dialog.showAndWait().ifPresent(color -> {
            if (isValidColor(color)) {
                currentBgColor = color;
                viewArea.setStyle("-fx-background-color: " + currentBgColor + ";");
                prefs.put(PREF_BG_COLOR, currentBgColor);
            }
        });
    }

    private boolean isValidColor(String color) {
        try {
            Color.web(color);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void toggleFullscreen() {
        viewerStage.setFullScreen(!viewerStage.isFullScreen());
    }

    private void close() {
        saveCurrentProgress();
        if (progressSaveTimer != null) {
            progressSaveTimer.stop();
        }
        viewerStage.close();
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setContentText(message);
        alert.initOwner(viewerStage);
        alert.showAndWait();
    }

    public void show() {
        if (pages != null && !pages.isEmpty()) {
            viewerStage.show();
        }
    }

    // Getter for the stage to allow callbacks
    public Stage getViewerStage() {
        return viewerStage;
    }
}