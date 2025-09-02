package com.mangaviewer.controller;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import javafx.scene.input.MouseButton;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import com.mangaviewer.model.*;
import com.mangaviewer.view.MangaCard;
import com.mangaviewer.view.MangaViewer;
import com.mangaviewer.util.CBZHandler;
import com.mangaviewer.util.DataPersistence;

import java.io.File;
import java.util.List;
import java.util.Stack;
import java.util.Optional;
import java.util.prefs.Preferences;

public class LibraryController {
    private Stage primaryStage;
    private BorderPane mainView;
    private ScrollPane scrollPane;
    private TilePane gridView;
    private MenuBar menuBar;
    private ObservableList<MangaItem> currentLibrary;
    private ObservableList<MangaItem> mainLibrary;
    private Stack<MangaSeries> navigationStack;
    private Button backButton;
    private HBox topBar;

    private Slider sizeSlider;
    private Button librarySettingsButton;
    private Button progressButton;
    private Preferences prefs = Preferences.userNodeForPackage(LibraryController.class);

    private static final String PREF_CARD_SIZE = "library_card_size";
    private static final String PREF_LIBRARY_BG = "library_bg_color";
    private static final String PREF_CARD_BG = "library_card_bg_color";
    private static final String PREF_TEXT_COLOR = "library_text_color";
    private static final String PREF_HOVER_COLOR = "library_hover_color";

    private double currentCardSize;
    private String currentLibraryBg;
    private String currentCardBg;
    private String currentTextColor;
    private String currentHoverColor;

    public LibraryController(Stage stage) {
        this.primaryStage = stage;
        this.mainLibrary = FXCollections.observableArrayList();
        this.currentLibrary = mainLibrary;
        this.navigationStack = new Stack<>();
        initializeView();
    }

    private void initializeView() {
        mainView = new BorderPane();
        mainView.getStyleClass().add("main-container");

        // Load preferences
        loadPreferences();

        // Create top bar with menu, back button, and new controls
        topBar = new HBox();
        topBar.getStyleClass().add("top-bar");
        topBar.setAlignment(Pos.CENTER_LEFT);
        topBar.setSpacing(10);
        topBar.setPadding(new Insets(5));

        // Create menu bar
        menuBar = createMenuBar();

        // Create back button (initially hidden)
        backButton = new Button("← Back");
        backButton.getStyleClass().add("back-button");
        backButton.setVisible(false);
        backButton.setManaged(false);
        backButton.setOnAction(e -> navigateBack());

        // Create spacer
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        // Create reading progress button
        progressButton = new Button("📊");
        progressButton.getStyleClass().add("progress-button");
        progressButton.setTooltip(new Tooltip("Reading Progress"));
        progressButton.setOnAction(e -> showProgressDialog());

        // Create size slider
        sizeSlider = new Slider(0.5, 2.0, currentCardSize);
        sizeSlider.getStyleClass().add("size-slider");
        sizeSlider.setPrefWidth(120);
        sizeSlider.setShowTickMarks(true);
        sizeSlider.setShowTickLabels(false);
        sizeSlider.setMajorTickUnit(0.5);
        sizeSlider.setMinorTickCount(1);
        sizeSlider.setSnapToTicks(false);
        sizeSlider.valueProperty().addListener((obs, oldVal, newVal) -> {
            currentCardSize = newVal.doubleValue();
            prefs.putDouble(PREF_CARD_SIZE, currentCardSize);
            updateCardSizes();
        });

        Label sizeLabel = new Label("Size:");
        sizeLabel.getStyleClass().add("control-label");

        // Create library settings button
        librarySettingsButton = new Button("🎨");
        librarySettingsButton.getStyleClass().add("library-settings-button");
        librarySettingsButton.setTooltip(new Tooltip("Library Theme Settings"));
        librarySettingsButton.setOnAction(e -> showLibrarySettingsDialog());

        topBar.getChildren().addAll(backButton, menuBar, spacer, progressButton, sizeLabel, sizeSlider, librarySettingsButton);
        mainView.setTop(topBar);

        // Create grid view for manga items
        gridView = new TilePane();
        gridView.getStyleClass().add("grid-view");
        gridView.setPadding(new Insets(20));
        gridView.setHgap(20);
        gridView.setVgap(20);
        gridView.setPrefColumns(5);
        gridView.setAlignment(Pos.TOP_LEFT);

        // Wrap in scroll pane
        scrollPane = new ScrollPane(gridView);
        scrollPane.getStyleClass().add("scroll-pane");
        scrollPane.setFitToWidth(true);
        scrollPane.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollPane.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        mainView.setCenter(scrollPane);

        // Apply current theme
        applyLibraryTheme();
    }

    private void showProgressDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Reading Progress");
        dialog.setHeaderText("Your manga reading statistics");
        dialog.initOwner(primaryStage);

        VBox content = new VBox(15);
        content.setPadding(new Insets(20));

        // Calculate statistics
        int totalManga = 0;
        int completedManga = 0;
        int inProgressManga = 0;
        int unreadManga = 0;
        double totalProgress = 0.0;

        for (MangaItem item : mainLibrary) {
            if (item instanceof MangaSeries) {
                MangaSeries series = (MangaSeries) item;
                for (MangaItem seriesManga : series.getMangaFiles()) {
                    totalManga++;
                    if (seriesManga.isCompleted()) {
                        completedManga++;
                        totalProgress += 1.0;
                    } else if (seriesManga.hasBeenRead()) {
                        inProgressManga++;
                        totalProgress += seriesManga.getReadingProgress();
                    } else {
                        unreadManga++;
                    }
                }
            } else {
                totalManga++;
                if (item.isCompleted()) {
                    completedManga++;
                    totalProgress += 1.0;
                } else if (item.hasBeenRead()) {
                    inProgressManga++;
                    totalProgress += item.getReadingProgress();
                } else {
                    unreadManga++;
                }
            }
        }

        double averageProgress = totalManga > 0 ? (totalProgress / totalManga) * 100 : 0;

        // Create statistics labels
        Label totalLabel = new Label("Total Manga: " + totalManga);
        Label completedLabel = new Label("Completed: " + completedManga + String.format(" (%.1f%%)",
                totalManga > 0 ? (double) completedManga / totalManga * 100 : 0));
        Label inProgressLabel = new Label("In Progress: " + inProgressManga + String.format(" (%.1f%%)",
                totalManga > 0 ? (double) inProgressManga / totalManga * 100 : 0));
        Label unreadLabel = new Label("Unread: " + unreadManga + String.format(" (%.1f%%)",
                totalManga > 0 ? (double) unreadManga / totalManga * 100 : 0));
        Label averageLabel = new Label(String.format("Average Progress: %.1f%%", averageProgress));

        // Style the labels
        String labelStyle = "-fx-font-size: 14px; -fx-text-fill: #e0e0e0;";
        totalLabel.setStyle(labelStyle + " -fx-font-weight: bold;");
        completedLabel.setStyle(labelStyle);
        inProgressLabel.setStyle(labelStyle);
        unreadLabel.setStyle(labelStyle);
        averageLabel.setStyle(labelStyle + " -fx-font-weight: bold;");

        // Add buttons for progress actions
        HBox buttonBox = new HBox(10);
        buttonBox.setAlignment(Pos.CENTER);

        Button resetAllButton = new Button("Reset All Progress");
        resetAllButton.setOnAction(e -> {
            Alert confirmReset = new Alert(Alert.AlertType.CONFIRMATION);
            confirmReset.setTitle("Reset Progress");
            confirmReset.setHeaderText("Reset all reading progress?");
            confirmReset.setContentText("This will mark all manga as unread and remove all progress. This cannot be undone.");

            confirmReset.showAndWait().ifPresent(result -> {
                if (result == ButtonType.OK) {
                    resetAllProgress();
                    dialog.close();
                    showProgressDialog(); // Reopen with updated stats
                }
            });
        });

        Button refreshButton = new Button("Refresh");
        refreshButton.setOnAction(e -> {
            dialog.close();
            showProgressDialog(); // Reopen with updated stats
        });

        buttonBox.getChildren().addAll(refreshButton, resetAllButton);

        content.getChildren().addAll(
                totalLabel,
                new Separator(),
                completedLabel,
                inProgressLabel,
                unreadLabel,
                new Separator(),
                averageLabel,
                new Separator(),
                buttonBox
        );

        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        dialog.showAndWait();
    }

    private void resetAllProgress() {
        for (MangaItem item : mainLibrary) {
            if (item instanceof MangaSeries) {
                MangaSeries series = (MangaSeries) item;
                for (MangaItem seriesManga : series.getMangaFiles()) {
                    seriesManga.resetProgress();
                }
            } else {
                item.resetProgress();
            }
        }

        // Refresh all cards to show updated progress
        refreshAllCards();

        // Save the changes
        DataPersistence.saveLibrary(this);

        Alert success = new Alert(Alert.AlertType.INFORMATION);
        success.setTitle("Progress Reset");
        success.setHeaderText(null);
        success.setContentText("All reading progress has been reset.");
        success.showAndWait();
    }

    private void refreshAllCards() {
        for (javafx.scene.Node node : gridView.getChildren()) {
            if (node instanceof MangaCard) {
                MangaCard card = (MangaCard) node;
                card.refreshProgress();
            }
        }
    }

    private void loadPreferences() {
        currentCardSize = prefs.getDouble(PREF_CARD_SIZE, 1.0);
        currentLibraryBg = prefs.get(PREF_LIBRARY_BG, "#1a1a1a");
        currentCardBg = prefs.get(PREF_CARD_BG, "#252525");
        currentTextColor = prefs.get(PREF_TEXT_COLOR, "#e0e0e0");
        currentHoverColor = prefs.get(PREF_HOVER_COLOR, "#2a2a2a");
    }

    private void updateCardSizes() {
        for (javafx.scene.Node node : gridView.getChildren()) {
            if (node instanceof MangaCard) {
                MangaCard card = (MangaCard) node;
                card.setCardSize(currentCardSize);
            }
        }
    }

    private void applyLibraryTheme() {
        // Apply background color to main view and all child components
        String bgStyle = "-fx-background-color: " + currentLibraryBg + ";";

        // Apply to main container
        mainView.setStyle(bgStyle);

        // Apply to scroll pane and its viewport
        scrollPane.setStyle(bgStyle + " -fx-background: " + currentLibraryBg + ";");

        // Apply to grid view
        gridView.setStyle(bgStyle);

        // Apply to top bar if needed (keep its original styling but update background)
        topBar.setStyle("-fx-background-color: #252525; -fx-border-color: #333333; -fx-border-width: 0 0 1 0; -fx-padding: 5px;");

        // Update all existing cards
        updateCardThemes();

        // Force a layout refresh
        mainView.autosize();
        scrollPane.autosize();
        gridView.autosize();
    }

    public void updateMainSceneBackground() {
        // Update the main scene background
        if (primaryStage != null && primaryStage.getScene() != null) {
            primaryStage.getScene().setFill(javafx.scene.paint.Color.web(currentLibraryBg));

            // Update root container
            if (primaryStage.getScene().getRoot() instanceof BorderPane) {
                BorderPane root = (BorderPane) primaryStage.getScene().getRoot();
                root.setStyle("-fx-background-color: " + currentLibraryBg + ";");
            }
        }
    }

    private void updateCardThemes() {
        for (javafx.scene.Node node : gridView.getChildren()) {
            if (node instanceof MangaCard) {
                MangaCard card = (MangaCard) node;
                card.applyTheme(currentCardBg, currentTextColor, currentHoverColor);
            }
        }
    }

    private void showLibrarySettingsDialog() {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Library Theme Settings");
        dialog.setHeaderText("Customize your library appearance");
        dialog.initOwner(primaryStage);

        GridPane grid = new GridPane();
        grid.setHgap(15);
        grid.setVgap(15);
        grid.setPadding(new Insets(20));

        // Library Background Color
        Label libBgLabel = new Label("Library Background:");
        Button libBgButton = new Button();
        libBgButton.setPrefSize(40, 25);
        libBgButton.setStyle("-fx-background-color: " + currentLibraryBg + "; -fx-border-color: #666; -fx-border-width: 1;");
        final String[] tempLibBg = {currentLibraryBg};

        libBgButton.setOnAction(e -> {
            String color = showColorPickerDialog("Library Background Color", tempLibBg[0]);
            if (color != null) {
                tempLibBg[0] = color;
                libBgButton.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            }
        });

        // Card Background Color
        Label cardBgLabel = new Label("Card Background:");
        Button cardBgButton = new Button();
        cardBgButton.setPrefSize(40, 25);
        cardBgButton.setStyle("-fx-background-color: " + currentCardBg + "; -fx-border-color: #666; -fx-border-width: 1;");
        final String[] tempCardBg = {currentCardBg};

        cardBgButton.setOnAction(e -> {
            String color = showColorPickerDialog("Card Background Color", tempCardBg[0]);
            if (color != null) {
                tempCardBg[0] = color;
                cardBgButton.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            }
        });

        // Text Color
        Label textLabel = new Label("Text Color:");
        Button textButton = new Button();
        textButton.setPrefSize(40, 25);
        textButton.setStyle("-fx-background-color: " + currentTextColor + "; -fx-border-color: #666; -fx-border-width: 1;");
        final String[] tempTextColor = {currentTextColor};

        textButton.setOnAction(e -> {
            String color = showColorPickerDialog("Text Color", tempTextColor[0]);
            if (color != null) {
                tempTextColor[0] = color;
                textButton.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            }
        });

        // Hover Color
        Label hoverLabel = new Label("Card Hover Color:");
        Button hoverButton = new Button();
        hoverButton.setPrefSize(40, 25);
        hoverButton.setStyle("-fx-background-color: " + currentHoverColor + "; -fx-border-color: #666; -fx-border-width: 1;");
        final String[] tempHoverColor = {currentHoverColor};

        hoverButton.setOnAction(e -> {
            String color = showColorPickerDialog("Card Hover Color", tempHoverColor[0]);
            if (color != null) {
                tempHoverColor[0] = color;
                hoverButton.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            }
        });

        // Preset buttons
        Label presetLabel = new Label("Presets:");
        HBox presetBox = new HBox(10);

        Button darkThemeBtn = new Button("Dark Theme");
        darkThemeBtn.setOnAction(e -> {
            tempLibBg[0] = "#1a1a1a";
            tempCardBg[0] = "#252525";
            tempTextColor[0] = "#e0e0e0";
            tempHoverColor[0] = "#2a2a2a";
            updatePreviewButtons(libBgButton, cardBgButton, textButton, hoverButton,
                    tempLibBg[0], tempCardBg[0], tempTextColor[0], tempHoverColor[0]);
        });

        Button lightThemeBtn = new Button("Light Theme");
        lightThemeBtn.setOnAction(e -> {
            tempLibBg[0] = "#f0f0f0";
            tempCardBg[0] = "#ffffff";
            tempTextColor[0] = "#333333";
            tempHoverColor[0] = "#e8e8e8";
            updatePreviewButtons(libBgButton, cardBgButton, textButton, hoverButton,
                    tempLibBg[0], tempCardBg[0], tempTextColor[0], tempHoverColor[0]);
        });

        Button blueThemeBtn = new Button("Blue Theme");
        blueThemeBtn.setOnAction(e -> {
            tempLibBg[0] = "#1a1a2e";
            tempCardBg[0] = "#16213e";
            tempTextColor[0] = "#e0e0ff";
            tempHoverColor[0] = "#243a5e";
            updatePreviewButtons(libBgButton, cardBgButton, textButton, hoverButton,
                    tempLibBg[0], tempCardBg[0], tempTextColor[0], tempHoverColor[0]);
        });

        presetBox.getChildren().addAll(darkThemeBtn, lightThemeBtn, blueThemeBtn);

        // Reset button
        Button resetBtn = new Button("Reset to Default");
        resetBtn.setOnAction(e -> {
            tempLibBg[0] = "#1a1a1a";
            tempCardBg[0] = "#252525";
            tempTextColor[0] = "#e0e0e0";
            tempHoverColor[0] = "#2a2a2a";
            updatePreviewButtons(libBgButton, cardBgButton, textButton, hoverButton,
                    tempLibBg[0], tempCardBg[0], tempTextColor[0], tempHoverColor[0]);
        });

        // Layout
        grid.add(libBgLabel, 0, 0);
        grid.add(libBgButton, 1, 0);
        grid.add(cardBgLabel, 0, 1);
        grid.add(cardBgButton, 1, 1);
        grid.add(textLabel, 0, 2);
        grid.add(textButton, 1, 2);
        grid.add(hoverLabel, 0, 3);
        grid.add(hoverButton, 1, 3);
        grid.add(new Separator(), 0, 4, 2, 1);
        grid.add(presetLabel, 0, 5);
        grid.add(presetBox, 0, 6, 2, 1);
        grid.add(new Separator(), 0, 7, 2, 1);
        grid.add(resetBtn, 0, 8, 2, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        dialog.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                currentLibraryBg = tempLibBg[0];
                currentCardBg = tempCardBg[0];
                currentTextColor = tempTextColor[0];
                currentHoverColor = tempHoverColor[0];

                // Save preferences
                prefs.put(PREF_LIBRARY_BG, currentLibraryBg);
                prefs.put(PREF_CARD_BG, currentCardBg);
                prefs.put(PREF_TEXT_COLOR, currentTextColor);
                prefs.put(PREF_HOVER_COLOR, currentHoverColor);

                // Apply theme to all components
                applyLibraryTheme();
                updateMainSceneBackground();
            }
        });
    }

    private void updatePreviewButtons(Button libBg, Button cardBg, Button text, Button hover,
                                      String libBgColor, String cardBgColor, String textColor, String hoverColor) {
        libBg.setStyle("-fx-background-color: " + libBgColor + "; -fx-border-color: #666; -fx-border-width: 1;");
        cardBg.setStyle("-fx-background-color: " + cardBgColor + "; -fx-border-color: #666; -fx-border-width: 1;");
        text.setStyle("-fx-background-color: " + textColor + "; -fx-border-color: #666; -fx-border-width: 1;");
        hover.setStyle("-fx-background-color: " + hoverColor + "; -fx-border-color: #666; -fx-border-width: 1;");
    }

    private String showColorPickerDialog(String title, String currentColor) {
        Dialog<String> dialog = new Dialog<>();
        dialog.setTitle(title);
        dialog.setHeaderText("Choose a color");
        dialog.initOwner(primaryStage);

        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20));

        // Preset colors
        String[] presetColors = {
                "#1a1a1a", "#000000", "#2b2b2b", "#404040", "#ffffff", "#f0f0f0", "#e8e8e8", "#cccccc",
                "#1a1a2e", "#16213e", "#0f3460", "#1b262c", "#222831", "#2d2d2d", "#3a3a3a", "#4a4a4a"
        };

        ToggleGroup colorGroup = new ToggleGroup();
        int row = 0, col = 0;

        for (String color : presetColors) {
            RadioButton rb = new RadioButton();
            rb.setUserData(color);
            rb.setToggleGroup(colorGroup);

            if (color.equals(currentColor)) {
                rb.setSelected(true);
            }

            // Color preview
            Label preview = new Label("      ");
            preview.setStyle("-fx-background-color: " + color + "; -fx-border-color: #666; -fx-border-width: 1;");
            preview.setPrefSize(40, 20);

            HBox colorBox = new HBox(5);
            colorBox.getChildren().addAll(rb, preview);

            grid.add(colorBox, col, row);

            col++;
            if (col >= 4) {
                col = 0;
                row++;
            }
        }

        // Custom color field
        TextField customColorField = new TextField();
        customColorField.setPromptText("#RRGGBB");
        Label customLabel = new Label("Custom:");

        grid.add(new Separator(), 0, row + 1, 4, 1);
        grid.add(customLabel, 0, row + 2);
        grid.add(customColorField, 1, row + 2, 3, 1);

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

        return dialog.showAndWait().orElse(null);
    }

    private MenuBar createMenuBar() {
        MenuBar menuBar = new MenuBar();
        menuBar.getStyleClass().add("menu-bar");

        Menu fileMenu = new Menu("File");

        MenuItem addFile = new MenuItem("Add Manga File (.cbz)");
        addFile.setOnAction(e -> addMangaFile());

        MenuItem addFolder = new MenuItem("Add Series Folder");
        addFolder.setOnAction(e -> addSeriesFolder());

        MenuItem clearLibrary = new MenuItem("Clear Library");
        clearLibrary.setOnAction(e -> {
            Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
            confirm.setTitle("Clear Library");
            confirm.setHeaderText("Clear entire library?");
            confirm.setContentText("This will remove all manga and series from your library.");
            Optional<ButtonType> result = confirm.showAndWait();
            if (result.isPresent() && result.get() == ButtonType.OK) {
                clearLibrary();
            }
        });

        fileMenu.getItems().addAll(addFile, addFolder, new SeparatorMenuItem(), clearLibrary);
        menuBar.getMenus().add(fileMenu);

        return menuBar;
    }

    private void addMangaFile() {
        FileChooser fileChooser = new FileChooser();
        fileChooser.setTitle("Select Manga File");
        fileChooser.getExtensionFilters().add(
                new FileChooser.ExtensionFilter("CBZ Files", "*.cbz")
        );

        List<File> files = fileChooser.showOpenMultipleDialog(primaryStage);
        if (files != null) {
            for (File file : files) {
                try {
                    MangaItem manga = new MangaItem(file);
                    Image cover = CBZHandler.extractCover(file);
                    if (cover != null) {
                        manga.setCoverImage(cover);
                        // Save the cached cover path
                        String cachedPath = CBZHandler.getCachedCoverPath(file);
                        if (cachedPath != null) {
                            manga.setCoverImagePath(cachedPath);
                        }
                    }
                    currentLibrary.add(manga);
                    addMangaCard(manga);
                } catch (Exception e) {
                    showError("Failed to add manga: " + file.getName());
                    e.printStackTrace();
                }
            }
        }
    }

    private void addSeriesFolder() {
        DirectoryChooser dirChooser = new DirectoryChooser();
        dirChooser.setTitle("Select Series Folder");

        File directory = dirChooser.showDialog(primaryStage);
        if (directory != null) {
            // Create dialog for series details
            Dialog<MangaSeries> dialog = new Dialog<>();
            dialog.setTitle("Add Series");
            dialog.setHeaderText("Configure series details");

            // Create form
            GridPane grid = new GridPane();
            grid.setHgap(10);
            grid.setVgap(10);
            grid.setPadding(new Insets(20, 150, 10, 10));

            TextField nameField = new TextField();
            nameField.setPromptText("Series Name");
            nameField.setText(directory.getName());

            Button selectCoverBtn = new Button("Select Cover Image");
            Label coverPathLabel = new Label("No cover selected");
            final File[] selectedCover = {null};

            selectCoverBtn.setOnAction(e -> {
                FileChooser coverChooser = new FileChooser();
                coverChooser.setTitle("Select Cover Image");
                coverChooser.getExtensionFilters().addAll(
                        new FileChooser.ExtensionFilter("Image Files", "*.png", "*.jpg", "*.jpeg")
                );
                File cover = coverChooser.showOpenDialog(dialog.getOwner());
                if (cover != null) {
                    selectedCover[0] = cover;
                    coverPathLabel.setText(cover.getName());
                }
            });

            grid.add(new Label("Series Name:"), 0, 0);
            grid.add(nameField, 1, 0);
            grid.add(new Label("Cover Image:"), 0, 1);
            grid.add(selectCoverBtn, 1, 1);
            grid.add(coverPathLabel, 1, 2);

            dialog.getDialogPane().setContent(grid);
            dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

            dialog.setResultConverter(dialogButton -> {
                if (dialogButton == ButtonType.OK) {
                    MangaSeries series = new MangaSeries(directory);
                    series.setTitle(nameField.getText());
                    if (selectedCover[0] != null) {
                        series.setCoverImage(selectedCover[0]);
                    }
                    series.loadMangaFiles();
                    return series;
                }
                return null;
            });

            Optional<MangaSeries> result = dialog.showAndWait();
            result.ifPresent(series -> {
                mainLibrary.add(series);
                if (currentLibrary == mainLibrary) {
                    addMangaCard(series);
                }
            });
        }
    }

    private void addMangaCard(MangaItem item) {
        MangaCard card = new MangaCard(item);

        // Apply current size and theme
        card.setCardSize(currentCardSize);
        card.applyTheme(currentCardBg, currentTextColor, currentHoverColor);

        // Handle click events
        card.setOnMouseClicked(e -> {
            if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2) {
                if (item instanceof MangaSeries) {
                    navigateToSeries((MangaSeries) item);
                } else {
                    openManga(item);
                }
            }
        });

        // Handle edit/delete
        card.setOnEditAction(() -> editMangaItem(item));
        card.setOnDeleteAction(() -> deleteMangaItem(item));

        gridView.getChildren().add(card);
    }

    private void navigateToSeries(MangaSeries series) {
        // Ensure manga files are loaded with covers
        if (series.getMangaFiles().isEmpty()) {
            series.loadMangaFiles();
        }

        navigationStack.push(series);
        currentLibrary = series.getMangaFiles();
        refreshGrid();

        // Show back button
        backButton.setVisible(true);
        backButton.setManaged(true);
    }

    private void navigateBack() {
        if (!navigationStack.isEmpty()) {
            navigationStack.pop();
            if (navigationStack.isEmpty()) {
                currentLibrary = mainLibrary;
                backButton.setVisible(false);
                backButton.setManaged(false);
            } else {
                currentLibrary = navigationStack.peek().getMangaFiles();
            }
            refreshGrid();
        }
    }

    private void refreshGrid() {
        gridView.getChildren().clear();
        for (MangaItem item : currentLibrary) {
            addMangaCard(item);
        }
    }

    private void editMangaItem(MangaItem item) {
        Dialog<ButtonType> dialog = new Dialog<>();
        dialog.setTitle("Edit Item");
        dialog.setHeaderText("Edit " + (item instanceof MangaSeries ? "series" : "manga") + " details");
        dialog.initOwner(primaryStage);

        // Create form
        GridPane grid = new GridPane();
        grid.setHgap(10);
        grid.setVgap(10);
        grid.setPadding(new Insets(20, 150, 10, 10));

        // Title field
        TextField titleField = new TextField();
        titleField.setPromptText("Title");
        titleField.setText(item.getTitle());

        // Cover selection
        Button selectCoverBtn = new Button("Change Cover Image");
        Label coverPathLabel = new Label("Current cover will be kept");
        final File[] newCover = {null};

        selectCoverBtn.setOnAction(e -> {
            FileChooser coverChooser = new FileChooser();
            coverChooser.setTitle("Select New Cover Image");
            coverChooser.getExtensionFilters().addAll(
                    new FileChooser.ExtensionFilter("Image Files", "*.png", "*.jpg", "*.jpeg")
            );
            File cover = coverChooser.showOpenDialog(dialog.getOwner());
            if (cover != null) {
                newCover[0] = cover;
                coverPathLabel.setText("New: " + cover.getName());
            }
        });

        // Current cover preview (optional)
        ImageView currentCoverPreview = new ImageView();
        Image currentCover = item.getCoverImage();
        if (currentCover != null) {
            currentCoverPreview.setImage(currentCover);
            currentCoverPreview.setFitWidth(100);
            currentCoverPreview.setFitHeight(140);
            currentCoverPreview.setPreserveRatio(true);
        }

        // Progress management section
        VBox progressSection = new VBox(10);
        progressSection.setPadding(new Insets(10, 0, 0, 0));

        Label progressLabel = new Label("Reading Progress:");
        progressLabel.setStyle("-fx-font-weight: bold;");

        if (item.hasBeenRead()) {
            Label currentProgressLabel = new Label(String.format(
                    "Current: Page %d of %d (%.1f%% complete)",
                    item.getCurrentPage() + 1,
                    item.getTotalPages(),
                    item.getReadingProgress() * 100
            ));

            Button resetProgressBtn = new Button("Reset Progress");
            resetProgressBtn.setOnAction(e -> {
                Alert confirmReset = new Alert(Alert.AlertType.CONFIRMATION);
                confirmReset.setTitle("Reset Progress");
                confirmReset.setHeaderText("Reset reading progress for this item?");
                confirmReset.setContentText("This will mark the item as unread and remove all progress.");

                confirmReset.showAndWait().ifPresent(result -> {
                    if (result == ButtonType.OK) {
                        item.resetProgress();
                        currentProgressLabel.setText("Progress has been reset");
                        resetProgressBtn.setDisable(true);
                    }
                });
            });

            Button markCompletedBtn = new Button("Mark as Completed");
            markCompletedBtn.setOnAction(e -> {
                item.markAsCompleted();
                currentProgressLabel.setText("Marked as completed");
                markCompletedBtn.setDisable(true);
            });

            HBox progressButtons = new HBox(10);
            progressButtons.getChildren().addAll(resetProgressBtn, markCompletedBtn);

            progressSection.getChildren().addAll(progressLabel, currentProgressLabel, progressButtons);
        } else {
            Label noProgressLabel = new Label("No reading progress yet");
            progressSection.getChildren().addAll(progressLabel, noProgressLabel);
        }

        // Layout
        grid.add(new Label("Title:"), 0, 0);
        grid.add(titleField, 1, 0);
        grid.add(new Label("Cover:"), 0, 1);
        grid.add(selectCoverBtn, 1, 1);
        grid.add(coverPathLabel, 1, 2);
        if (currentCover != null) {
            grid.add(new Label("Current:"), 0, 3);
            grid.add(currentCoverPreview, 1, 3);
        }
        grid.add(new Separator(), 0, 4, 2, 1);
        grid.add(progressSection, 0, 5, 2, 1);

        dialog.getDialogPane().setContent(grid);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);

        // Handle the result
        dialog.showAndWait().ifPresent(result -> {
            if (result == ButtonType.OK) {
                boolean changed = false;

                // Update title if changed
                if (!titleField.getText().equals(item.getTitle())) {
                    item.setTitle(titleField.getText());
                    changed = true;
                }

                if (newCover[0] != null) {
                    if (item instanceof MangaSeries) {
                        // Handle series cover update
                        MangaSeries series = (MangaSeries) item;
                        // Clear the current cover completely first
                        series.clearCoverImage();
                        try {
                            Thread.sleep(200); // Give more time for file handles to be released
                        } catch (InterruptedException ignored) {}

                        series.setCoverImage(newCover[0]);
                        changed = true;
                    } else {
                        // Handle individual manga cover update
                        item.clearCoverImage();
                        if (updateMangaCover(item, newCover[0])) {
                            changed = true;
                        } else {
                            showError("Failed to update cover image. Please try closing and reopening the file if the issue persists.");
                        }
                    }
                }

                if (changed) {
                    // Refresh the grid to show updated information
                    refreshGrid();

                    // Save the updated library
                    DataPersistence.saveLibrary(this);

                    // Show success message
                    Alert success = new Alert(Alert.AlertType.INFORMATION);
                    success.setTitle("Success");
                    success.setHeaderText(null);
                    success.setContentText("Item updated successfully!");
                    success.showAndWait();
                }
            }
        });
    }

    private boolean updateMangaCover(MangaItem item, File newCoverImage) {
        try {
            // First, clear any existing image references to release file handles
            item.setCoverImage(null);
            System.gc(); // Suggest garbage collection to release resources

            // Small delay to ensure file handles are released
            Thread.sleep(100);

            // Clean up old cached covers first (this also helps release handles)
            CBZHandler.cleanOldCachedCovers(item.getFile());

            // Now attempt to replace the cover
            if (CBZHandler.replaceCover(item.getFile(), newCoverImage)) {
                // Wait a moment for file system to settle
                Thread.sleep(50);

                // Extract the new cover and update the item
                Image newCover = CBZHandler.extractCover(item.getFile());
                if (newCover != null) {
                    item.setCoverImage(newCover);
                    // Update the cached cover path
                    String cachedPath = CBZHandler.getCachedCoverPath(item.getFile());
                    if (cachedPath != null) {
                        item.setCoverImagePath(cachedPath);
                    }
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            e.printStackTrace();
            return false;
        }
    }

    private void deleteMangaItem(MangaItem item) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.setTitle("Delete Item");
        confirm.setHeaderText("Delete " + item.getTitle() + "?");
        confirm.setContentText("This will remove the item from your library.");

        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isPresent() && result.get() == ButtonType.OK) {
            currentLibrary.remove(item);
            refreshGrid();
        }
    }

    private void openManga(MangaItem manga) {
        // Open the manga viewer
        MangaViewer viewer = new MangaViewer(manga, primaryStage);
        viewer.show();

        // Set up a callback to refresh the card when the viewer closes
        viewer.getViewerStage().setOnHidden(e -> {
            // Find and refresh the specific card for this manga
            for (javafx.scene.Node node : gridView.getChildren()) {
                if (node instanceof MangaCard) {
                    MangaCard card = (MangaCard) node;
                    if (card.getMangaItem() == manga) {
                        card.refreshProgress();
                        break;
                    }
                }
            }

            // Save the library to persist any progress changes
            DataPersistence.saveLibrary(this);
        });
    }

    private void clearLibrary() {
        mainLibrary.clear();
        currentLibrary = mainLibrary;
        navigationStack.clear();
        refreshGrid();
        backButton.setVisible(false);
        backButton.setManaged(false);
    }

    private void showError(String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle("Error");
        alert.setContentText(message);
        alert.showAndWait();
    }

    public BorderPane getView() {
        return mainView;
    }

    public ObservableList<MangaItem> getMainLibrary() {
        return mainLibrary;
    }

    public void setMainLibrary(ObservableList<MangaItem> library) {
        this.mainLibrary = library;
        this.currentLibrary = mainLibrary;
        refreshGrid();
    }
}