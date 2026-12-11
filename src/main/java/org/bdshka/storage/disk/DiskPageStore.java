package org.bdshka.storage.disk;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.bdshka.storage.table.PageStore;

public final class DiskPageStore implements PageStore {

    private static final String PAGE_SUFFIX = ".page";
    private static final String TEMP_SUFFIX = ".tmp";

    private final Path directory;

    public DiskPageStore(Path directory) {
        this.directory = Objects.requireNonNull(directory, "directory");
    }

    @Override
    public Map<Long, byte[]> loadAll() {
        if (!Files.isDirectory(directory)) {
            return Map.of();
        }

        Map<Long, byte[]> pages = new HashMap<>();
        try (Stream<Path> files = Files.list(directory)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String fileName = file.getFileName().toString();
                if (!fileName.endsWith(PAGE_SUFFIX)) {
                    continue;
                }
                long pageId;
                try {
                    pageId = Long.parseLong(
                            fileName.substring(0, fileName.length() - PAGE_SUFFIX.length()));
                } catch (NumberFormatException exception) {
                    throw new IllegalStateException("Invalid page file: " + file, exception);
                }
                if (pageId < 0) {
                    throw new IllegalStateException("Invalid page id in file: " + file);
                }
                pages.put(pageId, Files.readAllBytes(file));
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read pages from " + directory, exception);
        }
        return pages;
    }

    @Override
    public void save(long pageId, byte[] data) {
        Objects.requireNonNull(data, "data");
        if (pageId < 0) {
            throw new IllegalArgumentException("Page id must not be negative");
        }

        Path temporary = null;
        try {
            Files.createDirectories(directory);
            temporary = Files.createTempFile(directory, "page-" + pageId + "-", TEMP_SUFFIX);
            Files.write(temporary, data);
            moveAtomically(temporary, directory.resolve(pageId + PAGE_SUFFIX));
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to save page " + pageId, exception);
        } finally {
            if (temporary != null) {
                try {
                    Files.deleteIfExists(temporary);
                } catch (IOException ignored) {
                }
            }
        }
    }

    @Override
    public void deleteAll() {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to delete pages in " + directory, exception);
        }
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target,
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException exception) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
