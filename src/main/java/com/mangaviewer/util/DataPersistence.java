package com.mangaviewer.util;

import com.google.gson.reflect.TypeToken;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import com.mangaviewer.controller.LibraryController;
import com.mangaviewer.model.*;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import com.google.gson.*;

public class DataPersistence {

    private static final String APP_DATA_FOLDER = ".manga-viewer";
    private static final String LIBRARY_FILE = "library.json";
    private static final Gson gson = new GsonBuilder()
            .setPrettyPrinting()
            .registerTypeAdapter(File.class, new FileTypeAdapter())
            .create();

    /**
     * Get application data directory
     */
    private static File getAppDataDir() {
        String userHome = System.getProperty("user.home");
        File appDir = new File(userHome, APP_DATA_FOLDER);
        if (!appDir.exists()) {
            appDir.mkdirs();
        }
        return appDir;
    }

    /**
     * Save library to JSON file
     */
    public static void saveLibrary(LibraryController controller) {
        try {
            File saveFile = new File(getAppDataDir(), LIBRARY_FILE);
            List<LibraryItemData> libraryData = new ArrayList<>();

            for (MangaItem item : controller.getMainLibrary()) {
                LibraryItemData data = new LibraryItemData();
                data.title = item.getTitle();
                data.filePath = item.getFile().getAbsolutePath();
                data.coverImagePath = item.getCoverImagePath();

                if (item instanceof MangaSeries) {
                    data.isSeries = true;
                    MangaSeries series = (MangaSeries) item;
                    data.seriesFolder = series.getSeriesFolder().getAbsolutePath();

                    // Save manga files in series
                    data.seriesContent = new ArrayList<>();
                    for (MangaItem manga : series.getMangaFiles()) {
                        LibraryItemData mangaData = new LibraryItemData();
                        mangaData.title = manga.getTitle();
                        mangaData.filePath = manga.getFile().getAbsolutePath();
                        mangaData.coverImagePath = manga.getCoverImagePath();
                        data.seriesContent.add(mangaData);
                    }
                }

                libraryData.add(data);
            }

            String json = gson.toJson(libraryData);
            Files.write(saveFile.toPath(), json.getBytes());

            System.out.println("Library saved successfully to: " + saveFile.getAbsolutePath());

        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Failed to save library");
        }
    }

    /**
     * Load library from JSON file
     */
    public static void loadLibrary(LibraryController controller) {
        try {
            File saveFile = new File(getAppDataDir(), LIBRARY_FILE);
            if (!saveFile.exists()) {
                System.out.println("No saved library found");
                return;
            }

            String json = new String(Files.readAllBytes(saveFile.toPath()));
            List<LibraryItemData> libraryData = gson.fromJson(json,
                    new TypeToken<List<LibraryItemData>>(){}.getType());

            if (libraryData == null) {
                return;
            }

            ObservableList<MangaItem> library = FXCollections.observableArrayList();

            for (LibraryItemData data : libraryData) {
                File file = new File(data.filePath);
                if (!file.exists()) {
                    System.out.println("File not found: " + data.filePath);
                    continue;
                }

                MangaItem item;
                if (data.isSeries) {
                    MangaSeries series = new MangaSeries(file);
                    series.setTitle(data.title);
                    if (data.coverImagePath != null) {
                        series.setCoverImagePath(data.coverImagePath);
                    }

                    // Load series content if saved
                    if (data.seriesContent != null) {
                        ObservableList<MangaItem> mangaFiles = FXCollections.observableArrayList();
                        for (LibraryItemData mangaData : data.seriesContent) {
                            File mangaFile = new File(mangaData.filePath);
                            if (mangaFile.exists()) {
                                MangaItem manga = new MangaItem(mangaFile);
                                manga.setTitle(mangaData.title);
                                if (mangaData.coverImagePath != null) {
                                    manga.setCoverImagePath(mangaData.coverImagePath);
                                } else {
                                    // Extract cover from CBZ
                                    manga.setCoverImage(CBZHandler.extractCover(mangaFile));
                                }
                                mangaFiles.add(manga);
                            }
                        }
                        // Set the loaded manga files
                        series.getMangaFiles().setAll(mangaFiles);
                    } else {
                        // Load from folder
                        series.loadMangaFiles();
                    }
                    item = series;
                } else {
                    item = new MangaItem(file);
                    item.setTitle(data.title);
                    if (data.coverImagePath != null) {
                        item.setCoverImagePath(data.coverImagePath);
                    } else {
                        // Extract cover from CBZ
                        item.setCoverImage(CBZHandler.extractCover(file));
                    }
                }

                library.add(item);
            }

            controller.setMainLibrary(library);
            System.out.println("Library loaded successfully: " + library.size() + " items");

        } catch (Exception e) {
            e.printStackTrace();
            System.err.println("Failed to load library");
        }
    }

    /**
     * Data structure for JSON serialization
     */
    private static class LibraryItemData {
        String title;
        String filePath;
        String coverImagePath;
        boolean isSeries = false;
        String seriesFolder;
        List<LibraryItemData> seriesContent;
    }

    /**
     * Custom adapter for File serialization
     */
    private static class FileTypeAdapter extends TypeAdapter<File> {
        @Override
        public void write(JsonWriter out, File file) throws IOException {
            out.value(file != null ? file.getAbsolutePath() : null);
        }

        @Override
        public File read(JsonReader in) throws IOException {
            String path = in.nextString();
            return path != null ? new File(path) : null;
        }
    }
}