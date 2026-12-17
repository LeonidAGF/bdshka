package org.bdshka.storage.disk;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Stream;

import org.bdshka.storage.Schema;
import org.bdshka.storage.Storage;
import org.bdshka.storage.table.Table;
import org.bdshka.storage.table.TableImpl;

public final class DiskStorage implements Storage {

    private static final String TABLE_SUFFIX = ".tbl";
    private static final String PAGES_DIRECTORY = "pages";

    private final Path root;
    private final int pageSize;
    private final Map<String, Table> tables = new ConcurrentHashMap<>();

    public DiskStorage(Path root) {
        this(root, TableImpl.DEFAULT_PAGE_SIZE);
    }

    public DiskStorage(Path root, int pageSize) {
        this.root = Objects.requireNonNull(root, "root").toAbsolutePath().normalize();
        if (pageSize < TableImpl.MIN_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size is too small: " + pageSize);
        }
        this.pageSize = pageSize;
        try {
            Files.createDirectories(this.root);
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to create storage directory " + this.root,
                    exception);
        }
        loadTables();
    }

    @Override
    public synchronized Table createTable(String name, Schema schema) {
        requireTableName(name);
        Objects.requireNonNull(schema, "schema");
        if (tables.containsKey(name)) {
            throw new IllegalArgumentException("Table already exists: " + name);
        }

        Path directory = tableDirectory(name);
        if (Files.exists(directory)) {
            throw new IllegalArgumentException("Table already exists: " + name);
        }

        try {
            Files.createDirectories(directory);
            SchemaIO.write(directory.resolve(SchemaIO.FILE_NAME), name, schema, pageSize);
            Table table = new TableImpl(name, schema, pageSize,
                    new DiskPageStore(directory.resolve(PAGES_DIRECTORY)));
            tables.put(name, table);
            return table;
        } catch (IOException exception) {
            deleteDirectory(directory);
            throw new UncheckedIOException("Failed to create table " + name, exception);
        } catch (RuntimeException exception) {
            deleteDirectory(directory);
            throw exception;
        }
    }

    @Override
    public synchronized void dropTable(String name, boolean ifExists) {
        requireTableName(name);
        Table existing = tables.get(name);
        Path directory = tableDirectory(name);
        boolean directoryExists = Files.exists(directory);

        if (existing == null && !directoryExists) {
            if (!ifExists) {
                throw new IllegalArgumentException("Table not found: " + name);
            }
            return;
        }
        if (existing instanceof TableImpl tableImpl) {
            tableImpl.invalidate();
        }
        deleteDirectory(directory);
        tables.remove(name);
    }

    @Override
    public Table getTable(String name) {
        requireTableName(name);
        Table table = tables.get(name);
        if (table == null) {
            throw new IllegalArgumentException("Table not found: " + name);
        }
        return table;
    }

    @Override
    public Optional<Table> findTable(String name) {
        requireTableName(name);
        return Optional.ofNullable(tables.get(name));
    }

    @Override
    public Collection<String> tableNames() {
        return List.copyOf(tables.keySet());
    }

    public Path root() {
        return root;
    }

    private void loadTables() {
        try (Stream<Path> entries = Files.list(root)) {
            for (Path directory : entries.filter(Files::isDirectory).toList()) {
                String fileName = directory.getFileName().toString();
                if (!fileName.endsWith(TABLE_SUFFIX)) {
                    continue;
                }

                Path schemaFile = directory.resolve(SchemaIO.FILE_NAME);
                if (!Files.isRegularFile(schemaFile)) {
                    throw new IllegalStateException("Missing schema file: " + schemaFile);
                }

                SchemaIO.LoadedSchema loaded = SchemaIO.read(schemaFile);
                Table table = new TableImpl(loaded.tableName(), loaded.schema(),
                        loaded.pageSize(), new DiskPageStore(directory.resolve(PAGES_DIRECTORY)));
                if (tables.putIfAbsent(loaded.tableName(), table) != null) {
                    throw new IllegalStateException(
                            "Duplicate table on disk: " + loaded.tableName());
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to read tables from " + root, exception);
        }
    }

    private Path tableDirectory(String name) {
        String encoded = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(name.getBytes(StandardCharsets.UTF_8));
        return root.resolve(encoded + TABLE_SUFFIX);
    }

    private static void deleteDirectory(Path directory) {
        if (!Files.exists(directory)) {
            return;
        }
        try (Stream<Path> paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.deleteIfExists(path);
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Failed to delete " + directory, exception);
        }
    }

    private static void requireTableName(String name) {
        Objects.requireNonNull(name, "name");
        if (name.isBlank()) {
            throw new IllegalArgumentException("Table name must not be blank");
        }
    }
}
