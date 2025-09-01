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

import java.io.File;
import java.util.List;
import java.util.Stack;
import java.util.Optional;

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

        // Create top bar with menu and back button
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

        topBar.getChildren().addAll(backButton, menuBar);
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
                        series.setCoverImage((File) null);
                        series.setCoverImagePath(null);
                        System.gc();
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
                    com.mangaviewer.util.DataPersistence.saveLibrary(this);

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