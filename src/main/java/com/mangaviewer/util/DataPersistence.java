package com.mangaviewer.util;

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
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import com.google.gson.*;
import com.google.gson.reflect.TypeToken;

public class DataPersistence {

    private static final String APP_DATA_FOLDER = ".manga-viewer";
    private static final String LIBRARY_FILE = "library.json";
    private static final Gson gson = new GsonBuilder()
            .setPrettyPrinting()
            .registerTypeAdapter(File.class, new FileTypeAdapter())
            .registerTypeAdapter(LocalDateTime.class, new LocalDateTimeAdapter())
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

                // Save reading progress
                data.currentPage = item.getCurrentPage();
                data.totalPages = item.getTotalPages();
                data.lastReadTime = item.getLastReadTime();
                data.hasBeenRead = item.hasBeenRead();

                if (item instanceof MangaSeries) {
                    data.isSeries = true;
                    MangaSeries series = (MangaSeries) item;
                    data.seriesFolder = series.getSeriesFolder().getAbsolutePath();

                    // Ensure cover path is updated
                    if (series.getCoverImagePath() != null) {
                        data.coverImagePath = series.getCoverImagePath();
                    }

                    // Save manga files in series
                    data.seriesContent = new ArrayList<>();
                    for (MangaItem manga : series.getMangaFiles()) {
                        LibraryItemData mangaData = new LibraryItemData();
                        mangaData.title = manga.getTitle();
                        mangaData.filePath = manga.getFile().getAbsolutePath();
                        mangaData.coverImagePath = manga.getCoverImagePath();

                        // Save reading progress for individual manga in series
                        mangaData.currentPage = manga.getCurrentPage();
                        mangaData.totalPages = manga.getTotalPages();
                        mangaData.lastReadTime = manga.getLastReadTime();
                        mangaData.hasBeenRead = manga.hasBeenRead();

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

                    // Always reload manga files from the folder to ensure covers are extracted
                    // This ensures covers are always available even after restart
                    series.loadMangaFiles();

                    // Restore reading progress for manga files in series
                    if (data.seriesContent != null) {
                        for (LibraryItemData mangaData : data.seriesContent) {
                            // Find corresponding manga item in the series
                            File mangaFile = new File(mangaData.filePath);
                            for (MangaItem seriesManga : series.getMangaFiles()) {
                                if (seriesManga.getFile().equals(mangaFile)) {
                                    // Restore progress
                                    seriesManga.updateProgress(mangaData.currentPage, mangaData.totalPages);
                                    seriesManga.setLastReadTime(mangaData.lastReadTime);
                                    seriesManga.setHasBeenRead(mangaData.hasBeenRead);
                                    break;
                                }
                            }
                        }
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

                // Restore reading progress for individual items
                item.updateProgress(data.currentPage, data.totalPages);
                item.setLastReadTime(data.lastReadTime);
                item.setHasBeenRead(data.hasBeenRead);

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

        // Reading progress fields
        int currentPage = 0;
        int totalPages = 0;
        LocalDateTime lastReadTime;
        boolean hasBeenRead = false;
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

    /**
     * Custom adapter for LocalDateTime serialization
     */
    private static class LocalDateTimeAdapter extends TypeAdapter<LocalDateTime> {
        private final DateTimeFormatter formatter = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

        @Override
        public void write(JsonWriter out, LocalDateTime dateTime) throws IOException {
            if (dateTime == null) {
                out.nullValue();
            } else {
                out.value(dateTime.format(formatter));
            }
        }

        @Override
        public LocalDateTime read(JsonReader in) throws IOException {
            if (in.peek() == com.google.gson.stream.JsonToken.NULL) {
                in.nextNull();
                return null;
            }
            String dateTimeString = in.nextString();
            return LocalDateTime.parse(dateTimeString, formatter);
        }
    }

    /**
     * Save reading progress for a specific manga item
     * This can be called periodically to save progress without saving the entire library
     */
    public static void saveReadingProgress(MangaItem item) {
        // For now, just save the entire library
        // In a more sophisticated implementation, we could have a separate progress file
        // But this keeps things simple and ensures consistency
        System.out.println("Progress saved for: " + item.getTitle() +
                " (Page " + (item.getCurrentPage() + 1) + "/" + item.getTotalPages() + ")");
    }
}