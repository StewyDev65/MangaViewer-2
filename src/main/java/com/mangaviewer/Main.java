package com.mangaviewer;

import javafx.application.Application;
import javafx.fxml.FXMLLoader;
import javafx.scene.Scene;
import javafx.scene.image.Image;
import javafx.scene.layout.BorderPane;
import javafx.stage.Stage;
import com.mangaviewer.controller.LibraryController;
import com.mangaviewer.util.DataPersistence;

import java.util.prefs.Preferences;

public class Main extends Application {

    @Override
    public void start(Stage primaryStage) {
        try {
            primaryStage.getIcons().add(new Image(getClass().getResourceAsStream("/images/app-icon.png")));

            // Create the main layout
            BorderPane root = new BorderPane();

            // Initialize the library controller
            LibraryController controller = new LibraryController(primaryStage);
            root.setCenter(controller.getView());

            // Load library background preference
            Preferences prefs = Preferences.userNodeForPackage(LibraryController.class);
            String libraryBg = prefs.get("library_bg_color", "#1a1a1a");

            // Apply background to root
            root.setStyle("-fx-background-color: " + libraryBg + ";");

            // Create scene with dark theme
            Scene scene = new Scene(root, 1200, 800);
            scene.getStylesheets().add(getClass().getResource("/styles/dark-theme.css").toExternalForm());

            // Apply background to scene
            scene.setFill(javafx.scene.paint.Color.web(libraryBg));

            // Configure stage
            primaryStage.setTitle("Manga Library");
            primaryStage.setScene(scene);
            primaryStage.setMinWidth(800);
            primaryStage.setMinHeight(600);

            // Load saved library data
            DataPersistence.loadLibrary(controller);

            // Save data on close
            primaryStage.setOnCloseRequest(e -> DataPersistence.saveLibrary(controller));

            primaryStage.show();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void main(String[] args) {
        launch(args);
    }
}