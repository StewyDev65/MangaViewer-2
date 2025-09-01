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
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.scene.paint.Color;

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

        // Create page views
        setupPageViews();

        // Add click areas for navigation
        Region leftClickArea = new Region();
        leftClickArea.setPrefWidth(300);
        leftClickArea.setMaxHeight(Double.MAX_VALUE);
        leftClickArea.setStyle("-fx-background-color: transparent;");
        leftClickArea.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                nextPage();
            }
        });

        Region rightClickArea = new Region();
        rightClickArea.setPrefWidth(300);
        rightClickArea.setMaxHeight(Double.MAX_VALUE);
        rightClickArea.setStyle("-fx-background-color: transparent;");
        rightClickArea.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY) {
                previousPage();
            }
        });

        // Stack pane with click areas and page container
        HBox clickContainer = new HBox();
        clickContainer.setAlignment(Pos.CENTER);
        clickContainer.getChildren().addAll(leftClickArea, pageContainer, rightClickArea);
        HBox.setHgrow(pageContainer, Priority.ALWAYS);

        viewArea.getChildren().add(clickContainer);
        mainPane.setCenter(viewArea);

        // Create bottom bar with page indicator
        bottomBar = createBottomBar();
        mainPane.setBottom(bottomBar);

        // Display first page
        displayPage(0);

        // Create scene
        Scene scene = new Scene(mainPane, 1200, 800);
        scene.getStylesheets().add(getClass().getResource("/styles/dark-theme.css").toExternalForm());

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

    private void togglePageBuffer() {
        // Toggle the page buffer setting
        pageBuffer = !pageBuffer;

        // Save the preference
        prefs.putBoolean(PREF_PAGE_BUFFER, pageBuffer);

        // Adjust current page index for the new mode
        if (!pageBuffer) {
            // Switching to normal mode - snap to even page
            currentPageIndex = (currentPageIndex / 2) * 2;
        } else {
            // Switching to buffer mode - adjust for cover page offset
            if (currentPageIndex > 0) {
                if (currentPageIndex > 1) {
                    currentPageIndex = ((currentPageIndex - 1) / 2) * 2 + 1;
                }
            }
        }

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

            pageContainer.getChildren().add(pageView);
        }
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

        topBar.getChildren().addAll(backButton, titleLabel, spacer, pageModeButton, colorButton, fullscreenButton);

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

        currentPageIndex = index;
        PageInfo currentPage = pages.get(index);

        if (twoPageMode) {
            // Check if current page is a double-page spread
            if (currentPage.isDoubleSpread()) {
                // Display the spread alone, centered
                displayDoubleSpread(currentPage);
            } else {
                // Display normal two-page mode
                displayTwoPages(index);
            }
        } else {
            // Single page mode - just display the page
            pageView.setImage(currentPage.getImage());

            // Update indicator
            String spreadIndicator = currentPage.isDoubleSpread() ? " [SPREAD]" : "";
            pageIndicator.setText(String.format("Page %d / %d%s", index + 1, pages.size(), spreadIndicator));
        }

        // Update slider
        if (pageSlider != null) {
            pageSlider.setValue(currentPageIndex + 1);
        }
    }

    private void displayDoubleSpread(PageInfo spreadPage) {
        // Clear both views first
        pageViewRight.setImage(null);
        pageViewLeft.setImage(null);

        // Temporarily adjust the page container for centered spread display
        pageContainer.setSpacing(0);

        // Create a temporary ImageView for the spread
        ImageView spreadView = new ImageView(spreadPage.getImage());
        spreadView.setPreserveRatio(true);
        spreadView.setSmooth(true);

        // Bind to use more of the available width for the spread
        spreadView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
        spreadView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

        // Clear container and add spread
        pageContainer.getChildren().clear();
        pageContainer.getChildren().add(spreadView);

        // Update indicator
        pageIndicator.setText(String.format("Page %d / %d [DOUBLE SPREAD]",
                currentPageIndex + 1, pages.size()));
    }

    private void displayTwoPages(int index) {
        // Restore normal two-page setup if needed
        if (pageContainer.getChildren().size() == 1) {
            setupPageViews();
        }

        int leftIndex, rightIndex;

        // Skip if the next page in the pair would be a double-spread
        // This prevents a spread from appearing as the second page
        if (pageBuffer) {
            // With buffer: first page alone, then pairs shifted by 1
            if (index == 0) {
                // First page displays alone on the right
                rightIndex = 0;
                leftIndex = -1; // No left page
            } else {
                // Adjust for spreads
                rightIndex = index;
                leftIndex = index + 1;

                // Check if left page would be a spread
                if (leftIndex < pages.size() && pages.get(leftIndex).isDoubleSpread()) {
                    leftIndex = -1; // Don't show the spread as second page
                }
            }
        } else {
            // Without buffer: normal two-page spread [0-1], [2-3], [4-5], etc.
            if (index % 2 == 0) {
                rightIndex = index;
                leftIndex = index + 1;
            } else {
                rightIndex = index - 1;
                leftIndex = index;
                currentPageIndex = index - 1; // Adjust to even page
            }

            // Check if either page is a spread and handle accordingly
            if (rightIndex >= 0 && rightIndex < pages.size() && pages.get(rightIndex).isDoubleSpread()) {
                // Right page is a spread - display it alone
                displayDoubleSpread(pages.get(rightIndex));
                return;
            }
            if (leftIndex >= 0 && leftIndex < pages.size() && pages.get(leftIndex).isDoubleSpread()) {
                // Left page would be a spread - don't show it
                leftIndex = -1;
            }
        }

        // Set right page (first in reading order)
        if (rightIndex >= 0 && rightIndex < pages.size()) {
            pageViewRight.setImage(pages.get(rightIndex).getImage());
        } else {
            pageViewRight.setImage(null);
        }

        // Set left page (second in reading order)
        if (leftIndex >= 0 && leftIndex < pages.size()) {
            pageViewLeft.setImage(pages.get(leftIndex).getImage());
        } else {
            pageViewLeft.setImage(null);
        }

        // Update indicator for two-page mode
        if (leftIndex >= 0 && leftIndex < pages.size()) {
            pageIndicator.setText(String.format("Pages %d-%d / %d",
                    rightIndex + 1, leftIndex + 1, pages.size()));
        } else {
            pageIndicator.setText(String.format("Page %d / %d",
                    rightIndex + 1, pages.size()));
        }
    }

    private void nextPage() {
        if (twoPageMode) {
            // In two-page mode, need to handle spreads specially
            int nextIndex = findNextPageIndex(currentPageIndex);
            if (nextIndex < pages.size()) {
                displayPage(nextIndex);
            }
        } else {
            if (currentPageIndex < pages.size() - 1) {
                displayPage(currentPageIndex + 1);
            }
        }
    }

    private void previousPage() {
        if (twoPageMode) {
            // In two-page mode, need to handle spreads specially
            int prevIndex = findPreviousPageIndex(currentPageIndex);
            if (prevIndex >= 0) {
                displayPage(prevIndex);
            }
        } else {
            if (currentPageIndex > 0) {
                displayPage(currentPageIndex - 1);
            }
        }
    }

    private int findNextPageIndex(int currentIndex) {
        // If current page is a spread, just go to next page
        if (currentIndex < pages.size() && pages.get(currentIndex).isDoubleSpread()) {
            return currentIndex + 1;
        }

        // In two-page mode without buffer
        if (!pageBuffer) {
            // Check if next would be a spread
            int nextIndex = currentIndex + 2;

            // But if the immediate next page is a spread, go to it
            if (currentIndex + 1 < pages.size() && pages.get(currentIndex + 1).isDoubleSpread()) {
                return currentIndex + 1;
            }

            return Math.min(nextIndex, pages.size() - 1);
        } else {
            // With buffer mode
            if (currentIndex == 0) {
                return 1; // From cover to first spread
            }

            // Check for spreads
            if (currentIndex + 1 < pages.size() && pages.get(currentIndex + 1).isDoubleSpread()) {
                return currentIndex + 1;
            }

            return Math.min(currentIndex + 2, pages.size() - 1);
        }
    }

    private int findPreviousPageIndex(int currentIndex) {
        // If we're at a spread, go back appropriately
        if (currentIndex > 0 && pages.get(currentIndex).isDoubleSpread()) {
            // Go to the page before the spread
            return currentIndex - 1;
        }

        // In two-page mode without buffer
        if (!pageBuffer) {
            int prevIndex = Math.max(0, currentIndex - 2);

            // Check if we're skipping over a spread
            if (currentIndex - 1 >= 0 && pages.get(currentIndex - 1).isDoubleSpread()) {
                return currentIndex - 1;
            }

            return prevIndex;
        } else {
            // With buffer mode
            if (currentIndex == 1) {
                return 0; // Back to cover
            }

            // Check for spreads
            if (currentIndex - 1 >= 0 && pages.get(currentIndex - 1).isDoubleSpread()) {
                return currentIndex - 1;
            }

            return Math.max(0, currentIndex - 2);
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