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
import javafx.util.Duration;

import java.util.List;
import java.util.prefs.Preferences;

public class MangaViewer {
    private Stage viewerStage;
    private MangaItem manga;
    private List<PageInfo> pages;  // Changed from List<Image>
    private int currentPageIndex = 0;

    private BorderPane mainPane;
    private StackPane viewArea;
    private HBox pageContainer;
    private ImageView pageView;
    private ImageView pageViewLeft;  // For 2-page mode
    private ImageView pageViewRight; // For 2-page mode
    private Label pageIndicator;
    private Button backButton;
    private Button colorButton;
    private Button pageModeButton;
    private HBox topBar;
    private HBox bottomBar;
    private Slider pageSlider;

    private static final String PREF_BG_COLOR = "viewer_bg_color";
    private static final String PREF_TWO_PAGE = "viewer_two_page";
    private static final String PREF_PAGE_BUFFER = "viewer_page_buffer";
    private Preferences prefs = Preferences.userNodeForPackage(MangaViewer.class);
    private String currentBgColor;
    private boolean twoPageMode;
    private boolean pageBuffer; // Shifts pages by 1 in two-page mode

    private static final String PREF_SWAP_PAGE_ORDER = "viewer_swap_page_order";
    private boolean swapPageOrder; // New field for page order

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

    // Click areas for navigation (need to be disabled when zoomed)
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
    }

    private void loadPages() {
        // Load pages with page info for spread detection
        pages = CBZHandler.extractAllPagesWithInfo(manga.getFile());
        if (pages == null || pages.isEmpty()) {
            showError("Failed to load manga pages");
            return;
        }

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

        // Add click areas for navigation (create these BEFORE setupPageViews)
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

        // Create page views (after click areas are initialized)
        setupPageViews();

        // Create bottom bar with page indicator
        bottomBar = createBottomBar();
        mainPane.setBottom(bottomBar);

        // Display first page
        displayPage(0);

        // Create scene
        Scene scene = new Scene(mainPane, 1200, 800);
        scene.getStylesheets().add(getClass().getResource("/styles/dark-theme.css").toExternalForm());

        // Add scroll event handler for zoom
        scene.setOnScroll(this::handleScrollEvent);

        // Add keyboard controls - using KEY_PRESSED for better response
        scene.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            KeyCode code = e.getCode();

            if (viewerStage.isFullScreen() && code == KeyCode.ESCAPE) {
                // Exit fullscreen instead of closing
                viewerStage.setFullScreen(false);
                e.consume(); // Prevent default ESC behavior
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
                // Toggle page buffer (page shift) - only in two-page mode
                togglePageBuffer();
                e.consume();
            } else if (code == KeyCode.R) {
                // Reset zoom to default
                resetZoom();
                e.consume();
            } else if (code == KeyCode.PLUS || code == KeyCode.EQUALS) {
                // Zoom in
                zoomIn();
                e.consume();
            } else if (code == KeyCode.MINUS) {
                // Zoom out
                zoomOut();
                e.consume();
            }
        });

        // Configure stage
        viewerStage.setTitle(manga.getTitle());
        viewerStage.setScene(scene);
        viewerStage.setMinWidth(600);
        viewerStage.setMinHeight(400);

        // Handle fullscreen changes
        viewerStage.fullScreenProperty().addListener((obs, wasFullScreen, isFullScreen) -> {
            if (isFullScreen) {
                // Hide UI elements in fullscreen
                topBar.setVisible(false);
                topBar.setManaged(false);
                bottomBar.setVisible(false);
                bottomBar.setManaged(false);
            } else {
                // Show UI elements when not fullscreen
                topBar.setVisible(true);
                topBar.setManaged(true);
                bottomBar.setVisible(true);
                bottomBar.setManaged(true);
            }
        });
    }

    private void handleScrollEvent(ScrollEvent event) {
        if (event.isControlDown() || event.getDeltaY() != 0) {
            // Zoom functionality
            double zoomFactor = event.getDeltaY() > 0 ? 1 + ZOOM_STEP : 1 - ZOOM_STEP;

            // Calculate new zoom level
            double newZoom = currentZoomLevel * zoomFactor;
            newZoom = Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, newZoom));

            if (newZoom != currentZoomLevel) {
                // Calculate the mouse position relative to the image
                double mouseX = event.getX() - viewArea.getLayoutX() - viewArea.getWidth() / 2;
                double mouseY = event.getY() - viewArea.getLayoutY() - viewArea.getHeight() / 2;

                // Apply zoom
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
            // Handle two-page mode - apply zoom to the container instead of individual images
            pageContainer.setScaleX(currentZoomLevel);
            pageContainer.setScaleY(currentZoomLevel);

            // Adjust translation for zoom pivot point
            if (pivotX != 0 || pivotY != 0) {
                double deltaZoom = currentZoomLevel / (currentZoomLevel / zoom);
                imageTranslateX += pivotX * (1 - deltaZoom);
                imageTranslateY += pivotY * (1 - deltaZoom);
            }

            // Clamp and apply translation to container
            clampTranslationForTwoPage();
            pageContainer.setTranslateX(imageTranslateX);
            pageContainer.setTranslateY(imageTranslateY);

        } else {
            // Single page mode or spread - apply to individual image
            ImageView activeView = getCurrentImageView();
            if (activeView != null) {
                activeView.setScaleX(currentZoomLevel);
                activeView.setScaleY(currentZoomLevel);

                // Adjust translation for zoom pivot point
                if (pivotX != 0 || pivotY != 0) {
                    double deltaZoom = currentZoomLevel / (currentZoomLevel / zoom);
                    imageTranslateX += pivotX * (1 - deltaZoom);
                    imageTranslateY += pivotY * (1 - deltaZoom);

                    // Clamp translation to keep image visible
                    clampTranslation(activeView);

                    activeView.setTranslateX(imageTranslateX);
                    activeView.setTranslateY(imageTranslateY);
                }
            }
        }

        // Enable/disable dragging and click navigation based on zoom
        updateInteractionMode();
    }

    private ImageView getCurrentImageView() {
        if (currentlyShowingSpread || !twoPageMode) {
            // For spreads or single page mode, find the active image view
            for (javafx.scene.Node node : pageContainer.getChildren()) {
                if (node instanceof ImageView) {
                    return (ImageView) node;
                }
            }
            return pageView;
        } else {
            // For two-page mode, we'll handle both views separately
            return null;
        }
    }

    private void updateInteractionMode() {
        boolean zoomed = isZoomedIn();

        // Enable/disable click areas for navigation (with null checks)
        if (leftClickArea != null) {
            leftClickArea.setMouseTransparent(zoomed);
        }
        if (rightClickArea != null) {
            rightClickArea.setMouseTransparent(zoomed);
        }

        // Update cursor and drag handlers
        if (zoomed) {
            viewArea.setCursor(Cursor.MOVE);
            enableDragHandlers();
        } else {
            viewArea.setCursor(Cursor.DEFAULT);
            disableDragHandlers();
            // Reset translation when zoom is reset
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

            // Apply translation with clamping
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
            // Handle two-page mode - apply to container
            clampTranslationForTwoPage();
            pageContainer.setTranslateX(imageTranslateX);
            pageContainer.setTranslateY(imageTranslateY);
        } else {
            // Single page mode or spread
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

        // Get the container's bounds when scaled
        double containerWidth = pageContainer.getBoundsInLocal().getWidth();
        double containerHeight = pageContainer.getBoundsInLocal().getHeight();

        // Apply zoom scaling to get actual displayed size
        double scaledWidth = containerWidth * currentZoomLevel;
        double scaledHeight = containerHeight * currentZoomLevel;

        // Get viewport dimensions
        double viewportWidth = viewArea.getWidth();
        double viewportHeight = viewArea.getHeight();

        // Calculate maximum translation to keep content visible
        double maxTranslateX = Math.max(0, (scaledWidth - viewportWidth) / 2);
        double maxTranslateY = Math.max(0, (scaledHeight - viewportHeight) / 2);

        // Clamp translation
        imageTranslateX = Math.max(-maxTranslateX, Math.min(maxTranslateX, imageTranslateX));
        imageTranslateY = Math.max(-maxTranslateY, Math.min(maxTranslateY, imageTranslateY));
    }

    private void clampTranslation(ImageView imageView) {
        if (imageView == null || imageView.getImage() == null) return;

        // Get the scaled image dimensions
        double scaledWidth = imageView.getFitWidth() * currentZoomLevel;
        double scaledHeight = imageView.getFitHeight() * currentZoomLevel;

        // Get viewport dimensions
        double viewportWidth = viewArea.getWidth();
        double viewportHeight = viewArea.getHeight();

        // Calculate maximum translation to keep image visible
        double maxTranslateX = Math.max(0, (scaledWidth - viewportWidth) / 2);
        double maxTranslateY = Math.max(0, (scaledHeight - viewportHeight) / 2);

        // Clamp translation
        imageTranslateX = Math.max(-maxTranslateX, Math.min(maxTranslateX, imageTranslateX));
        imageTranslateY = Math.max(-maxTranslateY, Math.min(maxTranslateY, imageTranslateY));
    }

    private void resetTranslation() {
        imageTranslateX = 0;
        imageTranslateY = 0;

        // Reset container translation for two-page mode
        if (pageContainer != null) {
            pageContainer.setTranslateX(0);
            pageContainer.setTranslateY(0);
        }

        // Apply to all image views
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

        // Also reset any spread view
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
        // Create a brief overlay notification for zoom level
        Label zoomLabel = new Label(text);
        zoomLabel.setStyle("-fx-background-color: rgba(0,0,0,0.8); -fx-text-fill: white; " +
                "-fx-padding: 10 20 10 20; -fx-background-radius: 5; -fx-font-size: 14px;");

        // Position it at the top center of the view
        StackPane.setAlignment(zoomLabel, Pos.TOP_CENTER);
        StackPane.setMargin(zoomLabel, new Insets(50, 0, 0, 0));

        // Add to the view area
        viewArea.getChildren().add(zoomLabel);

        // Auto-hide after 1.5 seconds
        Timeline timeline = new Timeline(
                new KeyFrame(Duration.seconds(1.5), e -> {
                    viewArea.getChildren().remove(zoomLabel);
                })
        );
        timeline.play();
    }

    private void togglePageBuffer() {
        // Toggle the page buffer setting
        pageBuffer = !pageBuffer;

        // Save the preference
        prefs.putBoolean(PREF_PAGE_BUFFER, pageBuffer);

        // Reset zoom when changing page layout
        resetZoom();

        // Refresh the display to show the change
        displayPage(currentPageIndex);

        // Optional: Show a brief notification of the change
        showPageBufferToggleNotification();
    }

    private void showPageBufferToggleNotification() {
        // Create a brief overlay notification
        Label notification = new Label(pageBuffer ? "Page Buffer: ON" : "Page Buffer: OFF");
        notification.getStyleClass().add("page-buffer-notification");
        notification.setStyle("-fx-background-color: rgba(0,0,0,0.8); -fx-text-fill: white; " +
                "-fx-padding: 10 20 10 20; -fx-background-radius: 5; -fx-font-size: 14px;");

        // Position it at the top center of the view
        StackPane.setAlignment(notification, Pos.TOP_CENTER);
        StackPane.setMargin(notification, new Insets(50, 0, 0, 0));

        // Add to the view area
        viewArea.getChildren().add(notification);

        // Auto-hide after 2 seconds
        Timeline timeline = new Timeline(
                new KeyFrame(Duration.seconds(2), e -> {
                    viewArea.getChildren().remove(notification);
                })
        );
        timeline.play();
    }

    private void setupPageViews() {
        pageContainer.getChildren().clear();

        // Reset zoom and translation when changing page layout
        currentZoomLevel = 1.0;
        resetTranslation();

        // Reset container transformations
        pageContainer.setScaleX(1.0);
        pageContainer.setScaleY(1.0);
        pageContainer.setTranslateX(0);
        pageContainer.setTranslateY(0);

        if (twoPageMode) {
            // Two-page mode - manga style (right to left)
            pageViewRight = new ImageView();
            pageViewRight.setPreserveRatio(true);
            pageViewRight.setSmooth(true);
            pageViewRight.getStyleClass().add("page-view");

            pageViewLeft = new ImageView();
            pageViewLeft.setPreserveRatio(true);
            pageViewLeft.setSmooth(true);
            pageViewLeft.getStyleClass().add("page-view");

            // Bind sizes for two-page mode
            pageViewRight.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.47));
            pageViewRight.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));
            pageViewLeft.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.47));
            pageViewLeft.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

            // Reset individual image transformations
            pageViewRight.setScaleX(1.0);
            pageViewRight.setScaleY(1.0);
            pageViewRight.setTranslateX(0);
            pageViewRight.setTranslateY(0);
            pageViewLeft.setScaleX(1.0);
            pageViewLeft.setScaleY(1.0);
            pageViewLeft.setTranslateX(0);
            pageViewLeft.setTranslateY(0);

            // Add in order based on swap setting
            if (swapPageOrder) {
                pageContainer.getChildren().addAll(pageViewLeft, pageViewRight);
            } else {
                pageContainer.getChildren().addAll(pageViewRight, pageViewLeft);
            }
            pageContainer.setSpacing(10);
        } else {
            // Single page mode
            pageView = new ImageView();
            pageView.setPreserveRatio(true);
            pageView.setSmooth(true);
            pageView.getStyleClass().add("page-view");

            // Bind page view size to container
            pageView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
            pageView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

            // Reset transformations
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

        // Back button
        backButton = new Button("← Back");
        backButton.getStyleClass().add("back-button");
        backButton.setOnAction(e -> close());

        // Title label
        Label titleLabel = new Label(manga.getTitle());
        titleLabel.getStyleClass().add("viewer-title");
        titleLabel.setStyle("-fx-text-fill: #e0e0e0; -fx-font-size: 16px; -fx-font-weight: bold;");

        // Spacer
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Zoom controls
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

        // Page mode toggle button
        pageModeButton = new Button(twoPageMode ? "📖" : "📄");
        pageModeButton.getStyleClass().add("page-mode-button");
        pageModeButton.setTooltip(new Tooltip("Toggle 1/2 page view"));
        pageModeButton.setOnAction(e -> showPageModeDialog());

        // Background color button
        colorButton = new Button("🎨");
        colorButton.getStyleClass().add("color-button");
        colorButton.setTooltip(new Tooltip("Change background color"));
        colorButton.setOnAction(e -> showColorPicker());

        // Fullscreen button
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

        // Previous button
        Button prevButton = new Button("◀");
        prevButton.getStyleClass().add("nav-button");
        prevButton.setOnAction(e -> previousPage());

        // Page indicator
        pageIndicator = new Label();
        pageIndicator.getStyleClass().add("page-indicator");
        pageIndicator.setStyle("-fx-text-fill: #e0e0e0; -fx-font-size: 14px; -fx-padding: 0 20 0 20;");

        // Next button
        Button nextButton = new Button("▶");
        nextButton.getStyleClass().add("nav-button");
        nextButton.setOnAction(e -> nextPage());

        // Page slider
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

        // Reset zoom and translation when changing pages
        currentZoomLevel = 1.0;
        resetTranslation();

        currentPageIndex = index;
        PageInfo currentPage = pages.get(index);

        if (twoPageMode) {
            // Check if current page is a double-page spread
            if (currentPage.isDoubleSpread()) {
                // Display the spread alone, centered
                displayDoubleSpread(currentPage);
                currentlyShowingSpread = true;
            } else {
                // Ensure we're back in two-page mode if we were showing a spread
                if (currentlyShowingSpread) {
                    setupPageViews();
                }
                // Display normal two-page mode
                displayTwoPages(index);
                currentlyShowingSpread = false;
            }
        } else {
            // Single page mode - just display the page
            pageView.setImage(currentPage.getImage());
            pageView.setScaleX(1.0);
            pageView.setScaleY(1.0);
            currentlyShowingSpread = false;

            // Update indicator
            String spreadIndicator = currentPage.isDoubleSpread() ? " [SPREAD]" : "";
            pageIndicator.setText(String.format("Page %d / %d%s", index + 1, pages.size(), spreadIndicator));
        }

        // Update interaction mode and slider
        updateInteractionMode();
        if (pageSlider != null) {
            pageSlider.setValue(currentPageIndex + 1);
        }
    }

    private void displayDoubleSpread(PageInfo spreadPage) {
        // Clear container and recreate for spread display
        pageContainer.getChildren().clear();
        pageContainer.setSpacing(0);

        // Reset container transformations when showing spread
        pageContainer.setScaleX(1.0);
        pageContainer.setScaleY(1.0);
        pageContainer.setTranslateX(0);
        pageContainer.setTranslateY(0);

        // Create a new ImageView for the spread
        ImageView spreadView = new ImageView(spreadPage.getImage());
        spreadView.setPreserveRatio(true);
        spreadView.setSmooth(true);
        spreadView.setScaleX(1.0);
        spreadView.setScaleY(1.0);
        spreadView.setTranslateX(0);
        spreadView.setTranslateY(0);

        // Bind to use more of the available width for the spread
        spreadView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
        spreadView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

        // Add spread to container
        pageContainer.getChildren().add(spreadView);

        // Update indicator
        pageIndicator.setText(String.format("Page %d / %d [DOUBLE SPREAD]",
                currentPageIndex + 1, pages.size()));
    }

    private void displayTwoPages(int index) {
        // Calculate which pages to show, accounting for spreads that came before
        int effectivePageCount = 0;
        int targetEffectiveIndex = -1;

        // Count how many "effective" pages come before this index
        for (int i = 0; i <= index && i < pages.size(); i++) {
            if (pages.get(i).isDoubleSpread()) {
                // A spread counts as 2 pages for pairing purposes
                effectivePageCount += 2;
            } else {
                effectivePageCount++;
            }
            if (i == index) {
                targetEffectiveIndex = effectivePageCount - 1;
            }
        }

        int leftIndex, rightIndex;

        if (pageBuffer) {
            // With buffer: first page alone, then pairs
            if (index == 0) {
                rightIndex = 0;
                leftIndex = -1;
            } else {
                // Calculate proper pairing with buffer, accounting for spreads
                if (targetEffectiveIndex % 2 == 0) {
                    // This should be a right page
                    rightIndex = index;
                    leftIndex = findNextNonSpreadPage(index);
                } else {
                    // This should be a left page, find the previous page
                    rightIndex = findPreviousNonSpreadPage(index);
                    leftIndex = index;
                    if (rightIndex >= 0) {
                        currentPageIndex = rightIndex;
                    }
                }
            }
        } else {
            // Without buffer: normal pairing but account for spreads
            if (targetEffectiveIndex % 2 == 0) {
                // Even effective index - should be right page
                rightIndex = index;
                leftIndex = findNextNonSpreadPage(index);
            } else {
                // Odd effective index - should be left page
                rightIndex = findPreviousNonSpreadPage(index);
                leftIndex = index;
                if (rightIndex >= 0) {
                    currentPageIndex = rightIndex;
                }
            }
        }

        // Set right page (first in reading order)
        if (rightIndex >= 0 && rightIndex < pages.size()) {
            pageViewRight.setImage(pages.get(rightIndex).getImage());
            // Ensure individual image transformations are reset
            pageViewRight.setScaleX(1.0);
            pageViewRight.setScaleY(1.0);
            pageViewRight.setTranslateX(0);
            pageViewRight.setTranslateY(0);
        } else {
            pageViewRight.setImage(null);
        }

        // Set left page (second in reading order)
        if (leftIndex >= 0 && leftIndex < pages.size()) {
            pageViewLeft.setImage(pages.get(leftIndex).getImage());
            // Ensure individual image transformations are reset
            pageViewLeft.setScaleX(1.0);
            pageViewLeft.setScaleY(1.0);
            pageViewLeft.setTranslateX(0);
            pageViewLeft.setTranslateY(0);
        } else {
            pageViewLeft.setImage(null);
        }

        // Update indicator
        if (leftIndex >= 0 && leftIndex < pages.size()) {
            pageIndicator.setText(String.format("Pages %d-%d / %d",
                    rightIndex + 1, leftIndex + 1, pages.size()));
        } else {
            pageIndicator.setText(String.format("Page %d / %d",
                    rightIndex + 1, pages.size()));
        }
    }

    private int findNextNonSpreadPage(int fromIndex) {
        for (int i = fromIndex + 1; i < pages.size(); i++) {
            if (!pages.get(i).isDoubleSpread()) {
                return i;
            }
        }
        return -1;
    }

    private int findPreviousNonSpreadPage(int fromIndex) {
        for (int i = fromIndex - 1; i >= 0; i--) {
            if (!pages.get(i).isDoubleSpread()) {
                return i;
            }
        }
        return -1;
    }

    private void nextPage() {
        if (currentPageIndex >= pages.size() - 1) {
            return;
        }

        if (twoPageMode) {
            PageInfo currentPage = pages.get(currentPageIndex);

            if (currentPage.isDoubleSpread()) {
                // Just move to the next page after the spread
                displayPage(currentPageIndex + 1);
            } else {
                // Find the next logical page/spread to display
                // Check if there's a paired page currently showing
                int nextIndex = findNextNonSpreadPage(currentPageIndex);

                if (nextIndex != -1 && nextIndex < pages.size()) {
                    // Check if there's a spread between current and next regular page
                    for (int i = currentPageIndex + 1; i < nextIndex; i++) {
                        if (pages.get(i).isDoubleSpread()) {
                            displayPage(i);
                            return;
                        }
                    }
                    // Move to the next pair
                    displayPage(nextIndex + 1 < pages.size() ? nextIndex + 1 : nextIndex);
                } else {
                    // Check if next immediate page is a spread
                    if (currentPageIndex + 1 < pages.size()) {
                        displayPage(currentPageIndex + 1);
                    }
                }
            }
        } else {
            displayPage(currentPageIndex + 1);
        }
    }

    private void previousPage() {
        if (currentPageIndex <= 0) {
            return;
        }

        if (twoPageMode) {
            PageInfo currentPage = pages.get(currentPageIndex);

            if (currentPage.isDoubleSpread()) {
                // Go back to the page before the spread
                displayPage(currentPageIndex - 1);
            } else {
                // Need to go back to previous pair or spread
                // First check if previous page is a spread
                if (currentPageIndex > 0 && pages.get(currentPageIndex - 1).isDoubleSpread()) {
                    displayPage(currentPageIndex - 1);
                } else {
                    // Go back by finding the previous pair start
                    int prevIndex = findPreviousNonSpreadPage(currentPageIndex);
                    if (prevIndex >= 0) {
                        // Check for spreads between
                        for (int i = currentPageIndex - 1; i > prevIndex; i--) {
                            if (pages.get(i).isDoubleSpread()) {
                                displayPage(i);
                                return;
                            }
                        }
                        // Go to previous pair
                        int prevPairStart = findPreviousNonSpreadPage(prevIndex);
                        displayPage(prevPairStart >= 0 ? prevPairStart : 0);
                    } else {
                        displayPage(0);
                    }
                }
            }
        } else {
            displayPage(currentPageIndex - 1);
        }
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

        // Page mode toggle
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

        // Page buffer checkbox (only for two-page mode)
        CheckBox bufferCheckbox = new CheckBox("Show cover alone (shift page pairs by 1)");
        bufferCheckbox.setSelected(pageBuffer);
        bufferCheckbox.setDisable(!twoPageMode);

        // Page order swap checkbox (only for two-page mode)
        CheckBox swapOrderCheckbox = new CheckBox("Swap page order (left ↔ right)");
        swapOrderCheckbox.setSelected(swapPageOrder);
        swapOrderCheckbox.setDisable(!twoPageMode);

        // Enable/disable checkboxes based on mode selection
        modeGroup.selectedToggleProperty().addListener((obs, old, newVal) -> {
            boolean isTwoPage = (newVal == twoPageRb);
            bufferCheckbox.setDisable(!isTwoPage);
            swapOrderCheckbox.setDisable(!isTwoPage);
        });

        // Info label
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

                    // Save preferences
                    prefs.putBoolean(PREF_TWO_PAGE, twoPageMode);
                    prefs.putBoolean(PREF_PAGE_BUFFER, pageBuffer);
                    prefs.putBoolean(PREF_SWAP_PAGE_ORDER, swapPageOrder);

                    // Update button icon
                    pageModeButton.setText(twoPageMode ? "📖" : "📄");

                    // Rebuild page views with new order
                    setupPageViews();

                    // Update slider settings
                    pageSlider.setBlockIncrement(twoPageMode ? 2 : 1);

                    // Refresh display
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

        // Preset colors
        String[] presetColors = {
                "#1a1a1a", // Dark gray (default)
                "#000000", // Black
                "#2b2b2b", // Medium gray
                "#404040", // Light gray
                "#1a1a2e", // Dark blue
                "#16213e", // Navy
                "#0f3460", // Deep blue
                "#1b262c", // Dark teal
                "#222831", // Charcoal
                "#2d2d2d"  // Neutral gray
        };

        String[] colorNames = {
                "Dark Gray (Default)",
                "Pure Black",
                "Medium Gray",
                "Light Gray",
                "Dark Blue",
                "Navy",
                "Deep Blue",
                "Dark Teal",
                "Charcoal",
                "Neutral Gray"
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

            // Color preview
            Label preview = new Label("   ");
            preview.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            preview.setPrefSize(30, 20);

            grid.add(rb, 0, i);
            grid.add(preview, 1, i);
        }

        // Custom color field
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
}