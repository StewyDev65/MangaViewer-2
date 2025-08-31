package com.mangaviewer.view;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import javafx.stage.Modality;
import javafx.scene.paint.Color;

import com.mangaviewer.model.MangaItem;
import com.mangaviewer.util.CBZHandler;

import java.util.List;
import java.util.prefs.Preferences;

public class MangaViewer {
    private Stage viewerStage;
    private MangaItem manga;
    private List<Image> pages;
    private int currentPageIndex = 0;

    private BorderPane mainPane;
    private StackPane viewArea;
    private ImageView pageView;
    private Label pageIndicator;
    private Button backButton;
    private Button colorButton;

    private static final String PREF_BG_COLOR = "viewer_bg_color";
    private Preferences prefs = Preferences.userNodeForPackage(MangaViewer.class);
    private String currentBgColor;

    public MangaViewer(MangaItem manga, Stage parentStage) {
        this.manga = manga;
        this.viewerStage = new Stage();
        this.viewerStage.initOwner(parentStage);
        this.viewerStage.initModality(Modality.APPLICATION_MODAL);

        // Load saved background color
        currentBgColor = prefs.get(PREF_BG_COLOR, "#1a1a1a");

        loadPages();
        initializeViewer();
    }

    private void loadPages() {
        pages = CBZHandler.extractAllPages(manga.getFile());
        if (pages == null || pages.isEmpty()) {
            showError("Failed to load manga pages");
            return;
        }
    }

    private void initializeViewer() {
        mainPane = new BorderPane();
        mainPane.getStyleClass().add("viewer-container");

        // Create top bar
        HBox topBar = createTopBar();
        mainPane.setTop(topBar);

        // Create view area
        viewArea = new StackPane();
        viewArea.getStyleClass().add("viewer-area");
        viewArea.setStyle("-fx-background-color: " + currentBgColor + ";");
        viewArea.setAlignment(Pos.CENTER);

        // Create page view
        pageView = new ImageView();
        pageView.setPreserveRatio(true);
        pageView.setSmooth(true);
        pageView.getStyleClass().add("page-view");

        // Bind page view size to container
        pageView.fitWidthProperty().bind(viewArea.widthProperty().multiply(0.95));
        pageView.fitHeightProperty().bind(viewArea.heightProperty().multiply(0.95));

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

        // Stack pane with click areas and page
        HBox clickContainer = new HBox();
        clickContainer.setAlignment(Pos.CENTER);
        clickContainer.getChildren().addAll(leftClickArea, pageView, rightClickArea);
        HBox.setHgrow(pageView, Priority.ALWAYS);

        viewArea.getChildren().add(clickContainer);
        mainPane.setCenter(viewArea);

        // Create bottom bar with page indicator
        HBox bottomBar = createBottomBar();
        mainPane.setBottom(bottomBar);

        // Display first page
        displayPage(0);

        // Create scene
        Scene scene = new Scene(mainPane, 1000, 700);
        scene.getStylesheets().add(getClass().getResource("/styles/dark-theme.css").toExternalForm());

        // Add keyboard controls
        scene.setOnKeyPressed(e -> {
            KeyCode code = e.getCode();
            if (code == KeyCode.SPACE || code == KeyCode.LEFT || code == KeyCode.A) {
                nextPage();
            } else if (code == KeyCode.RIGHT || code == KeyCode.D) {
                previousPage();
            } else if (code == KeyCode.ESCAPE) {
                close();
            } else if (code == KeyCode.F) {
                toggleFullscreen();
            }
        });

        // Configure stage
        viewerStage.setTitle(manga.getTitle());
        viewerStage.setScene(scene);
        viewerStage.setMinWidth(600);
        viewerStage.setMinHeight(400);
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

        topBar.getChildren().addAll(backButton, titleLabel, spacer, colorButton, fullscreenButton);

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
        Slider pageSlider = new Slider(1, pages.size(), 1);
        pageSlider.getStyleClass().add("page-slider");
        pageSlider.setPrefWidth(300);
        pageSlider.setBlockIncrement(1);
        pageSlider.setMajorTickUnit(1);
        pageSlider.setMinorTickCount(0);
        pageSlider.setSnapToTicks(true);
        pageSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            displayPage(newVal.intValue() - 1);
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
        pageView.setImage(pages.get(index));
        pageIndicator.setText(String.format("Page %d / %d", index + 1, pages.size()));

        // Update slider if exists
        Scene scene = viewerStage.getScene();
        if (scene != null) {
            Slider slider = (Slider) scene.lookup(".page-slider");
            if (slider != null) {
                slider.setValue(index + 1);
            }
        }
    }

    private void nextPage() {
        if (currentPageIndex < pages.size() - 1) {
            displayPage(currentPageIndex + 1);
        }
    }

    private void previousPage() {
        if (currentPageIndex > 0) {
            displayPage(currentPageIndex - 1);
        }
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